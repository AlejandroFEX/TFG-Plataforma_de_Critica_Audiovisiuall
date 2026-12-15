package es.udc.fic.fictionary.recommendation.dto;

import es.udc.fic.fictionary.catalog.MediaType;

import java.util.List;

/**
 * Recomendaciones de un título y su valoración agregada. averageRating es la media ponderada de
 * TODAS las notas recibidas por todas las recomendaciones del título (suma de notas / número de
 * notas); null si aún no hay ninguna. Mide la utilidad de las recomendaciones, no la película.
 */
public record TitleRecommendationsResponse(
        long tmdbId,
        MediaType mediaType,
        long recommendationCount,
        long ratingCount,
        Double averageRating,
        List<RecommendationResponse> recommendations
) {
    public TitleRecommendationsResponse withRecommendations(List<RecommendationResponse> items) {
        return new TitleRecommendationsResponse(
                tmdbId, mediaType, recommendationCount, ratingCount, averageRating, items);
    }
}
