package es.udc.fic.fictionary.onboarding;

import es.udc.fic.fictionary.catalog.MediaType;

import java.time.LocalDate;
import java.util.List;

/** Título que se enseña en la pantalla de bienvenida para que el usuario marque sus gustos. */
public record OnboardingTitleResponse(
        long tmdbId,
        MediaType mediaType,
        String name,
        String posterUrl,
        LocalDate releaseDate,
        List<Integer> genreIds
) {}
