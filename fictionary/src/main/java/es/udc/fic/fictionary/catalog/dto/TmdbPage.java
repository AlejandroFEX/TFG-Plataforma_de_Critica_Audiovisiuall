package es.udc.fic.fictionary.catalog.dto;

import java.util.List;

/** Una página de resultados de TMDB junto con el total de páginas disponibles. */
public record TmdbPage<T>(List<T> results, int totalPages) {

    public static <T> TmdbPage<T> empty() {
        return new TmdbPage<>(List.of(), 0);
    }
}
