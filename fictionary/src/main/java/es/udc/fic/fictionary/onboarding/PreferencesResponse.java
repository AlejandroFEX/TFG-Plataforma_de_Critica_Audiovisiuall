package es.udc.fic.fictionary.onboarding;

import java.util.List;

/** Géneros preferidos del usuario (de más a menos peso) y si ya pasó por el onboarding. */
public record PreferencesResponse(boolean completed, List<GenreWeight> genres) {

    public record GenreWeight(int genreId, int weight) {}
}
