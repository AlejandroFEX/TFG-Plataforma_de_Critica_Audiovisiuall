package es.udc.fic.fictionary.catalog;

import es.udc.fic.fictionary.catalog.dto.WatchProvidersResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WatchProvidersController {

    private final WatchProvidersService watchProvidersService;

    public WatchProvidersController(WatchProvidersService watchProvidersService) {
        this.watchProvidersService = watchProvidersService;
    }

    @GetMapping("/api/catalog/{tmdbId}/providers")
    public ResponseEntity<WatchProvidersResponse> providers(
            @PathVariable long tmdbId,
            @RequestParam MediaType type) {
        return ResponseEntity.ok(watchProvidersService.get(tmdbId, type));
    }
}
