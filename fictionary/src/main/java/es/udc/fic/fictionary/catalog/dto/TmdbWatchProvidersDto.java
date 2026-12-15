package es.udc.fic.fictionary.catalog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/** Respuesta de TMDB /watch/providers: plataformas por país (datos de JustWatch). */
public record TmdbWatchProvidersDto(
        @JsonProperty("results") Map<String, Region> results
) {
    public record Region(
            @JsonProperty("link") String link,
            @JsonProperty("flatrate") List<Provider> flatrate,
            @JsonProperty("rent") List<Provider> rent,
            @JsonProperty("buy") List<Provider> buy
    ) {}

    public record Provider(
            @JsonProperty("provider_id") int providerId,
            @JsonProperty("provider_name") String providerName,
            @JsonProperty("logo_path") String logoPath
    ) {}
}
