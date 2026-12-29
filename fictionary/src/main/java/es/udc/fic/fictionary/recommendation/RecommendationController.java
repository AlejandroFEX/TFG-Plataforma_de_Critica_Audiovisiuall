package es.udc.fic.fictionary.recommendation;

import es.udc.fic.fictionary.catalog.MediaType;
import es.udc.fic.fictionary.recommendation.dto.CuratorGenreResponse;
import es.udc.fic.fictionary.recommendation.dto.GenrePointsResponse;
import es.udc.fic.fictionary.recommendation.dto.RatingRequest;
import es.udc.fic.fictionary.recommendation.dto.RecommendationRequest;
import es.udc.fic.fictionary.recommendation.dto.RecommendationResponse;
import es.udc.fic.fictionary.recommendation.dto.RecommendationTextRequest;
import es.udc.fic.fictionary.recommendation.dto.TitleRecommendationsResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final MyRatings myRatings;

    public RecommendationController(RecommendationService recommendationService,
                                    MyRatings myRatings) {
        this.recommendationService = recommendationService;
        this.myRatings = myRatings;
    }

    /** Id del usuario autenticado, o null en las lecturas públicas sin sesión. */
    private static Long viewerId(UserDetails userDetails) {
        return userDetails == null ? null : Long.parseLong(userDetails.getUsername());
    }

    @PostMapping
    public ResponseEntity<RecommendationResponse> publish(
            @Valid @RequestBody RecommendationRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long curatorId = Long.parseLong(userDetails.getUsername());
        RecommendationResponse response = recommendationService.publish(
                curatorId, request.tmdbId(), request.mediaType(), request.text());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /** El autor cambia el texto de su recomendación. */
    @PatchMapping("/{id}")
    public ResponseEntity<RecommendationResponse> editText(
            @PathVariable Long id,
            @Valid @RequestBody RecommendationTextRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long curatorId = Long.parseLong(userDetails.getUsername());
        return ResponseEntity.ok(myRatings.apply(
                curatorId, recommendationService.editText(curatorId, id, request.text())));
    }

    @PostMapping("/{id}/ratings")
    public ResponseEntity<RecommendationResponse> rate(
            @PathVariable Long id,
            @Valid @RequestBody RatingRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long raterId = Long.parseLong(userDetails.getUsername());
        RecommendationResponse response = recommendationService.rate(raterId, id, request.score());
        return ResponseEntity.ok(response.withMyScore(request.score()));
    }

    /** Deshace la valoración del usuario autenticado sobre esta recomendación. */
    @DeleteMapping("/{id}/ratings")
    public ResponseEntity<RecommendationResponse> unrate(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long raterId = Long.parseLong(userDetails.getUsername());
        return ResponseEntity.ok(recommendationService.unrate(raterId, id));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RecommendationResponse> getById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(
                myRatings.apply(viewerId(userDetails), recommendationService.getById(id)));
    }

    /** Recomendaciones de un crítico; ?genre=27,18 las limita a esos géneros (alguno de ellos). */
    @GetMapping("/users/{userId}")
    public ResponseEntity<List<RecommendationResponse>> getByUser(
            @PathVariable Long userId,
            @RequestParam(name = "genre", required = false) List<Integer> genres,
            @AuthenticationPrincipal UserDetails userDetails) {
        List<Integer> ids = genres == null ? List.of()
                : genres.stream().filter(java.util.Objects::nonNull).distinct().limit(10).toList();
        return ResponseEntity.ok(myRatings.apply(
                viewerId(userDetails), recommendationService.getByUser(userId, ids)));
    }

    /** CP de un crítico contando solo los géneros de ?genre=27,18 (sin género: sus CP totales). */
    @GetMapping("/users/{userId}/points")
    public ResponseEntity<GenrePointsResponse> getPointsOfUser(
            @PathVariable Long userId,
            @RequestParam(name = "genre", required = false) List<Integer> genres) {
        List<Integer> ids = genres == null ? List.of()
                : genres.stream().filter(java.util.Objects::nonNull).distinct().limit(10).toList();
        return ResponseEntity.ok(recommendationService.pointsByGenres(userId, ids));
    }

    /** Géneros en los que ha recomendado un crítico (para los filtros de su perfil). */
    @GetMapping("/users/{userId}/genres")
    public ResponseEntity<List<CuratorGenreResponse>> getGenresOfUser(@PathVariable Long userId) {
        return ResponseEntity.ok(recommendationService.genresOfCurator(userId));
    }

    /** Recomendaciones de un título y valoración media de todas ellas (pantalla de película). */
    @GetMapping("/title/{tmdbId}")
    public ResponseEntity<TitleRecommendationsResponse> getByTitle(
            @PathVariable long tmdbId,
            @RequestParam MediaType type,
            @RequestParam(defaultValue = "50") int limit,
            @AuthenticationPrincipal UserDetails userDetails) {
        TitleRecommendationsResponse overview = recommendationService.getByTitle(tmdbId, type, limit);
        return ResponseEntity.ok(overview.withRecommendations(
                myRatings.apply(viewerId(userDetails), overview.recommendations())));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long curatorId = Long.parseLong(userDetails.getUsername());
        recommendationService.delete(curatorId, id);
        return ResponseEntity.noContent().build();
    }
}
