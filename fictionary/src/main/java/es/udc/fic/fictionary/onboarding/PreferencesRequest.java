package es.udc.fic.fictionary.onboarding;

import es.udc.fic.fictionary.catalog.MediaType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Títulos que el usuario ha marcado en el onboarding. Lista vacía = «omitir»: el onboarding
 * queda hecho pero sin géneros. El peso de cada género es el número de títulos elegidos que lo tienen.
 */
public record PreferencesRequest(
        @NotNull @Size(max = PreferencesRequest.MAX_SELECTIONS) List<@Valid @NotNull Selection> selections
) {
    public static final int MAX_SELECTIONS = 30;

    public record Selection(
            @NotNull Long tmdbId,
            @NotNull MediaType mediaType,
            @NotNull @Size(max = 10) List<@NotNull @Min(1) Integer> genreIds
    ) {}
}
