package es.udc.fic.fictionary.recommendation.dto;

import es.udc.fic.fictionary.recommendation.Recommendation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Nuevo texto de una recomendación propia. */
public record RecommendationTextRequest(
        @NotBlank @Size(max = Recommendation.MAX_TEXT_LENGTH) String text
) {}
