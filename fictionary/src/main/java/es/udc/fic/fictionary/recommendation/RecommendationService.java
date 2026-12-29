package es.udc.fic.fictionary.recommendation;

import es.udc.fic.fictionary.catalog.CatalogService;
import es.udc.fic.fictionary.catalog.MediaType;
import es.udc.fic.fictionary.catalog.Title;
import es.udc.fic.fictionary.catalog.TitleRepository;
import es.udc.fic.fictionary.common.ConflictException;
import es.udc.fic.fictionary.common.ForbiddenOperationException;
import es.udc.fic.fictionary.common.NotFoundException;
import es.udc.fic.fictionary.ranking.ContributionCalculator;
import es.udc.fic.fictionary.ranking.PopularityInfo;
import es.udc.fic.fictionary.recommendation.dto.CuratorGenreResponse;
import es.udc.fic.fictionary.recommendation.dto.GenrePointsResponse;
import es.udc.fic.fictionary.recommendation.dto.RecommendationResponse;
import es.udc.fic.fictionary.recommendation.dto.TitleRecommendationsResponse;
import es.udc.fic.fictionary.user.User;
import es.udc.fic.fictionary.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class RecommendationService {

    private final RecommendationRepository recommendationRepository;
    private final RatingRepository ratingRepository;
    private final UserRepository userRepository;
    private final TitleRepository titleRepository;
    private final CatalogService catalogService;
    private final ContributionCalculator contributionCalculator;
    private final double hiddenGemThreshold;

    public RecommendationService(
            RecommendationRepository recommendationRepository,
            RatingRepository ratingRepository,
            UserRepository userRepository,
            TitleRepository titleRepository,
            CatalogService catalogService,
            ContributionCalculator contributionCalculator,
            @Value("${fictionary.catalog.hidden-gem-threshold:20.0}") double hiddenGemThreshold) {
        this.recommendationRepository = recommendationRepository;
        this.ratingRepository = ratingRepository;
        this.userRepository = userRepository;
        this.titleRepository = titleRepository;
        this.catalogService = catalogService;
        this.contributionCalculator = contributionCalculator;
        this.hiddenGemThreshold = hiddenGemThreshold;
    }

    public RecommendationResponse publish(Long curatorId, long tmdbId,
                                          MediaType mediaType, String text) {
        User curator = userRepository.findById(curatorId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + curatorId));

        catalogService.getOrFetchTitle(tmdbId, mediaType);
        Title title = titleRepository.findByTmdbIdAndMediaType(tmdbId, mediaType)
                .orElseThrow(() -> new NotFoundException("Título no encontrado: " + tmdbId));

        if (recommendationRepository.existsByCuratorIdAndTitleId(curatorId, title.getId())) {
            throw new ConflictException("Ya has publicado una recomendación para este título");
        }

        Recommendation recommendation = new Recommendation(curator, title, text);
        recommendationRepository.save(recommendation);
        return toResponse(recommendation);
    }

    public RecommendationResponse rate(Long raterId, Long recommendationId, int score) {
        User rater = userRepository.findById(raterId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado: " + raterId));

        Recommendation recommendation = recommendationRepository.findByIdForUpdate(recommendationId)
                .orElseThrow(() -> new NotFoundException(
                        "Recomendación no encontrada: " + recommendationId));

        if (recommendation.getCurator().getId().equals(raterId)) {
            throw new ForbiddenOperationException(
                    "Un usuario no puede valorar sus propias recomendaciones");
        }

        ratingRepository.findByRaterIdAndRecommendationId(raterId, recommendationId)
                .ifPresentOrElse(
                        existing -> {
                            int oldScore = existing.changeScore(score);
                            recommendation.changeRating(oldScore, score);
                        },
                        () -> {
                            Rating rating = new Rating(rater, recommendation, score);
                            ratingRepository.save(rating);
                            recommendation.addRating(score);
                        }
                );

        refreshContribution(recommendation);
        return toResponse(recommendation);
    }

    /** Retira la valoración que el usuario puso a una recomendación y recalcula los puntos. */
    public RecommendationResponse unrate(Long raterId, Long recommendationId) {
        Recommendation recommendation = recommendationRepository.findByIdForUpdate(recommendationId)
                .orElseThrow(() -> new NotFoundException(
                        "Recomendación no encontrada: " + recommendationId));

        Rating rating = ratingRepository.findByRaterIdAndRecommendationId(raterId, recommendationId)
                .orElseThrow(() -> new NotFoundException(
                        "No has valorado esta recomendación"));

        recommendation.removeRating(rating.getScore());
        ratingRepository.delete(rating);

        refreshContribution(recommendation);
        return toResponse(recommendation);
    }

    @Transactional(readOnly = true)
    public List<RecommendationResponse> getByUser(Long userId) {
        return recommendationRepository
                .findByCuratorIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /** Recomendaciones de un crítico; con géneros, solo las de títulos de alguno de ellos. */
    @Transactional(readOnly = true)
    public List<RecommendationResponse> getByUser(Long userId, List<Integer> genres) {
        if (genres == null || genres.isEmpty()) {
            return getByUser(userId);
        }
        return recommendationRepository
                .findByCuratorAndGenres(userId, genres)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /** CP del crítico en esos géneros (suma de contribuciones, mínimo 0, como los CP totales). */
    @Transactional(readOnly = true)
    public GenrePointsResponse pointsByGenres(Long userId, List<Integer> genres) {
        if (genres == null || genres.isEmpty()) {
            return new GenrePointsResponse(userRepository.findById(userId)
                    .map(User::getCriticPoints).orElse(0.0));
        }
        double sum = recommendationRepository.sumContributionByCuratorAndGenres(userId, genres);
        return new GenrePointsResponse(Math.max(0.0, sum));
    }

    /** Géneros en los que el crítico ha recomendado, de más a menos recomendaciones. */
    @Transactional(readOnly = true)
    public List<CuratorGenreResponse> genresOfCurator(Long userId) {
        return recommendationRepository.genreCountsByCurator(userId).stream()
                .map(row -> new CuratorGenreResponse(
                        ((Number) row[0]).intValue(),
                        (String) row[1],
                        ((Number) row[2]).longValue()))
                .toList();
    }

    @Transactional(readOnly = true)
    public RecommendationResponse getById(Long id) {
        return recommendationRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Recomendación no encontrada: " + id));
    }

    /** Recomendaciones de un título y media ponderada de todas sus valoraciones. */
    @Transactional(readOnly = true)
    public TitleRecommendationsResponse getByTitle(long tmdbId, MediaType mediaType, int limit) {
        int size = Math.min(Math.max(limit, 1), 100);
        RecommendationRepository.TitleRatingTotals totals =
                recommendationRepository.totalsForTitle(tmdbId, mediaType);
        List<RecommendationResponse> items = recommendationRepository
                .findByTitle(tmdbId, mediaType, PageRequest.of(0, size))
                .stream()
                .map(this::toResponse)
                .toList();
        Double average = totals.getRatings() == 0
                ? null
                : (double) totals.getScoreSum() / totals.getRatings();
        return new TitleRecommendationsResponse(
                tmdbId, mediaType, totals.getRecommendations(), totals.getRatings(), average, items);
    }

    /**
     * Cambia el texto de una recomendación propia. No toca las valoraciones ni la contribución:
     * solo el autor puede editarla (403 en otro caso).
     */
    public RecommendationResponse editText(Long curatorId, Long recommendationId, String text) {
        Recommendation recommendation = recommendationRepository.findByIdForUpdate(recommendationId)
                .orElseThrow(() -> new NotFoundException(
                        "Recomendación no encontrada: " + recommendationId));
        if (!recommendation.getCurator().getId().equals(curatorId)) {
            throw new ForbiddenOperationException(
                    "No tienes permiso para editar esta recomendación");
        }
        recommendation.editText(text);
        return toResponse(recommendation);
    }

    /**
     * Retira todas las valoraciones que un usuario ha puesto (al borrar su cuenta) y recalcula
     * la contribución y los CP de los curadores afectados. Las recomendaciones se bloquean en
     * orden de id ascendente y siempre antes que el curador, como en rate/unrate.
     */
    public void withdrawRatingsOf(Long raterId) {
        for (Long recommendationId : recommendationRepository.findIdsRatedBy(raterId)) {
            Recommendation recommendation =
                    recommendationRepository.findByIdForUpdate(recommendationId).orElse(null);
            if (recommendation == null) {
                continue;
            }
            ratingRepository.findByRaterIdAndRecommendationId(raterId, recommendationId)
                    .ifPresent(rating -> {
                        recommendation.removeRating(rating.getScore());
                        ratingRepository.delete(rating);
                    });
            refreshContribution(recommendation);
        }
        ratingRepository.flush();
    }

    public void delete(Long curatorId, Long recommendationId) {
        // Mismo orden de bloqueos que rate/unrate (primero la recomendación, luego el curador)
        // para evitar interbloqueos.
        Recommendation recommendation = recommendationRepository.findByIdForUpdate(recommendationId)
                .orElseThrow(() -> new NotFoundException(
                        "Recomendación no encontrada: " + recommendationId));
        if (!recommendation.getCurator().getId().equals(curatorId)) {
            throw new ForbiddenOperationException(
                    "No tienes permiso para eliminar esta recomendación");
        }
        recommendationRepository.delete(recommendation);
        recalculateCriticPoints(recommendation.getCurator());
    }

    private void refreshContribution(Recommendation recommendation) {
        double contribution = contributionCalculator.contribution(
                recommendation.getRatingCount(),
                recommendation.getRatingSum(),
                PopularityInfo.of(recommendation.getPopularitySnapshot()));
        recommendation.setContribution(contribution);
        recalculateCriticPoints(recommendation.getCurator());
    }

    private void recalculateCriticPoints(User curator) {
        // Bloquea al curador antes de sumar: así las transacciones que tocan recomendaciones
        // distintas del mismo curador recalculan el total de una en una y cada una ve ya
        // confirmada la contribución de la anterior (si no, la última en confirmar la pisaba).
        userRepository.findByIdForUpdate(curator.getId());
        double total = recommendationRepository
                .findByCuratorIdOrderByCreatedAtDesc(curator.getId())
                .stream()
                .mapToDouble(Recommendation::getContribution)
                .sum();
        curator.setCriticPoints(total);
    }

    private RecommendationResponse toResponse(Recommendation r) {
        String posterUrl = r.getTitle().getPosterPath() != null
                ? "https://image.tmdb.org/t/p/w500" + r.getTitle().getPosterPath()
                : null;
        return new RecommendationResponse(
                r.getId(),
                r.getCurator().getId(),
                r.getCurator().getUsername(),
                r.getCurator().getAvatarUrl(),
                r.getCurator().getCriticPoints(),
                r.getTitle().getId(),
                r.getTitle().getTmdbId(),
                r.getTitle().getMediaType(),
                r.getTitle().getName(),
                posterUrl,
                r.getPopularitySnapshot(),
                r.getPopularitySnapshot() < hiddenGemThreshold,
                r.getText(),
                r.getRatingCount(),
                r.averageRating(),
                r.getContribution(),
                r.getCreatedAt()
        );
    }
}
