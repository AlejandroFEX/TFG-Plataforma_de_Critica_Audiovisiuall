package es.udc.fic.fictionary.recommendation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {

    Optional<Rating> findByRaterIdAndRecommendationId(Long raterId, Long recommendationId);

    /** Notas de un usuario sobre un conjunto de recomendaciones: filas (recommendationId, score). */
    @Query("select r.recommendation.id, r.score from Rating r "
            + "where r.rater.id = :raterId and r.recommendation.id in :ids")
    List<Object[]> findScores(@Param("raterId") Long raterId, @Param("ids") Collection<Long> ids);
}
