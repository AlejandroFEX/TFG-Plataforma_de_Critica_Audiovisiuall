package es.udc.fic.fictionary.ranking;

import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ranking")
public class RankingController {

    private final CriticRankingService rankingService;

    public RankingController(CriticRankingService rankingService) {
        this.rankingService = rankingService;
    }

    /** GET /api/ranking?genre=27,18&match=any|all (como mucho 3 géneros, 100 críticos). */
    @GetMapping
    public ResponseEntity<List<RankingEntryResponse>> ranking(
            @RequestParam(name = "genre", required = false) List<Integer> genres,
            @RequestParam(defaultValue = "any") String match) {
        return ResponseEntity.ok(rankingService.rank(genres, match));
    }
}
