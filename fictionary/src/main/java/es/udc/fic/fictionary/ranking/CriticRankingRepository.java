package es.udc.fic.fictionary.ranking;

import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Consultas de ranking que no encajan en un repositorio derivado de Spring Data. */
@Repository
public class CriticRankingRepository {

    @PersistenceContext
    private EntityManager em;

    /**
     * Ranking de críticos usando solo las recomendaciones de títulos que tengan alguno
     * (needed = 1) o todos (needed = nº de géneros) los géneros indicados.
     * Los puntos del género son la suma de contribuciones (mínimo 0, como los CP totales).
     */
    @SuppressWarnings("unchecked")
    public List<RankingEntryResponse> rankByGenres(List<Integer> genreIds, int needed, int limit) {
        List<Object[]> rows = em.createNativeQuery("""
                SELECT u.id, u.username, u.bio, u.avatar_url, SUM(r.contribution) AS pts
                  FROM recommendation r
                  JOIN app_user u ON u.id = r.curator_id
                 WHERE NOT u.simulated
                   AND r.title_id IN (
                         SELECT tg.title_id
                           FROM title_genre tg
                           JOIN genre g ON g.id = tg.genre_id
                          WHERE g.tmdb_genre_id IN (:genreIds)
                          GROUP BY tg.title_id
                         HAVING COUNT(DISTINCT g.tmdb_genre_id) >= :needed)
                 GROUP BY u.id, u.username, u.bio, u.avatar_url
                 ORDER BY GREATEST(SUM(r.contribution), 0) DESC, u.username ASC
                 LIMIT :limit
                """)
                .setParameter("genreIds", genreIds)
                .setParameter("needed", needed)
                .setParameter("limit", limit)
                .getResultList();

        return rows.stream()
                .map(row -> new RankingEntryResponse(
                        ((Number) row[0]).longValue(),
                        (String) row[1],
                        (String) row[2],
                        (String) row[3],
                        Math.max(0.0, ((Number) row[4]).doubleValue())))
                .toList();
    }
}
