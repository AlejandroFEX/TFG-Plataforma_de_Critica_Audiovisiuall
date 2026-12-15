package es.udc.fic.fictionary.catalog.dto;

import java.util.List;

/** Página de resultados del catálogo para el scroll infinito. */
public record SearchPageResponse(
        List<TitleResponse> results,
        int page,
        int totalPages,
        boolean hasMore
) {}
