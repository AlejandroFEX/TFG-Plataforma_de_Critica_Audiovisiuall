package es.udc.fic.fictionary.recommendation;

import es.udc.fic.fictionary.catalog.MediaType;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    /** Carga la recomendación bloqueándola hasta el fin de la transacción (valorar/quitar valoración). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Recommendation r where r.id = :id")
    java.util.Optional<Recommendation> findByIdForUpdate(@Param("id") Long id);

    boolean existsByCuratorIdAndTitleId(Long curatorId, Long titleId);

    /** Ids de las recomendaciones que ha valorado un usuario, en orden ascendente (orden de bloqueo). */
    @Query("select r.id from Recommendation r where r.id in "
            + "(select rt.recommendation.id from Rating rt where rt.rater.id = :raterId) "
            + "order by r.id")
    List<Long> findIdsRatedBy(@Param("raterId") Long raterId);

    List<Recommendation> findByCuratorIdOrderByCreatedAtDesc(Long curatorId);

    /** Recomendaciones de un crítico cuyo título tiene alguno de los géneros indicados. */
    @Query("select r from Recommendation r where r.curator.id = :curatorId "
            + "and r.title.id in (select t.id from Title t join t.genres g "
            + "where g.tmdbGenreId in :genres) "
            + "order by r.createdAt desc")
    List<Recommendation> findByCuratorAndGenres(@Param("curatorId") Long curatorId,
                                                @Param("genres") List<Integer> genres);

    /** Suma de contribuciones de las recomendaciones de un crítico en los géneros indicados. */
    @Query("select coalesce(sum(r.contribution), 0.0) from Recommendation r "
            + "where r.curator.id = :curatorId "
            + "and r.title.id in (select t.id from Title t join t.genres g "
            + "where g.tmdbGenreId in :genres)")
    double sumContributionByCuratorAndGenres(@Param("curatorId") Long curatorId,
                                             @Param("genres") List<Integer> genres);

    /** Géneros en los que ha publicado un crítico: (id TMDB, nombre, nº de recomendaciones). */
    @Query("select g.tmdbGenreId, g.name, count(r) from Recommendation r "
            + "join r.title t join t.genres g where r.curator.id = :curatorId "
            + "group by g.tmdbGenreId, g.name order by count(r) desc, g.name asc")
    List<Object[]> genreCountsByCurator(@Param("curatorId") Long curatorId);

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
