package es.udc.fic.fictionary.catalog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.util.List;

public record TmdbTvDto(
        long id,

        @JsonProperty("name")
        String name,

        String overview,

        @JsonProperty("poster_path")
        String posterPath,

        @JsonProperty("first_air_date")
        LocalDate firstAirDate,

        double popularity,

        @JsonProperty("vote_count")
        int voteCount,

        @JsonProperty("genre_ids")
        List<Integer> genreIds,

        @JsonProperty("genres")
        List<TmdbGenreDto> genres,

        /** Solo viene en el detalle de una serie (/tv/{id}); null en las búsquedas. */
        @JsonProperty("seasons")
        List<TmdbSeasonDto> seasons
) {
    /** Constructor sin temporadas (resultados de búsqueda y pruebas). */
    public TmdbTvDto(long id, String name, String overview, String posterPath,
                     LocalDate firstAirDate, double popularity, int voteCount,
                     List<Integer> genreIds, List<TmdbGenreDto> genres) {
        this(id, name, overview, posterPath, firstAirDate, popularity, voteCount,
                genreIds, genres, null);
    }
}
