package es.udc.fic.fictionary.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * Catálogo por defecto: títulos recomendados por los críticos con más Critic Points
 * (solo usuarios reales), sin filtrar por género.
 */
public interface TopTitlesRepository extends Repository<Title, Long> {

    /** Ids de título ordenados por los CP del mejor crítico que los recomienda. */
    @Query(value = "select t.id from Recommendation r join r.title t join r.curator c "
            + "where c.simulated = false and (:type is null or t.mediaType = :type) "
            + "group by t.id order by max(c.criticPoints) desc, t.id asc",
            countQuery = "select count(distinct t.id) from Recommendation r join r.title t "
                    + "join r.curator c where c.simulated = false "
                    + "and (:type is null or t.mediaType = :type)")
    Page<Long> findTopTitleIds(@Param("type") MediaType type, Pageable pageable);

    @Query("select distinct t from Title t left join fetch t.genres where t.id in :ids")
    List<Title> findWithGenres(@Param("ids") Collection<Long> ids);
}
