package es.udc.fic.fictionary.recommendation;

import es.udc.fic.fictionary.recommendation.dto.RecommendationResponse;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Añade a las respuestas la nota del usuario que consulta (myScore), con una sola consulta. */
@Component
public class MyRatings {

    private final RatingRepository ratingRepository;

    public MyRatings(RatingRepository ratingRepository) {
        this.ratingRepository = ratingRepository;
    }

    @Transactional(readOnly = true)
    public List<RecommendationResponse> apply(Long viewerId, List<RecommendationResponse> items) {
        if (viewerId == null || items.isEmpty()) {
            return items;
        }
        List<Long> ids = items.stream().map(RecommendationResponse::id).toList();
        Map<Long, Integer> scores = new HashMap<>();
        for (Object[] row : ratingRepository.findScores(viewerId, ids)) {
            scores.put(((Number) row[0]).longValue(), ((Number) row[1]).intValue());
        }
        return items.stream().map(item -> item.withMyScore(scores.get(item.id()))).toList();
    }

    public RecommendationResponse apply(Long viewerId, RecommendationResponse item) {
        return apply(viewerId, List.of(item)).get(0);
    }
}
