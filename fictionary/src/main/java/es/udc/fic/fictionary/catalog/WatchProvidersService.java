package es.udc.fic.fictionary.catalog;

import es.udc.fic.fictionary.catalog.dto.TmdbWatchProvidersDto;
import es.udc.fic.fictionary.catalog.dto.WatchProvidersResponse;
import es.udc.fic.fictionary.catalog.dto.WatchProvidersResponse.ProviderItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Dónde ver un título en la región configurada. Datos de JustWatch servidos por TMDB. */
@Service
public class WatchProvidersService {

    private static final Duration TTL = Duration.ofHours(6);
    private static final String LOGO_BASE_URL = "https://image.tmdb.org/t/p/w92";

    private record Cached(WatchProvidersResponse value, Instant expiresAt) {}

    private final TmdbClient tmdbClient;
    private final String region;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public WatchProvidersService(
            TmdbClient tmdbClient,
            @Value("${fictionary.tmdb.watch-region:ES}") String region) {
        this.tmdbClient = tmdbClient;
        this.region = region;
    }

    public WatchProvidersResponse get(long tmdbId, MediaType type) {
        String key = type + ":" + tmdbId;
        Cached hit = cache.get(key);
        if (hit != null && hit.expiresAt().isAfter(Instant.now())) {
            return hit.value();
        }

        TmdbWatchProvidersDto dto = tmdbClient.getWatchProviders(tmdbId, type);
        if (dto == null) {
            // TMDB no ha respondido: no se guarda en caché para reintentarlo en la próxima visita
            return WatchProvidersResponse.unavailable(region);
        }
        WatchProvidersResponse response = toResponse(dto);
        cache.put(key, new Cached(response, Instant.now().plus(TTL)));
        return response;
    }

    private WatchProvidersResponse toResponse(TmdbWatchProvidersDto dto) {
        TmdbWatchProvidersDto.Region data = dto.results() == null ? null : dto.results().get(region);
        if (data == null) {
            return WatchProvidersResponse.unavailable(region);
        }
        List<ProviderItem> flatrate = items(data.flatrate());
        List<ProviderItem> rent = items(data.rent());
        List<ProviderItem> buy = items(data.buy());
        boolean available = !(flatrate.isEmpty() && rent.isEmpty() && buy.isEmpty());
        return new WatchProvidersResponse(region, data.link(), flatrate, rent, buy, available);
    }

    private static List<ProviderItem> items(List<TmdbWatchProvidersDto.Provider> providers) {
        if (providers == null) {
            return List.of();
        }
        return providers.stream()
                .map(p -> new ProviderItem(p.providerId(), p.providerName(),
                        p.logoPath() == null ? null : LOGO_BASE_URL + p.logoPath()))
                .toList();
    }
}
