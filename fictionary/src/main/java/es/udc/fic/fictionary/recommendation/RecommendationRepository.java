package es.udc.fic.fictionary.recommendation;

import es.udc.fic.fictionary.catalog.MediaType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {

    /** Totales de valoraciones de todas las recomendaciones de un título. */
    interface TitleRatingTotals {
        long getRecommendations();
        long getRatings();
        long getScoreSum();
    }

    boolean existsByCuratorIdAndTitleId(Long curatorId, Long titleId);

    List<Recommendation> findByCuratorIdOrderByCreatedAtDesc(Long curatorId);

    @Query("select r from Recommendation r where r.curator.id in :curatorIds order by r.createdAt desc")
    List<Recommendation> findFeedByCuratorIds(@Param("curatorIds") List<Long> curatorIds);

    @Query("select r from Recommendation r where r.curator.id in :curatorIds "
            + "and (:mediaType is null or r.title.mediaType = :mediaType) "
            + "and (:maxPopularity is null or r.popularitySnapshot <= :maxPopularity) "
            + "order by r.curator.criticPoints desc")
    List<Recommendation> findFeedFiltered(
            @Param("curatorIds") List<Long> curatorIds,
            @Param("mediaType") MediaType mediaType,
            @Param("maxPopularity") Double maxPopularity);

    /** Recomendaciones de un título: primero las de los curadores con más reputación. */
    @Query("select r from Recommendation r join fetch r.curator c join fetch r.title t "
            + "where t.tmdbId = :tmdbId and t.mediaType = :mediaType "
            + "order by c.criticPoints desc, r.createdAt desc")
    List<Recommendation> findByTitle(@Param("tmdbId") long tmdbId,
                                     @Param("mediaType") MediaType mediaType,
                                     Pageable pageable);

    @Query("select count(r) as recommendations, "
            + "coalesce(sum(r.ratingCount), 0L) as ratings, "
            + "coalesce(sum(r.ratingSum), 0L) as scoreSum "
            + "from Recommendation r "
            + "where r.title.tmdbId = :tmdbId and r.title.mediaType = :mediaType")
    TitleRatingTotals totalsForTitle(@Param("tmdbId") long tmdbId,
                                     @Param("mediaType") MediaType mediaType);
}
