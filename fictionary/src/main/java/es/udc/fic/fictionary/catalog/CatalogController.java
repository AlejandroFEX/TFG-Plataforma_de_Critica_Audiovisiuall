package es.udc.fic.fictionary.catalog;

import es.udc.fic.fictionary.catalog.dto.GenreResponse;
import es.udc.fic.fictionary.catalog.dto.SearchPageResponse;
import es.udc.fic.fictionary.catalog.dto.TitleResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/catalog")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    /** query vacío + genre = explorar por género. niche solo afecta a ese modo. */
    @GetMapping("/search")
    public ResponseEntity<List<TitleResponse>> search(
            @RequestParam(required = false, defaultValue = "") String query,
            @RequestParam(required = false) MediaType type,
            @RequestParam(required = false) Integer genre,
            @RequestParam(required = false, defaultValue = "false") boolean niche,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(catalogService.search(query, type, genre, niche, from, to));
    }

    /** Búsqueda paginada (20 resultados por página y tipo) para el scroll infinito. */
    @GetMapping("/browse")
    public ResponseEntity<SearchPageResponse> browse(
            @RequestParam(required = false, defaultValue = "") String query,
            @RequestParam(required = false) MediaType type,
            @RequestParam(required = false) Integer genre,
            @RequestParam(required = false, defaultValue = "false") boolean niche,
            @RequestParam(required = false, defaultValue = "1") int page,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(catalogService.browse(query, type, genre, niche, page, from, to));
    }

    @GetMapping("/genres")
    public ResponseEntity<List<GenreResponse>> genres(
            @RequestParam(required = false) MediaType type) {
        return ResponseEntity.ok(catalogService.getGenres(type));
    }

    @GetMapping("/{tmdbId}")
    public ResponseEntity<TitleResponse> getTitle(
            @PathVariable long tmdbId,
            @RequestParam MediaType type) {
        return ResponseEntity.ok(catalogService.getOrFetchTitle(tmdbId, type));
    }
}
