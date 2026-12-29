package es.udc.fic.fictionary.catalog;

import es.udc.fic.fictionary.common.NotFoundException;

import es.udc.fic.fictionary.catalog.dto.GenreResponse;
import es.udc.fic.fictionary.catalog.dto.SearchPageResponse;
import es.udc.fic.fictionary.catalog.dto.SeasonResponse;
import es.udc.fic.fictionary.catalog.dto.TmdbSeasonDto;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
import es.udc.fic.fictionary.catalog.dto.TitleResponse;
import es.udc.fic.fictionary.catalog.dto.TmdbGenreDto;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
import es.udc.fic.fictionary.catalog.dto.TmdbTvDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import es.udc.fic.fictionary.common.BadRequestException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@Transactional
public class CatalogService {

    /** Páginas de TMDB que se revisan cuando se combina texto + género (20 resultados/página). */
    private static final int FILTER_PAGES = 3;

    /** TMDB no sirve páginas por encima de la 500. */
    static final int TMDB_MAX_PAGE = 500;

    private final TitleRepository titleRepository;
    private final GenreRepository genreRepository;
    private final TmdbClient tmdbClient;
    private final TopTitlesRepository topTitlesRepository;
    private final double hiddenGemThreshold;

    /** Caché en memoria de id -> nombre de género por tipo (casi nunca cambian). */
    private final Map<MediaType, Map<Integer, String>> genreCache = new ConcurrentHashMap<>();

    public CatalogService(
            TitleRepository titleRepository,
            GenreRepository genreRepository,
            TmdbClient tmdbClient,
            TopTitlesRepository topTitlesRepository,
            @Value("${fictionary.catalog.hidden-gem-threshold:20.0}") double hiddenGemThreshold) {
        this.titleRepository = titleRepository;
        this.genreRepository = genreRepository;
        this.tmdbClient = tmdbClient;
        this.topTitlesRepository = topTitlesRepository;
        this.hiddenGemThreshold = hiddenGemThreshold;
    }

    // ------------------------------------------------------------------
    // Búsqueda y géneros
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<TitleResponse> search(String query, MediaType type, Integer genre, boolean niche,
                                      LocalDate from, LocalDate to) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() && genre == null) {
            return List.of();
        }
        validateRange(from, to);
        List<TitleResponse> results = new ArrayList<>();
        if (type == null || type == MediaType.MOVIE) {
            findMovies(q, genre, niche).forEach(dto -> results.add(movieToResponse(dto)));
        }
        if (type == null || type == MediaType.TV) {
            findTv(q, genre, niche).forEach(dto -> results.add(tvToResponse(dto)));
        }
        if (from == null && to == null) {
            return results;
        }
        return results.stream()
                .filter(r -> inRange(r.releaseDate(), from, to))
                .toList();
    }

    /**
     * Una página de resultados para el scroll infinito. Sin texto, género ni modo "joyas"
     * se muestran por defecto los títulos recomendados por los críticos con más Critic Points.
     */
    @Transactional(readOnly = true)
    public SearchPageResponse browse(String query, MediaType type, Integer genre,
                                     boolean niche, int page, LocalDate from, LocalDate to) {
        validateRange(from, to);
        String q = query == null ? "" : query.trim();
        int current = Math.max(1, Math.min(page, TMDB_MAX_PAGE));
        if (q.isEmpty() && genre == null && !niche && from == null && to == null) {
            return topCriticsPage(type, current);
        }
        List<TitleResponse> results = new ArrayList<>();
        int totalPages = 0;
        if (type == null || type == MediaType.MOVIE) {
            TmdbPage<TmdbMovieDto> movies = tmdbClient.moviePage(q, genre, niche, current, from, to);
            movies.results().stream()
                    .filter(m -> genre == null
                            || (m.genreIds() != null && m.genreIds().contains(genre)))
                    .filter(m -> inRange(m.releaseDate(), from, to))
                    .forEach(m -> results.add(movieToResponse(m)));
            totalPages = Math.max(totalPages, movies.totalPages());
        }
        if (type == null || type == MediaType.TV) {
            TmdbPage<TmdbTvDto> series = tmdbClient.tvPage(q, genre, niche, current, from, to);
            series.results().stream()
                    .filter(t -> genre == null
                            || (t.genreIds() != null && t.genreIds().contains(genre)))
                    .filter(t -> inRange(t.firstAirDate(), from, to))
                    .forEach(t -> results.add(tvToResponse(t)));
            totalPages = Math.max(totalPages, series.totalPages());
        }
        totalPages = Math.min(totalPages, TMDB_MAX_PAGE);
        return new SearchPageResponse(results, current, totalPages, current < totalPages);
    }

    static final LocalDate MIN_DATE = LocalDate.of(1888, 1, 1);
    static final LocalDate MAX_DATE = LocalDate.of(2100, 12, 31);

    /** Fecha exacta (from = to) o intervalo; cualquiera de los extremos puede faltar. */
    private static void validateRange(LocalDate from, LocalDate to) {
        if ((from != null && (from.isBefore(MIN_DATE) || from.isAfter(MAX_DATE)))
                || (to != null && (to.isBefore(MIN_DATE) || to.isAfter(MAX_DATE)))) {
            throw new BadRequestException(
                    "Las fechas deben estar entre " + MIN_DATE + " y " + MAX_DATE);
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("La fecha inicial no puede ser posterior a la final");
        }
    }

    /** ¿Cae la fecha de estreno en el rango (extremos incluidos)? Sin fecha no cumple un filtro. */
    private static boolean inRange(LocalDate date, LocalDate from, LocalDate to) {
        if (from == null && to == null) return true;
        if (date == null) return false;
        return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }

    /** Tamaño de página del catálogo por defecto. */
    static final int DEFAULT_PAGE_SIZE = 20;

    /** Títulos recomendados por los críticos con más CP (en general, sin filtrar por género). */
    private SearchPageResponse topCriticsPage(MediaType type, int current) {
        Page<Long> ids = topTitlesRepository.findTopTitleIds(
                type, PageRequest.of(current - 1, DEFAULT_PAGE_SIZE));
        if (ids.isEmpty()) {
            return new SearchPageResponse(List.of(), current, ids.getTotalPages(), false);
        }
        Map<Long, Title> byId = topTitlesRepository.findWithGenres(ids.getContent()).stream()
                .collect(Collectors.toMap(Title::getId, t -> t));
        List<TitleResponse> results = ids.getContent().stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(this::toResponse)
                .toList();
        return new SearchPageResponse(results, current, ids.getTotalPages(), ids.hasNext());
    }

    private List<TmdbMovieDto> findMovies(String query, Integer genre, boolean niche) {
        if (query.isEmpty()) {
            return tmdbClient.discoverMovies(genre, niche);
        }
        List<TmdbMovieDto> found = new ArrayList<>();
        int pages = genre == null ? 1 : FILTER_PAGES;
        for (int page = 1; page <= pages; page++) {
            List<TmdbMovieDto> batch = tmdbClient.searchMovies(query, page);
            if (batch.isEmpty()) break;
            found.addAll(batch);
        }
        if (genre == null) return found;
        return found.stream()
                .filter(m -> m.genreIds() != null && m.genreIds().contains(genre))
                .toList();
    }

    private List<TmdbTvDto> findTv(String query, Integer genre, boolean niche) {
        if (query.isEmpty()) {
            return tmdbClient.discoverTv(genre, niche);
        }
        List<TmdbTvDto> found = new ArrayList<>();
        int pages = genre == null ? 1 : FILTER_PAGES;
        for (int page = 1; page <= pages; page++) {
            List<TmdbTvDto> batch = tmdbClient.searchTv(query, page);
            if (batch.isEmpty()) break;
            found.addAll(batch);
        }
        if (genre == null) return found;
        return found.stream()
                .filter(t -> t.genreIds() != null && t.genreIds().contains(genre))
                .toList();
    }

    /** Géneros de TMDB. Sin tipo: películas y series fusionadas. Si TMDB falla, los de la BD. */
    @Transactional(readOnly = true)
    public List<GenreResponse> getGenres(MediaType type) {
        Map<Integer, String> merged = new HashMap<>();
        if (type == null || type == MediaType.MOVIE) {
            merged.putAll(genreNames(MediaType.MOVIE));
        }
        if (type == null || type == MediaType.TV) {
            merged.putAll(genreNames(MediaType.TV));
        }
        if (merged.isEmpty()) {
            genreRepository.findAllByOrderByNameAsc()
                    .forEach(g -> merged.put(g.getTmdbGenreId(), g.getName()));
        }
        return merged.entrySet().stream()
                .map(e -> new GenreResponse(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(GenreResponse::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private Map<Integer, String> genreNames(MediaType type) {
        Map<Integer, String> cached = genreCache.get(type);
        if (cached != null) return cached;
        Map<Integer, String> fresh = tmdbClient.getGenres(type).stream()
                .collect(Collectors.toMap(TmdbGenreDto::id, TmdbGenreDto::name, (a, b) -> a));
        if (!fresh.isEmpty()) {
            genreCache.put(type, fresh);   // no se cachea un fallo de TMDB
        }
        return fresh;
    }

    private Set<String> namesFor(List<Integer> ids, MediaType type) {
        if (ids == null || ids.isEmpty()) return Set.of();
        Map<Integer, String> names = genreNames(type);
        return ids.stream()
                .map(names::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    // ------------------------------------------------------------------
    // Detalle de un título
    // ------------------------------------------------------------------

    public TitleResponse getOrFetchTitle(long tmdbId, MediaType mediaType) {
        return titleRepository
                .findByTmdbIdAndMediaType(tmdbId, mediaType)
                .map(title -> {
                    if (isStale(title) || title.getGenres().isEmpty()
                            || (mediaType == MediaType.TV && title.getSeasons().isEmpty())) {
                        refreshFromTmdb(title, mediaType);
                    }
                    return toResponse(title);
                })
                .orElseGet(() -> fetchAndSave(tmdbId, mediaType));
    }

    private TitleResponse fetchAndSave(long tmdbId, MediaType mediaType) {
        Title title;
        if (mediaType == MediaType.MOVIE) {
            TmdbMovieDto dto = tmdbClient.getMovie(tmdbId);
            if (dto == null) throw new NotFoundException("Título no encontrado en TMDB: " + tmdbId);
            title = new Title(dto.id(), MediaType.MOVIE,
                    dto.title(), dto.popularity(), dto.voteCount());
            title.setOverview(dto.overview());
            title.setPosterPath(dto.posterPath());
            title.setReleaseDate(dto.releaseDate());
            applyGenres(title, dto.genres());
        } else {
            TmdbTvDto dto = tmdbClient.getTv(tmdbId);
            if (dto == null) throw new NotFoundException("Título no encontrado en TMDB: " + tmdbId);
            title = new Title(dto.id(), MediaType.TV,
                    dto.name(), dto.popularity(), dto.voteCount());
            title.setOverview(dto.overview());
            title.setPosterPath(dto.posterPath());
            title.setReleaseDate(dto.firstAirDate());
            applyGenres(title, dto.genres());
            title.replaceSeasons(toSeasons(dto.seasons()));
        }
        titleRepository.save(title);
        return toResponse(title);
    }

    private void refreshFromTmdb(Title title, MediaType mediaType) {
        if (mediaType == MediaType.MOVIE) {
            TmdbMovieDto dto = tmdbClient.getMovie(title.getTmdbId());
            if (dto != null) {
                title.refreshPopularity(dto.popularity(), dto.voteCount());
                applyGenres(title, dto.genres());
            }
        } else {
            TmdbTvDto dto = tmdbClient.getTv(title.getTmdbId());
            if (dto != null) {
                title.refreshPopularity(dto.popularity(), dto.voteCount());
                applyGenres(title, dto.genres());
                title.replaceSeasons(toSeasons(dto.seasons()));
            }
        }
    }

    private static List<Season> toSeasons(List<TmdbSeasonDto> dtos) {
        if (dtos == null) return List.of();
        return dtos.stream()
                .map(s -> new Season(s.seasonNumber(), s.name(), s.episodeCount(), s.airDate()))
                .sorted(Comparator.comparingInt(Season::getNumber))
                .toList();
    }

    private void applyGenres(Title title, List<TmdbGenreDto> dtos) {
        if (dtos == null) return;
        for (TmdbGenreDto g : dtos) {
            Genre genre = genreRepository.findByTmdbGenreId(g.id())
                    .orElseGet(() -> genreRepository.save(new Genre(g.id(), g.name())));
            title.getGenres().add(genre);
        }
    }

    private boolean isStale(Title title) {
        return title.getFetchedAt().plusSeconds(86400).isBefore(Instant.now());
    }

    // ------------------------------------------------------------------
    // Conversión a respuesta
    // ------------------------------------------------------------------

    private TitleResponse movieToResponse(TmdbMovieDto dto) {
        return new TitleResponse(
                null,
                dto.id(),
                MediaType.MOVIE,
                dto.title(),
                dto.overview(),
                tmdbClient.buildPosterUrl(dto.posterPath()),
                dto.releaseDate(),
                dto.popularity(),
                dto.voteCount(),
                dto.popularity() < hiddenGemThreshold,
                namesFor(dto.genreIds(), MediaType.MOVIE),
                List.of()
        );
    }

    private TitleResponse tvToResponse(TmdbTvDto dto) {
        return new TitleResponse(
                null,
                dto.id(),
                MediaType.TV,
                dto.name(),
                dto.overview(),
                tmdbClient.buildPosterUrl(dto.posterPath()),
                dto.firstAirDate(),
                dto.popularity(),
                dto.voteCount(),
                dto.popularity() < hiddenGemThreshold,
                namesFor(dto.genreIds(), MediaType.TV),
                List.of()
        );
    }

    private TitleResponse toResponse(Title title) {
        Set<String> genres = title.getGenres().stream()
                .map(Genre::getName)
                .collect(Collectors.toSet());
        return new TitleResponse(
                title.getId(),
                title.getTmdbId(),
                title.getMediaType(),
                title.getName(),
                title.getOverview(),
                tmdbClient.buildPosterUrl(title.getPosterPath()),
                title.getReleaseDate(),
                title.getPopularity(),
                title.getVoteCount(),
                title.getPopularity() < hiddenGemThreshold,
                genres,
                title.getSeasons().stream()
                        .map(se -> new SeasonResponse(se.getNumber(), se.getName(),
                                se.getEpisodeCount(), se.getAirDate()))
                        .toList()
        );
    }
}
