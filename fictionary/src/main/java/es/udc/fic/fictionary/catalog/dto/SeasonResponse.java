package es.udc.fic.fictionary.catalog.dto;

import java.time.LocalDate;

public record SeasonResponse(int number, String name, int episodeCount, LocalDate airDate) {}
