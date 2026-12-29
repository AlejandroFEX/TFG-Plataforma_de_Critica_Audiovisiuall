package es.udc.fic.fictionary.onboarding;

import java.util.List;

/** Gusto actual del usuario: peso de cada género (elegidos + valorados positivamente). */
public record TasteResponse(List<GenreWeight> genres) {

    public record GenreWeight(int genreId, double weight) {}
}
