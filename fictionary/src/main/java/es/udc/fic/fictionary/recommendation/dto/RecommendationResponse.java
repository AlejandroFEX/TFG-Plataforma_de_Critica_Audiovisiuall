package es.udc.fic.fictionary.recommendation.dto;

import es.udc.fic.fictionary.catalog.MediaType;

import java.time.Instant;

/**
 * Recomendación tal como la ve el cliente. myScore es la nota que el usuario autenticado le ha
 * puesto (null si no ha valorado o no hay sesión): nunca se expone la nota de otro usuario.
 */
public record RecommendationResponse(
        Long id,
        Long curatorId,
        String curatorUsername,
        String curatorAvatarUrl,
        double curatorCriticPoints,
        Long titleId,
        long tmdbId,
        MediaType mediaType,
        String titleName,
        String posterUrl,
        double popularitySnapshot,
        boolean hiddenGem,
        String text,
        int ratingCount,
        double averageRating,
        double contribution,
        Instant createdAt,
        Integer myScore
) {

    /** Sin la nota del usuario (myScore = null): es el que usan los servicios. */
    public RecommendationResponse(
            Long id, Long curatorId, String curatorUsername, String curatorAvatarUrl,
            double curatorCriticPoints, Long titleId, long tmdbId, MediaType mediaType,
            String titleName, String posterUrl, double popularitySnapshot, boolean hiddenGem,
            String text, int ratingCount, double averageRating, double contribution,
            Instant createdAt) {
        this(id, curatorId, curatorUsername, curatorAvatarUrl, curatorCriticPoints, titleId,
                tmdbId, mediaType, titleName, posterUrl, popularitySnapshot, hiddenGem, text,
                ratingCount, averageRating, contribution, createdAt, null);
    }

    public RecommendationResponse withMyScore(Integer score) {
        return new RecommendationResponse(id, curatorId, curatorUsername, curatorAvatarUrl,
                curatorCriticPoints, titleId, tmdbId, mediaType, titleName, posterUrl,
                popularitySnapshot, hiddenGem, text, ratingCount, averageRating, contribution,
                createdAt, score);
    }
}
