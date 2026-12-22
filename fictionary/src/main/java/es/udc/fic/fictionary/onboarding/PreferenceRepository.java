package es.udc.fic.fictionary.onboarding;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Acceso a user_genre_preference y user_onboarding (SQL nativo, sin entidades). */
@Repository
public class PreferenceRepository {

    @PersistenceContext
    private EntityManager em;

    /** id de género de TMDB -> peso, ordenado de mayor a menor peso. */
    @SuppressWarnings("unchecked")
    public Map<Integer, Integer> weights(long userId) {
        List<Object[]> rows = em.createNativeQuery("""
                SELECT tmdb_genre_id, weight FROM user_genre_preference
                 WHERE user_id = :userId
                 ORDER BY weight DESC, tmdb_genre_id ASC
                """)
                .setParameter("userId", userId)
                .getResultList();
        Map<Integer, Integer> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            result.put(((Number) row[0]).intValue(), ((Number) row[1]).intValue());
        }
        return result;
    }

    public boolean isCompleted(long userId) {
        Number count = (Number) em.createNativeQuery(
                        "SELECT count(*) FROM user_onboarding WHERE user_id = :userId")
                .setParameter("userId", userId)
                .getSingleResult();
        return count.longValue() > 0;
    }

    /** Sustituye las preferencias del usuario y marca el onboarding como hecho. */
    public void replace(long userId, Map<Integer, Integer> weights) {
        em.createNativeQuery("DELETE FROM user_genre_preference WHERE user_id = :userId")
                .setParameter("userId", userId)
                .executeUpdate();
        for (Map.Entry<Integer, Integer> e : weights.entrySet()) {
            em.createNativeQuery("""
                    INSERT INTO user_genre_preference (user_id, tmdb_genre_id, weight)
                    VALUES (:userId, :genreId, :weight)
                    """)
                    .setParameter("userId", userId)
                    .setParameter("genreId", e.getKey())
                    .setParameter("weight", e.getValue())
                    .executeUpdate();
        }
        em.createNativeQuery("""
                INSERT INTO user_onboarding (user_id, completed_at) VALUES (:userId, now())
                ON CONFLICT (user_id) DO UPDATE SET completed_at = now()
                """)
                .setParameter("userId", userId)
                .executeUpdate();
    }
}
