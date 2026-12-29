package es.udc.fic.fictionary.catalog.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

/** Temporada tal y como la devuelve TMDB en el detalle de una serie. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TmdbSeasonDto(
        @JsonProperty("season_number") int seasonNumber,
        String name,
        @JsonProperty("episode_count") int episodeCount,
        @JsonProperty("air_date") LocalDate airDate
) {}
