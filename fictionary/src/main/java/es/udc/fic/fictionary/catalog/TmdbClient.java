package es.udc.fic.fictionary.catalog;

import com.fasterxml.jackson.annotation.JsonProperty;
import es.udc.fic.fictionary.catalog.dto.TmdbGenreDto;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
import es.udc.fic.fictionary.catalog.dto.TmdbWatchProvidersDto;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
import es.udc.fic.fictionary.catalog.dto.TmdbTvDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

@Component
public class TmdbClient {

    private static final String POSTER_BASE_URL = "https://image.tmdb.org/t/p/w500";
    /** En modo "joyas": ignora títulos sin votos para no devolver basura sin valorar. */
    private static final int NICHE_MIN_VOTES = 20;

    private final RestClient restClient;
    private final String apiKey;

    public TmdbClient(
            @Value("${fictionary.tmdb.base-url}") String baseUrl,
            @Value("${fictionary.tmdb.api-key}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public List<TmdbMovieDto> searchMovies(String query, int page) {
        try {
            MovieSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search/movie")
                            .queryParam("api_key", apiKey)
                            .queryParam("query", query)
                            .queryParam("language", "es-ES")
                            .queryParam("page", page)
                            .build())
                    .retrieve()
                    .body(MovieSearchResponse.class);
            return response != null && response.results() != null
                    ? response.results() : Collections.emptyList();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public List<TmdbTvDto> searchTv(String query, int page) {
        try {
            TvSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search/tv")
                            .queryParam("api_key", apiKey)
                            .queryParam("query", query)
                            .queryParam("language", "es-ES")
                            .queryParam("page", page)
                            .build())
                    .retrieve()
                    .body(TvSearchResponse.class);
            return response != null && response.results() != null
                    ? response.results() : Collections.emptyList();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /** Explora por género sin texto de búsqueda. niche = las menos populares primero. */
    public List<TmdbMovieDto> discoverMovies(int genreId, boolean niche) {
        try {
            MovieSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/discover/movie")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", "es-ES")
                            .queryParam("with_genres", genreId)
                            .queryParam("sort_by", niche ? "popularity.asc" : "popularity.desc")
                            .queryParam("vote_count.gte", niche ? NICHE_MIN_VOTES : 0)
                            .queryParam("page", 1)
                            .build())
                    .retrieve()
                    .body(MovieSearchResponse.class);
            return response != null && response.results() != null
                    ? response.results() : Collections.emptyList();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public List<TmdbTvDto> discoverTv(int genreId, boolean niche) {
        try {
            TvSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/discover/tv")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", "es-ES")
                            .queryParam("with_genres", genreId)
                            .queryParam("sort_by", niche ? "popularity.asc" : "popularity.desc")
                            .queryParam("vote_count.gte", niche ? NICHE_MIN_VOTES : 0)
                            .queryParam("page", 1)
                            .build())
                    .retrieve()
                    .body(TvSearchResponse.class);
            return response != null && response.results() != null
                    ? response.results() : Collections.emptyList();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /**
     * Una página de películas. Con texto usa /search; sin texto usa /discover
     * (opcionalmente por género y con las menos populares primero si niche).
     */
    public TmdbPage<TmdbMovieDto> moviePage(String query, Integer genre, boolean niche, int page,
                                            LocalDate from, LocalDate to) {
        boolean search = query != null && !query.isBlank();
        try {
            MovieSearchResponse response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(search ? "/search/movie" : "/discover/movie")
                                .queryParam("api_key", apiKey)
                                .queryParam("language", "es-ES")
                                .queryParam("page", page);
                        if (search) {
                            uriBuilder.queryParam("query", query);
                            // /search solo admite año; el rango exacto se aplica después en el servicio
                            Integer year = sameYear(from, to);
                            if (year != null) {
                                uriBuilder.queryParam("primary_release_year", year);
                            }
                        } else {
                            if (genre != null) {
                                uriBuilder.queryParam("with_genres", genre);
                            }
                            if (from != null) {
                                uriBuilder.queryParam("primary_release_date.gte", from);
                            }
                            if (to != null) {
                                uriBuilder.queryParam("primary_release_date.lte", to);
                            }
                            uriBuilder.queryParam("sort_by", niche ? "popularity.asc" : "popularity.desc")
                                    .queryParam("vote_count.gte", niche ? NICHE_MIN_VOTES : 0);
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .body(MovieSearchResponse.class);
            if (response == null || response.results() == null) {
                return TmdbPage.empty();
            }
            return new TmdbPage<>(response.results(),
                    response.totalPages() == null ? 1 : response.totalPages());
        } catch (Exception e) {
            return TmdbPage.empty();
        }
    }

    /** Año común de las dos fechas, o null si falta alguna o son de años distintos. */
    private static Integer sameYear(LocalDate from, LocalDate to) {
        return from != null && to != null && from.getYear() == to.getYear() ? from.getYear() : null;
    }

    /** Igual que {@link #moviePage} pero para series. */
    public TmdbPage<TmdbTvDto> tvPage(String query, Integer genre, boolean niche, int page,
                                      LocalDate from, LocalDate to) {
        boolean search = query != null && !query.isBlank();
        try {
            TvSearchResponse response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path(search ? "/search/tv" : "/discover/tv")
                                .queryParam("api_key", apiKey)
                                .queryParam("language", "es-ES")
                                .queryParam("page", page);
                        if (search) {
                            uriBuilder.queryParam("query", query);
                            Integer year = sameYear(from, to);
                            if (year != null) {
                                uriBuilder.queryParam("first_air_date_year", year);
                            }
                        } else {
                            if (genre != null) {
                                uriBuilder.queryParam("with_genres", genre);
                            }
                            if (from != null) {
                                uriBuilder.queryParam("first_air_date.gte", from);
                            }
                            if (to != null) {
                                uriBuilder.queryParam("first_air_date.lte", to);
                            }
                            uriBuilder.queryParam("sort_by", niche ? "popularity.asc" : "popularity.desc")
                                    .queryParam("vote_count.gte", niche ? NICHE_MIN_VOTES : 0);
                        }
                        return uriBuilder.build();
                    })
                    .retrieve()
                    .body(TvSearchResponse.class);
            if (response == null || response.results() == null) {
                return TmdbPage.empty();
            }
            return new TmdbPage<>(response.results(),
                    response.totalPages() == null ? 1 : response.totalPages());
        } catch (Exception e) {
            return TmdbPage.empty();
        }
    }

    /** Lista completa de géneros de TMDB (con nombre en español). */
    public List<TmdbGenreDto> getGenres(MediaType type) {
        String path = type == MediaType.MOVIE ? "/genre/movie/list" : "/genre/tv/list";
        try {
            GenreListResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(path)
                            .queryParam("api_key", apiKey)
                            .queryParam("language", "es-ES")
                            .build())
                    .retrieve()
                    .body(GenreListResponse.class);
            return response != null && response.genres() != null
                    ? response.genres() : Collections.emptyList();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public TmdbMovieDto getMovie(long tmdbId) {
        try {
            return restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/movie/{id}")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", "es-ES")
                            .build(tmdbId))
                    .retrieve()
                    .body(TmdbMovieDto.class);
        } catch (Exception e) {
            return null;
        }
    }

    public TmdbTvDto getTv(long tmdbId) {
        try {
            return restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/tv/{id}")
                            .queryParam("api_key", apiKey)
                            .queryParam("language", "es-ES")
                            .build(tmdbId))
                    .retrieve()
                    .body(TmdbTvDto.class);
        } catch (Exception e) {
            return null;
        }
    }

    /** Plataformas de streaming por país (datos de JustWatch servidos por TMDB). */
    public TmdbWatchProvidersDto getWatchProviders(long tmdbId, MediaType type) {
        String kind = type == MediaType.MOVIE ? "movie" : "tv";
        try {
            return restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/{kind}/{id}/watch/providers")
                            .queryParam("api_key", apiKey)
                            .build(kind, tmdbId))
                    .retrieve()
                    .body(TmdbWatchProvidersDto.class);
        } catch (Exception e) {
            return null;
        }
    }

    public String buildPosterUrl(String posterPath) {
        if (posterPath == null || posterPath.isBlank()) return null;
        return POSTER_BASE_URL + posterPath;
    }

    private record MovieSearchResponse(
            @JsonProperty("results") List<TmdbMovieDto> results,
            @JsonProperty("total_pages") Integer totalPages
    ) {}

    private record TvSearchResponse(
            @JsonProperty("results") List<TmdbTvDto> results,
            @JsonProperty("total_pages") Integer totalPages
    ) {}

    private record GenreListResponse(
            @JsonProperty("genres") List<TmdbGenreDto> genres
    ) {}
}
