package es.udc.fic.fictionary.catalog.dto;

import java.util.List;

/** Dónde ver un título en una región: suscripción, alquiler o compra. */
public record WatchProvidersResponse(
        String region,
        String link,
        List<ProviderItem> flatrate,
        List<ProviderItem> rent,
        List<ProviderItem> buy,
        boolean available
) {
    public record ProviderItem(int id, String name, String logoUrl) {}

    public static WatchProvidersResponse unavailable(String region) {
        return new WatchProvidersResponse(region, null, List.of(), List.of(), List.of(), false);
    }
}
