package es.udc.fic.fictionary.onboarding;

import es.udc.fic.fictionary.user.dto.RankingEntryResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Endpoints autenticados del onboarding de gustos y de los críticos sugeridos. */
@RestController
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    private static long userId(UserDetails userDetails) {
        return Long.parseLong(userDetails.getUsername());
    }

    /** Títulos al azar, medianamente populares, para que el usuario marque los que le gustan. */
    @GetMapping("/api/onboarding/titles")
    public ResponseEntity<List<OnboardingTitleResponse>> titles() {
        return ResponseEntity.ok(onboardingService.randomTitles());
    }

    @GetMapping("/api/users/me/preferences")
    public ResponseEntity<PreferencesResponse> preferences(
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(onboardingService.getPreferences(userId(userDetails)));
    }

    @PutMapping("/api/users/me/preferences")
    public ResponseEntity<PreferencesResponse> savePreferences(
            @Valid @RequestBody PreferencesRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(
                onboardingService.savePreferences(userId(userDetails), request));
    }

    /** Géneros que le gustan al usuario ahora mismo (elegidos + valorados bien), con su peso. */
    @GetMapping("/api/users/me/taste")
    public ResponseEntity<TasteResponse> taste(
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(onboardingService.taste(userId(userDetails)));
    }

    /** Críticos para la columna derecha del feed, según los géneros elegidos. */
    @GetMapping("/api/users/me/suggested-critics")
    public ResponseEntity<List<RankingEntryResponse>> suggestedCritics(
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(onboardingService.suggestedCritics(userId(userDetails)));
    }
}
