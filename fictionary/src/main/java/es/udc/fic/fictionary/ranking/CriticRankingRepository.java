package es.udc.fic.fictionary.ranking;

import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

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

    /**
     * Críticos ordenados por lo que suman para un gusto concreto. Cada género tiene un peso
     * (lo que el usuario ha elegido y valorado bien). La afinidad de un título con el usuario
     * es la suma de los pesos de sus géneros entre el peso total, y cada crítico puntúa
     * {@code Σ contribución · afinidad} sobre sus recomendaciones: la contribución es la de la
     * fórmula de Critic Points, de modo que pesan más las recomendaciones que más suman y las
     * de los géneros que más gustan. El resultado no baja de 0.
     */
    @SuppressWarnings("unchecked")
    public List<RankingEntryResponse> rankByTaste(Map<Integer, Double> genreWeights, int limit) {
        if (genreWeights.isEmpty()) {
            return List.of();
        }
        double total = genreWeights.values().stream().mapToDouble(Double::doubleValue).sum();
        // Solo enteros y decimales ya formateados: no hay texto del usuario en el SQL
        String taste = genreWeights.entrySet().stream()
                .map(e -> String.format(Locale.ROOT, "(%d, %.6f)", e.getKey(), e.getValue()))
                .collect(Collectors.joining(", "));
        List<Object[]> rows = em.createNativeQuery("""
                WITH taste(gid, w) AS (VALUES %s),
                     affinity AS (
                         SELECT tg.title_id, SUM(taste.w) AS aff
                           FROM title_genre tg
                           JOIN genre g ON g.id = tg.genre_id
                           JOIN taste ON taste.gid = g.tmdb_genre_id
                          GROUP BY tg.title_id)
                SELECT u.id, u.username, u.bio, u.avatar_url,
                       SUM(r.contribution * CAST(a.aff AS double precision)) / :total AS pts
                  FROM recommendation r
                  JOIN app_user u ON u.id = r.curator_id
                  JOIN affinity a ON a.title_id = r.title_id
                 WHERE NOT u.simulated
                 GROUP BY u.id, u.username, u.bio, u.avatar_url
                 ORDER BY GREATEST(SUM(r.contribution * CAST(a.aff AS double precision)) / :total, 0) DESC,
                          u.username ASC
                 LIMIT :limit
                """.formatted(taste))
                .setParameter("total", total)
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
