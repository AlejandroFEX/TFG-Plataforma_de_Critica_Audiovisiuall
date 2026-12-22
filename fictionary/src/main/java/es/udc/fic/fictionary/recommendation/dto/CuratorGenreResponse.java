package es.udc.fic.fictionary.recommendation.dto;

/** Género en el que un crítico ha publicado recomendaciones y cuántas. */
public record CuratorGenreResponse(int genreId, String name, long count) {}
