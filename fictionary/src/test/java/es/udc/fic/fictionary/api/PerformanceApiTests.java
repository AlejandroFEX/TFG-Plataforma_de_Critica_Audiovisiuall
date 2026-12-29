package es.udc.fic.fictionary.api;

import es.udc.fic.fictionary.TestcontainersConfiguration;
import es.udc.fic.fictionary.api.ApiTestSupport.Session;
import es.udc.fic.fictionary.catalog.TmdbClient;
import es.udc.fic.fictionary.catalog.dto.TmdbGenreDto;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
import es.udc.fic.fictionary.catalog.dto.TmdbTvDto;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockReset;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static es.udc.fic.fictionary.api.TmdbFixtures.DRAMA;
import static es.udc.fic.fictionary.api.TmdbFixtures.HORROR;
import static es.udc.fic.fictionary.api.TmdbFixtures.SCI_FI;
import static es.udc.fic.fictionary.api.TmdbFixtures.movie;
import static es.udc.fic.fictionary.api.TmdbFixtures.tv;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de rendimiento y carga (RNF de rendimiento). NO se ejecutan con {@code ./mvnw test}:
 *
 * <pre>./mvnw test -Pperformance</pre>
 *
 * Usan un PostgreSQL real (Testcontainers) con datos sembrados y TMDB simulado, de modo que miden
 * la aplicación (controladores, servicios, consultas SQL e índices) y no la red.
 * Umbrales y volumen se pueden ajustar: -Dperf.critics=200 -Dperf.p95.ms=300 -Dperf.threads=32.
 * El informe se escribe en target/performance-report.txt.
 */
@Tag("performance")
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PerformanceApiTests {

    private static final int CRITICS = Integer.getInteger("perf.critics", 60);
    private static final int TITLES = 40;
    private static final int RECS_PER_CRITIC = 8;
    private static final int THREADS = Integer.getInteger("perf.threads", 16);
    private static final int REQUESTS_PER_THREAD = Integer.getInteger("perf.requests", 40);
    private static final double P95_MS = Double.parseDouble(System.getProperty("perf.p95.ms", "500"));
    private static final long BASE_TMDB_ID = 10_000;
    private static final long FIRST_SERIES_ID = 20_000;
    private static final int SERIES = 10;
    private static final int WARMUP = 10;
    private static final int ITERATIONS = 100;

    private static final List<TmdbGenreDto> GENRES = List.of(HORROR, DRAMA, SCI_FI);
    private static final List<Integer> GENRE_IDS = List.of(27, 18, 878);

    @Autowired WebApplicationContext context;
    // Sin reset: los datos simulados se preparan una vez en @BeforeAll y valen para todos los tests
    @MockitoBean(reset = MockReset.NONE) TmdbClient tmdbClient;

    private ApiTestSupport api;
    private final List<Session> critics = new ArrayList<>();
    private final List<String> report = new ArrayList<>();

    @BeforeAll
    void seed() throws Exception {
        api = ApiTestSupport.create(context);
        when(tmdbClient.buildPosterUrl(any())).thenAnswer(inv ->
                inv.getArgument(0) == null ? null : "https://img.test" + inv.getArgument(0));

        for (int i = 0; i < TITLES; i++) {
            int g = i % GENRES.size();
            long id = BASE_TMDB_ID + i;
            when(tmdbClient.getMovie(id)).thenReturn(movie(id, "Peli " + i, 5.0 + i,
                    List.of(GENRE_IDS.get(g)), List.of(GENRES.get(g))));
        }
        for (int i = 0; i < SERIES; i++) {
            long id = FIRST_SERIES_ID + i;
            when(tmdbClient.getTv(id)).thenReturn(tv(id, "Serie " + i, 8.0 + i,
                    List.of(18), List.of(DRAMA)));
        }
        List<TmdbMovieDto> page = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            page.add(movie(30_000 + i, "Popular " + i, 80.0, List.of(27, 18), List.of(HORROR, DRAMA)));
        }
        List<TmdbTvDto> tvPage = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tvPage.add(tv(40_000 + i, "Serie popular " + i, 80.0, List.of(18), List.of(DRAMA)));
        }
        when(tmdbClient.moviePage(any(), any(), anyBoolean(), anyInt(), any(), any()))
                .thenReturn(new TmdbPage<>(page, 500));
        when(tmdbClient.tvPage(any(), any(), anyBoolean(), anyInt(), any(), any()))
                .thenReturn(new TmdbPage<>(tvPage, 500));

        long start = System.nanoTime();
        for (int i = 0; i < CRITICS; i++) {
            critics.add(api.register("perf_critico_" + i));
        }
        List<Long> recIds = new ArrayList<>();
        for (int c = 0; c < CRITICS; c++) {
            for (int r = 0; r < RECS_PER_CRITIC; r++) {
                long tmdb = BASE_TMDB_ID + (c * 3 + r * 7) % TITLES;
                try {
                    recIds.add(api.publish(critics.get(c), tmdb, "MOVIE"));
                } catch (AssertionError duplicated) {
                    // el mismo crítico no puede recomendar dos veces el mismo título
                }
            }
            api.publish(critics.get(c), FIRST_SERIES_ID + c % SERIES, "TV");
        }
        // Cada crítico valora varias recomendaciones de otros
        for (int c = 0; c < CRITICS; c++) {
            for (int k = 0; k < 10; k++) {
                long recId = recIds.get((c * 13 + k * 17) % recIds.size());
                try {
                    api.rateRaw(critics.get(c), recId, 1 + (c + k) % 10);
                } catch (Exception ignored) {
                    // valorar la propia recomendación se rechaza: no importa en la siembra
                }
            }
        }
        for (int c = 1; c < Math.min(CRITICS, 15); c++) {
            api.follow(critics.get(0), critics.get(c).id());
        }
        log("Siembra: %d críticos, %d recomendaciones en %d ms".formatted(
                CRITICS, recIds.size() + CRITICS, (System.nanoTime() - start) / 1_000_000));
    }

    // ------------------------------------------------------------------ latencia por endpoint

    @Test
    void endpointLatencyStaysUnderTheThreshold() throws Exception {
        Session viewer = critics.get(0);
        long someCritic = critics.get(CRITICS / 2).id();

        List<Measurement> all = new ArrayList<>();
        all.add(measure("GET /api/ranking (global)", () ->
                api.get("/api/ranking", null).andExpect(status().isOk())));
        all.add(measure("GET /api/ranking?genre=27,18", () ->
                api.get("/api/ranking?genre=27,18&match=any", null).andExpect(status().isOk())));
        all.add(measure("GET /api/ranking?genre=27,18&match=all", () ->
                api.get("/api/ranking?genre=27,18&match=all", null).andExpect(status().isOk())));
        all.add(measure("GET /api/catalog/browse (por defecto, top CP)", () ->
                api.get("/api/catalog/browse?type=MOVIE", null).andExpect(status().isOk())));
        all.add(measure("GET /api/catalog/browse?page=2 (por defecto)", () ->
                api.get("/api/catalog/browse?type=MOVIE&page=2", null).andExpect(status().isOk())));
        all.add(measure("GET /api/catalog/browse?genre=27 (TMDB simulado)", () ->
                api.get("/api/catalog/browse?type=MOVIE&genre=27", null).andExpect(status().isOk())));
        all.add(measure("GET /api/recommendations/users/{id}", () ->
                api.get("/api/recommendations/users/" + someCritic, viewer).andExpect(status().isOk())));
        all.add(measure("GET /api/recommendations/users/{id}?genre=27", () ->
                api.get("/api/recommendations/users/" + someCritic + "?genre=27", viewer)
                        .andExpect(status().isOk())));
        all.add(measure("GET /api/recommendations/users/{id}/genres", () ->
                api.get("/api/recommendations/users/" + someCritic + "/genres", null)
                        .andExpect(status().isOk())));
        all.add(measure("GET /api/onboarding/titles", () ->
                api.get("/api/onboarding/titles", viewer).andExpect(status().isOk())));
        all.add(measure("PUT /api/users/me/preferences", () ->
                api.put("/api/users/me/preferences", viewer, """
                        {"selections": [
                          {"tmdbId": 1, "mediaType": "MOVIE", "genreIds": [27, 18]},
                          {"tmdbId": 2, "mediaType": "MOVIE", "genreIds": [27]},
                          {"tmdbId": 3, "mediaType": "TV", "genreIds": [878]}]}
                        """).andExpect(status().isOk())));
        all.add(measure("GET /api/users/me/suggested-critics", () ->
                api.get("/api/users/me/suggested-critics", viewer).andExpect(status().isOk())));
        all.add(measure("GET /api/feed (siguiendo a 14 críticos)", () ->
                api.get("/api/feed", viewer).andExpect(status().isOk())));

        writeReport();
        for (Measurement m : all) {
            assertTrue(m.p95Ms() < P95_MS, "%s: p95 = %.1f ms (umbral %.0f ms)"
                    .formatted(m.name(), m.p95Ms(), P95_MS));
        }
    }

    // ------------------------------------------------------------------ carga concurrente

    @Test
    void concurrentReadersGetCorrectAnswersWithoutErrors() throws Exception {
        List<Callable<Integer>> requests = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            final Session viewer = critics.get(t % CRITICS);
            requests.add(() -> {
                int errors = 0;
                for (int i = 0; i < REQUESTS_PER_THREAD; i++) {
                    String url = switch (i % 6) {
                        case 0 -> "/api/ranking?genre=27,18";
                        case 1 -> "/api/catalog/browse?type=MOVIE";
                        case 2 -> "/api/recommendations/users/" + critics.get(i % CRITICS).id() + "?genre=18";
                        case 3 -> "/api/users/me/suggested-critics";
                        case 4 -> "/api/feed";
                        default -> "/api/ranking";
                    };
                    int code = api.get(url, viewer).andReturn().getResponse().getStatus();
                    if (code != 200) errors++;
                }
                return errors;
            });
        }
        long start = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        int errors = 0;
        try {
            for (Future<Integer> f : pool.invokeAll(requests, 5, TimeUnit.MINUTES)) {
                errors += f.get();
            }
        } finally {
            pool.shutdownNow();
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        int total = THREADS * REQUESTS_PER_THREAD;
        log("Carga concurrente: %d hilos x %d peticiones = %d en %.1f s (%.0f peticiones/s), %d errores"
                .formatted(THREADS, REQUESTS_PER_THREAD, total, seconds, total / seconds, errors));
        writeReport();
        assertEquals(0, errors, "Ninguna petición concurrente de lectura debería fallar");
        assertTrue(seconds < 120, "La carga concurrente tardó demasiado: " + seconds + " s");
    }

    @Test
    void concurrentRatingsOnTheSameRecommendationKeepCountersConsistent() throws Exception {
        Session author = api.register("perf_autor_conc");
        long recId = api.publish(author, BASE_TMDB_ID + 1, "MOVIE");
        int raters = 20;
        List<Session> sessions = new ArrayList<>();
        for (int i = 0; i < raters; i++) {
            sessions.add(api.register("perf_votante_" + i));
        }

        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger serverErrors = new AtomicInteger();
        List<Callable<Void>> jobs = new ArrayList<>();
        for (Session s : sessions) {
            jobs.add(() -> {
                int code = api.rateRaw(s, recId, 8).andReturn().getResponse().getStatus();
                if (code == 200) accepted.incrementAndGet();
                if (code >= 500) serverErrors.incrementAndGet();
                return null;
            });
        }
        ExecutorService pool = Executors.newFixedThreadPool(raters);
        try {
            pool.invokeAll(jobs, 2, TimeUnit.MINUTES);
        } finally {
            pool.shutdownNow();
        }

        double count = ApiTestSupport.number(
                api.get("/api/recommendations/" + recId, null).andExpect(status().isOk()), "$.ratingCount");
        log("Valoraciones concurrentes: %d aceptadas, %d errores 5xx, contador final %.0f"
                .formatted(accepted.get(), serverErrors.get(), count));
        writeReport();
        assertEquals(0, serverErrors.get(), "Las valoraciones concurrentes no deben dar 5xx");
        assertEquals(accepted.get(), (int) count,
                "El contador de valoraciones debe coincidir con las valoraciones aceptadas");
    }

    /**
     * Valoraciones simultáneas a recomendaciones DISTINTAS del mismo curador: cada una bloquea
     * solo su recomendación, así que sin bloquear también al curador el recálculo de su total
     * podía pisarse y quedar sin incluir alguna contribución. Al final, los Critic Points del
     * curador deben ser exactamente la suma de las contribuciones de sus recomendaciones.
     */
    @Test
    void concurrentRatingsOnDifferentRecommendationsOfTheSameCuratorKeepCriticPointsConsistent()
            throws Exception {
        int recs = 12;
        int[] roundScores = {9, 7, 10, 8, 9};
        Session curator = api.register("perf_curador_multi");
        List<Long> recIds = new ArrayList<>();
        List<Session> raters = new ArrayList<>();
        for (int i = 0; i < recs; i++) {
            recIds.add(api.publish(curator, BASE_TMDB_ID + i, "MOVIE"));
            raters.add(api.register("perf_votante_multi_" + i));
        }

        AtomicInteger serverErrors = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(recs);
        try {
            for (int score : roundScores) {
                // La barrera hace que los 12 votantes lancen su valoración a la vez en cada ronda
                CyclicBarrier barrier = new CyclicBarrier(recs);
                List<Callable<Void>> jobs = new ArrayList<>();
                for (int i = 0; i < recs; i++) {
                    final int idx = i;
                    jobs.add(() -> {
                        barrier.await(30, TimeUnit.SECONDS);
                        int code = api.rateRaw(raters.get(idx), recIds.get(idx), score)
                                .andReturn().getResponse().getStatus();
                        if (code >= 500) serverErrors.incrementAndGet();
                        return null;
                    });
                }
                for (Future<Void> f : pool.invokeAll(jobs, 2, TimeUnit.MINUTES)) {
                    f.get();
                }
            }
        } finally {
            pool.shutdownNow();
        }

        double sumOfContributions = 0;
        for (long id : recIds) {
            sumOfContributions += ApiTestSupport.number(
                    api.get("/api/recommendations/" + id, null).andExpect(status().isOk()),
                    "$.contribution");
        }
        double criticPoints = ApiTestSupport.number(
                api.get("/api/users/" + curator.id() + "/profile", null).andExpect(status().isOk()),
                "$.criticPoints");
        log("Curador con %d recomendaciones valoradas a la vez: CP %.6f, suma de contribuciones %.6f"
                .formatted(recs, criticPoints, sumOfContributions));
        writeReport();
        assertEquals(0, serverErrors.get(), "Las valoraciones concurrentes no deben dar 5xx");
        assertTrue(sumOfContributions > 0, "La prueba necesita contribuciones positivas");
        assertEquals(sumOfContributions, criticPoints, 1e-9,
                "Los Critic Points del curador deben ser la suma de las contribuciones de todas "
                        + "sus recomendaciones");
    }

    // ------------------------------------------------------------------ utilidades

    @FunctionalInterface
    private interface Request {
        void run() throws Exception;
    }

    record Measurement(String name, double p50Ms, double p95Ms, double maxMs) {}

    private Measurement measure(String name, Request request) throws Exception {
        for (int i = 0; i < WARMUP; i++) request.run();
        List<Double> times = new ArrayList<>();
        for (int i = 0; i < ITERATIONS; i++) {
            long start = System.nanoTime();
            request.run();
            times.add((System.nanoTime() - start) / 1e6);
        }
        Collections.sort(times);
        Measurement m = new Measurement(name, times.get(ITERATIONS / 2),
                times.get((int) Math.ceil(ITERATIONS * 0.95) - 1), times.get(ITERATIONS - 1));
        log("%-52s p50 %7.1f ms   p95 %7.1f ms   max %7.1f ms".formatted(
                name, m.p50Ms(), m.p95Ms(), m.maxMs()));
        return m;
    }

    private void log(String line) {
        report.add(line);
        System.out.println("[rendimiento] " + line);
    }

    private void writeReport() throws IOException {
        Path target = Path.of("target");
        Files.createDirectories(target);
        Files.write(target.resolve("performance-report.txt"), report);
    }
}
