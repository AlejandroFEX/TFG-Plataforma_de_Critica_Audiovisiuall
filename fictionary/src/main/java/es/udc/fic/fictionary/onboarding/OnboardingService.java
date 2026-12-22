package es.udc.fic.fictionary.onboarding;

import es.udc.fic.fictionary.catalog.MediaType;
import es.udc.fic.fictionary.catalog.TmdbClient;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
import es.udc.fic.fictionary.catalog.dto.TmdbTvDto;
import es.udc.fic.fictionary.common.NotFoundException;
import es.udc.fic.fictionary.ranking.CriticRankingRepository;
import es.udc.fic.fictionary.ranking.CriticRankingService;
import es.udc.fic.fictionary.social.FollowRepository;
import es.udc.fic.fictionary.user.UserRepository;
import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Onboarding de gustos (como Netflix al registrarse) y críticos sugeridos según esos gustos.
 */
@Service
@Transactional
public class OnboardingService {

    static final int MOVIES_SHOWN = 9;
    static final int SERIES_SHOWN = 3;

    /** Páginas de TMDB (ordenado por popularidad) de las que se sortea: ni los éxitos más obvios ni lo desconocido. */
    static final int FIRST_PAGE = 2;
    static final int LAST_PAGE = 12;

    /** Géneros que se tienen en cuenta para sugerir críticos. */
    static final int TOP_GENRES = 3;

    /** Críticos sugeridos que se devuelven como máximo. */
    public static final int MAX_SUGGESTED = 8;

    private final TmdbClient tmdbClient;
    private final PreferenceRepository preferenceRepository;
    private final CriticRankingRepository criticRankingRepository;
    private final CriticRankingService criticRankingService;
    private final FollowRepository followRepository;
    private final UserRepository userRepository;

    public OnboardingService(TmdbClient tmdbClient,
                             PreferenceRepository preferenceRepository,
                             CriticRankingRepository criticRankingRepository,
                             CriticRankingService criticRankingService,
                             FollowRepository followRepository,
                             UserRepository userRepository) {
        this.tmdbClient = tmdbClient;
        this.preferenceRepository = preferenceRepository;
        this.criticRankingRepository = criticRankingRepository;
        this.criticRankingService = criticRankingService;
        this.followRepository = followRepository;
        this.userRepository = userRepository;
    }

    // ------------------------------------------------------------------ títulos al azar

    @Transactional(readOnly = true)
    public List<OnboardingTitleResponse> randomTitles() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<OnboardingTitleResponse> movies = new ArrayList<>();
        List<OnboardingTitleResponse> series = new ArrayList<>();

        TmdbPage<TmdbMovieDto> moviePage =
                tmdbClient.moviePage(null, null, false, randomPage(random));
        if (moviePage != null && moviePage.results() != null) {
            for (TmdbMovieDto m : moviePage.results()) {
                if (usable(m.posterPath(), m.genreIds())) {
                    movies.add(new OnboardingTitleResponse(m.id(), MediaType.MOVIE, m.title(),
                            tmdbClient.buildPosterUrl(m.posterPath()), m.releaseDate(), m.genreIds()));
                }
            }
        }
        TmdbPage<TmdbTvDto> tvPage = tmdbClient.tvPage(null, null, false, randomPage(random));
        if (tvPage != null && tvPage.results() != null) {
            for (TmdbTvDto t : tvPage.results()) {
                if (usable(t.posterPath(), t.genreIds())) {
                    series.add(new OnboardingTitleResponse(t.id(), MediaType.TV, t.name(),
                            tmdbClient.buildPosterUrl(t.posterPath()), t.firstAirDate(), t.genreIds()));
                }
            }
        }
        Collections.shuffle(movies, random);
        Collections.shuffle(series, random);

        List<OnboardingTitleResponse> result = new ArrayList<>();
        result.addAll(movies.subList(0, Math.min(MOVIES_SHOWN, movies.size())));
        result.addAll(series.subList(0, Math.min(SERIES_SHOWN, series.size())));
        Collections.shuffle(result, random);
        return result;
    }

    private static int randomPage(ThreadLocalRandom random) {
        return random.nextInt(FIRST_PAGE, LAST_PAGE + 1);
    }

    private static boolean usable(String posterPath, List<Integer> genreIds) {
        return posterPath != null && genreIds != null && !genreIds.isEmpty();
    }

    // ------------------------------------------------------------------ preferencias

    @Transactional(readOnly = true)
    public PreferencesResponse getPreferences(long userId) {
        return toResponse(userId, preferenceRepository.weights(userId));
    }

    public PreferencesResponse savePreferences(long userId, PreferencesRequest request) {
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Usuario no encontrado: " + userId);
        }
        // Un mismo título repetido en la petición cuenta una sola vez
        Set<String> seen = new HashSet<>();
        Map<Integer, Integer> weights = new LinkedHashMap<>();
        for (PreferencesRequest.Selection s : request.selections()) {
            if (!seen.add(s.mediaType() + ":" + s.tmdbId())) {
                continue;
            }
            for (Integer genreId : new HashSet<>(s.genreIds())) {
                weights.merge(genreId, 1, Integer::sum);
            }
        }
        preferenceRepository.replace(userId, weights);
        return toResponse(userId, preferenceRepository.weights(userId));
    }

    private PreferencesResponse toResponse(long userId, Map<Integer, Integer> weights) {
        List<PreferencesResponse.GenreWeight> genres = weights.entrySet().stream()
                .map(e -> new PreferencesResponse.GenreWeight(e.getKey(), e.getValue()))
                .toList();
        return new PreferencesResponse(preferenceRepository.isCompleted(userId), genres);
    }

    // ------------------------------------------------------------------ críticos sugeridos

    /**
     * Críticos con más Critic Points en los géneros preferidos del usuario (como mucho los 3
     * de más peso), sin él mismo ni los que ya sigue. Sin preferencias: el ranking global.
     */
    @Transactional(readOnly = true)
    public List<RankingEntryResponse> suggestedCritics(long userId) {
        List<Integer> topGenres = preferenceRepository.weights(userId).keySet().stream()
                .limit(TOP_GENRES)
                .toList();
        List<RankingEntryResponse> candidates = topGenres.isEmpty()
                ? criticRankingService.rank(List.of(), "any")
                : criticRankingRepository.rankByGenres(
                        topGenres, 1, CriticRankingService.MAX_CRITICS);

        Set<Long> excluded = new HashSet<>(followRepository.findFollowedIds(userId));
        excluded.add(userId);
        return candidates.stream()
                .filter(c -> !excluded.contains(c.id()))
                .limit(MAX_SUGGESTED)
                .toList();
    }
}
