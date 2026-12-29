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

    static final int TOTAL_SHOWN = 30;
    static final int MOVIES_SHOWN = 21;
    static final int SERIES_SHOWN = 9;
    static final int MOVIE_PAGES = 3;
    static final int SERIES_PAGES = 2;

    /** Páginas de TMDB (ordenado por popularidad) de las que se sortea: ni los éxitos más obvios ni lo desconocido. */
    static final int FIRST_PAGE = 2;
    static final int LAST_PAGE = 12;

    /** Críticos sugeridos que se devuelven como máximo. */
    public static final int MAX_SUGGESTED = 5;

    /** Nota mínima con la que una valoración cuenta como «me ha gustado» para afinar los gustos. */
    public static final int MIN_POSITIVE_SCORE = 7;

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

    /**
     * 30 títulos al azar para 3 pantallas de 10: salen de varias páginas distintas de TMDB
     * (medianamente populares) y no se repite ninguno.
     */
    @Transactional(readOnly = true)
    public List<OnboardingTitleResponse> randomTitles() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Integer> pages = new ArrayList<>();
        for (int p = FIRST_PAGE; p <= LAST_PAGE; p++) pages.add(p);
        Collections.shuffle(pages, random);

        Map<String, OnboardingTitleResponse> movies = new LinkedHashMap<>();
        for (int i = 0; i < MOVIE_PAGES; i++) {
            TmdbPage<TmdbMovieDto> page = tmdbClient.moviePage(null, null, false, pages.get(i), null, null);
            if (page == null || page.results() == null) continue;
            for (TmdbMovieDto m : page.results()) {
                if (usable(m.posterPath(), m.genreIds())) {
                    movies.putIfAbsent("M" + m.id(), new OnboardingTitleResponse(m.id(),
                            MediaType.MOVIE, m.title(), tmdbClient.buildPosterUrl(m.posterPath()),
                            m.releaseDate(), m.genreIds()));
                }
            }
        }
        Map<String, OnboardingTitleResponse> series = new LinkedHashMap<>();
        for (int i = MOVIE_PAGES; i < MOVIE_PAGES + SERIES_PAGES; i++) {
            TmdbPage<TmdbTvDto> page = tmdbClient.tvPage(null, null, false, pages.get(i), null, null);
            if (page == null || page.results() == null) continue;
            for (TmdbTvDto t : page.results()) {
                if (usable(t.posterPath(), t.genreIds())) {
                    series.putIfAbsent("T" + t.id(), new OnboardingTitleResponse(t.id(),
                            MediaType.TV, t.name(), tmdbClient.buildPosterUrl(t.posterPath()),
                            t.firstAirDate(), t.genreIds()));
                }
            }
        }
        List<OnboardingTitleResponse> movieList = new ArrayList<>(movies.values());
        List<OnboardingTitleResponse> seriesList = new ArrayList<>(series.values());
        Collections.shuffle(movieList, random);
        Collections.shuffle(seriesList, random);

        List<OnboardingTitleResponse> result = new ArrayList<>();
        result.addAll(movieList.subList(0, Math.min(MOVIES_SHOWN, movieList.size())));
        result.addAll(seriesList.subList(0, Math.min(SERIES_SHOWN, seriesList.size())));
        // Si faltan de un tipo, se completa con el otro hasta TOTAL_SHOWN
        List<OnboardingTitleResponse> rest = new ArrayList<>();
        rest.addAll(movieList.subList(Math.min(MOVIES_SHOWN, movieList.size()), movieList.size()));
        rest.addAll(seriesList.subList(Math.min(SERIES_SHOWN, seriesList.size()), seriesList.size()));
        Collections.shuffle(rest, random);
        for (OnboardingTitleResponse extra : rest) {
            if (result.size() >= TOTAL_SHOWN) break;
            result.add(extra);
        }
        Collections.shuffle(result, random);
        return result;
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
     * Peso de cada género en el gusto del usuario: lo elegido en el onboarding (1 por título)
     * más lo que demuestra al valorar (de 1 a 2 por valoración de {@link #MIN_POSITIVE_SCORE}
     * o más). Se recalcula con cada valoración, de mayor a menor peso.
     */
    Map<Integer, Double> tasteWeights(long userId) {
        Map<Integer, Double> combined = new LinkedHashMap<>();
        preferenceRepository.weights(userId)
                .forEach((genreId, weight) -> combined.merge(genreId, (double) weight, Double::sum));
        preferenceRepository.positiveRatingGenreAffinity(userId, MIN_POSITIVE_SCORE)
                .forEach((genreId, weight) -> combined.merge(genreId, weight, Double::sum));
        Map<Integer, Double> sorted = new LinkedHashMap<>();
        combined.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** Gusto actual del usuario (para mostrarlo junto a los críticos sugeridos). */
    @Transactional(readOnly = true)
    public TasteResponse taste(long userId) {
        return new TasteResponse(tasteWeights(userId).entrySet().stream()
                .map(e -> new TasteResponse.GenreWeight(e.getKey(),
                        Math.round(e.getValue() * 100.0) / 100.0))
                .toList());
    }

    /**
     * Críticos que más suman al gusto del usuario: se puntúa cada recomendación con la
     * contribución de la fórmula de Critic Points ponderada por cuánto encaja su título con los
     * géneros que gustan (elegidos al registrarse y valorados bien después), sin él mismo ni
     * los que ya sigue. Sin gustos conocidos: el ranking global.
     */
    @Transactional(readOnly = true)
    public List<RankingEntryResponse> suggestedCritics(long userId) {
        Map<Integer, Double> taste = tasteWeights(userId);
        List<RankingEntryResponse> candidates = taste.isEmpty()
                ? criticRankingService.rank(List.of(), "any")
                : criticRankingRepository.rankByTaste(taste, CriticRankingService.MAX_CRITICS);

        Set<Long> excluded = new HashSet<>(followRepository.findFollowedIds(userId));
        excluded.add(userId);
        return candidates.stream()
                .filter(c -> !excluded.contains(c.id()))
                .limit(MAX_SUGGESTED)
                .toList();
    }
}
