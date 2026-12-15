package es.udc.fic.fictionary.ranking;

import es.udc.fic.fictionary.common.BadRequestException;
import es.udc.fic.fictionary.user.UserRepository;
import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/** Ranking público de críticos, global o filtrado por género. */
@Service
@Transactional(readOnly = true)
public class CriticRankingService {

    /** El ranking nunca devuelve más de 100 críticos. */
    public static final int MAX_CRITICS = 100;

    /** Máximo de géneros que se pueden combinar en un filtro. */
    public static final int MAX_GENRES = 3;

    private final UserRepository userRepository;
    private final CriticRankingRepository rankingRepository;

    public CriticRankingService(UserRepository userRepository,
                                CriticRankingRepository rankingRepository) {
        this.userRepository = userRepository;
        this.rankingRepository = rankingRepository;
    }

    /**
     * @param genres ids de género de TMDB (vacío = ranking global)
     * @param match  "any" (alguno de los géneros) o "all" (todos a la vez)
     */
    public List<RankingEntryResponse> rank(List<Integer> genres, String match) {
        List<Integer> ids = genres == null ? List.of()
                : genres.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.size() > MAX_GENRES) {
            throw new BadRequestException(
                    "Solo se pueden elegir hasta " + MAX_GENRES + " géneros");
        }
        boolean all = "all".equalsIgnoreCase(match);
        if (!all && !"any".equalsIgnoreCase(match)) {
            throw new BadRequestException("El parámetro match debe ser 'any' o 'all'");
        }

        if (ids.isEmpty()) {
            return userRepository
                    .findBySimulatedFalseOrderByCriticPointsDesc(PageRequest.of(0, MAX_CRITICS))
                    .stream()
                    .map(u -> new RankingEntryResponse(u.getId(), u.getUsername(), u.getBio(),
                            u.getAvatarUrl(), u.getCriticPoints()))
                    .toList();
        }
        return rankingRepository.rankByGenres(ids, all ? ids.size() : 1, MAX_CRITICS);
    }
}
