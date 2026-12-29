package es.udc.fic.fictionary.api;

import es.udc.fic.fictionary.TestcontainersConfiguration;
import es.udc.fic.fictionary.api.ApiTestSupport.Session;
import es.udc.fic.fictionary.catalog.TmdbClient;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static es.udc.fic.fictionary.api.TmdbFixtures.DRAMA;
import static es.udc.fic.fictionary.api.TmdbFixtures.HORROR;
import static es.udc.fic.fictionary.api.TmdbFixtures.movie;
import static es.udc.fic.fictionary.api.TmdbFixtures.tv;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Buscador por defecto (títulos de los críticos con más CP) y filtro por género
 * en las recomendaciones de un crítico.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class DefaultCatalogAndCriticGenreApiTests {

    private static final long TERROR_ID = 401;
    private static final long DRAMA_ID = 402;
    private static final long MIXTO_ID = 403;
    private static final long SERIE_ID = 404;

    @Autowired WebApplicationContext context;
    @MockitoBean TmdbClient tmdbClient;

    private ApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = ApiTestSupport.create(context);
        when(tmdbClient.getMovie(TERROR_ID))
                .thenReturn(movie(TERROR_ID, "Terror raro", 3.0, List.of(27), List.of(HORROR)));
        when(tmdbClient.getMovie(DRAMA_ID))
                .thenReturn(movie(DRAMA_ID, "Drama raro", 3.0, List.of(18), List.of(DRAMA)));
        when(tmdbClient.getMovie(MIXTO_ID))
                .thenReturn(movie(MIXTO_ID, "Terror y drama", 3.0, List.of(27, 18),
                        List.of(HORROR, DRAMA)));
        when(tmdbClient.getTv(SERIE_ID))
                .thenReturn(tv(SERIE_ID, "Serie rara", 3.0, List.of(18), List.of(DRAMA)));
    }

    // ------------------------------------------------------------------ buscador por defecto

    @Test
    void defaultBrowseListsTitlesOfTheCriticsWithMostCriticPointsFirst() throws Exception {
        Session ana = api.register("ana_top");     // buena nota -> CP altos
        Session beto = api.register("beto_top");   // mala nota -> 0 CP
        Session lector = api.register("lector_top");
        api.rate(lector, api.publish(ana, DRAMA_ID, "MOVIE"), 10);
        api.rate(lector, api.publish(beto, TERROR_ID, "MOVIE"), 1);

        api.get("/api/catalog/browse?type=MOVIE", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(2)))
                .andExpect(jsonPath("$.results[0].name", is("Drama raro")))
                .andExpect(jsonPath("$.results[1].name", is("Terror raro")))
                .andExpect(jsonPath("$.results[0].genres", hasItem("Drama")))
                .andExpect(jsonPath("$.results[0].id").isNumber())
                .andExpect(jsonPath("$.page", is(1)))
                .andExpect(jsonPath("$.hasMore", is(false)));

        // El listado por defecto sale de la base de datos, no de TMDB
        verify(tmdbClient, never()).moviePage(any(), any(), anyBoolean(), anyInt(), any(), any());
        verify(tmdbClient, never()).tvPage(any(), any(), anyBoolean(), anyInt(), any(), any());
    }

    @Test
    void aTitleRecommendedByManyCriticsAppearsOnce() throws Exception {
        Session ana = api.register("ana_dup");
        Session beto = api.register("beto_dup");
        api.publish(ana, DRAMA_ID, "MOVIE");
        api.publish(beto, DRAMA_ID, "MOVIE");

        api.get("/api/catalog/browse?type=MOVIE", null)
                .andExpect(jsonPath("$.results", hasSize(1)));
    }

    @Test
    void defaultBrowseSeparatesMoviesFromSeries() throws Exception {
        Session ana = api.register("ana_tipo");
        api.publish(ana, DRAMA_ID, "MOVIE");
        api.publish(ana, SERIE_ID, "TV");

        api.get("/api/catalog/browse?type=TV", null)
                .andExpect(jsonPath("$.results", hasSize(1)))
                .andExpect(jsonPath("$.results[0].name", is("Serie rara")))
                .andExpect(jsonPath("$.results[0].mediaType", is("TV")));
        api.get("/api/catalog/browse?type=MOVIE", null)
                .andExpect(jsonPath("$.results", hasSize(1)))
                .andExpect(jsonPath("$.results[0].name", is("Drama raro")));
    }

    @Test
    void defaultBrowseIsPaginated() throws Exception {
        Session ana = api.register("ana_pag");
        for (int i = 0; i < 25; i++) {
            long id = 700 + i;
            when(tmdbClient.getMovie(id))
                    .thenReturn(movie(id, "Pelicula " + i, 3.0, List.of(27), List.of(HORROR)));
            api.publish(ana, id, "MOVIE");
        }

        api.get("/api/catalog/browse?type=MOVIE&page=1", null)
                .andExpect(jsonPath("$.results", hasSize(20)))
                .andExpect(jsonPath("$.page", is(1)))
                .andExpect(jsonPath("$.totalPages", is(2)))
                .andExpect(jsonPath("$.hasMore", is(true)));
        api.get("/api/catalog/browse?type=MOVIE&page=2", null)
                .andExpect(jsonPath("$.results", hasSize(5)))
                .andExpect(jsonPath("$.hasMore", is(false)));
        api.get("/api/catalog/browse?type=MOVIE&page=3", null)
                .andExpect(jsonPath("$.results", hasSize(0)))
                .andExpect(jsonPath("$.hasMore", is(false)));
    }

    @Test
    void browseWithAGenreStillUsesTmdb() throws Exception {
        Session ana = api.register("ana_gen");
        api.publish(ana, DRAMA_ID, "MOVIE");
        when(tmdbClient.moviePage(any(), eq(27), anyBoolean(), eq(1), any(), any()))
                .thenReturn(new TmdbPage<>(
                        List.of(movie(9, "De TMDB", 4.0, List.of(27), List.of(HORROR))), 1));

        api.get("/api/catalog/browse?type=MOVIE&genre=27", null)
                .andExpect(jsonPath("$.results", hasSize(1)))
                .andExpect(jsonPath("$.results[0].name", is("De TMDB")));
    }

    // ------------------------------------------------------------------ filtro por género de un crítico

    private Session criticWithThreeRecommendations() throws Exception {
        Session ana = api.register("ana_crit");
        api.publish(ana, TERROR_ID, "MOVIE");
        api.publish(ana, DRAMA_ID, "MOVIE");
        api.publish(ana, MIXTO_ID, "MOVIE");
        return ana;
    }

    @Test
    void aCriticsRecommendationsCanBeFilteredByGenre() throws Exception {
        Session ana = criticWithThreeRecommendations();
        String base = "/api/recommendations/users/" + ana.id();

        api.get(base, null).andExpect(jsonPath("$", hasSize(3)));
        api.get(base + "?genre=27", null)
                .andExpect(jsonPath("$[*].tmdbId", containsInAnyOrder(401, 403)));
        api.get(base + "?genre=18", null)
                .andExpect(jsonPath("$[*].tmdbId", containsInAnyOrder(402, 403)));
        api.get(base + "?genre=878", null).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void filteringByVariousGenresMatchesAnyOfThemWithoutDuplicates() throws Exception {
        Session ana = criticWithThreeRecommendations();
        api.get("/api/recommendations/users/" + ana.id() + "?genre=27,18", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void theGenreFilterOnlyReturnsThatCriticsRecommendations() throws Exception {
        Session ana = criticWithThreeRecommendations();
        Session beto = api.register("beto_crit");
        api.publish(beto, TERROR_ID, "MOVIE");

        api.get("/api/recommendations/users/" + beto.id() + "?genre=27", null)
                .andExpect(jsonPath("$", hasSize(1)));
        api.get("/api/recommendations/users/" + ana.id() + "?genre=27", null)
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void theGenreFilterWorksForALoggedInViewerToo() throws Exception {
        Session ana = api.register("ana_mine");
        Session lector = api.register("lector_mine");
        api.rate(lector, api.publish(ana, TERROR_ID, "MOVIE"), 8);

        api.get("/api/recommendations/users/" + ana.id() + "?genre=27", lector)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tmdbId", is(401)))
                .andExpect(jsonPath("$[0].myScore", is(8)));
    }

    @Test
    void aCriticsGenresAreListedWithTheirCounts() throws Exception {
        Session ana = criticWithThreeRecommendations();
        api.get("/api/recommendations/users/" + ana.id() + "/genres", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name", is("Drama")))
                .andExpect(jsonPath("$[0].genreId", is(18)))
                .andExpect(jsonPath("$[0].count", is(2)))
                .andExpect(jsonPath("$[1].name", is("Terror")))
                .andExpect(jsonPath("$[1].count", is(2)));

        Session nadie = api.register("sin_recs");
        api.get("/api/recommendations/users/" + nadie.id() + "/genres", null)
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void criticPointsCanBeRestrictedToAGenre() throws Exception {
        Session ana = api.register("ana_pts");
        Session lector = api.register("lector_pts");
        Session lector2 = api.register("lector_pts2");
        long terror = api.publish(ana, TERROR_ID, "MOVIE");
        long drama = api.publish(ana, DRAMA_ID, "MOVIE");
        api.rate(lector, terror, 10);
        api.rate(lector2, terror, 9);
        api.rate(lector, drama, 7);

        String base = "/api/recommendations/users/" + ana.id() + "/points";
        double total = ApiTestSupport.number(
                api.get("/api/users/" + ana.id() + "/profile", null).andExpect(status().isOk()),
                "$.criticPoints");
        double terrorPts = ApiTestSupport.number(
                api.get(base + "?genre=27", null).andExpect(status().isOk()), "$.criticPoints");
        double dramaPts = ApiTestSupport.number(
                api.get(base + "?genre=18", null).andExpect(status().isOk()), "$.criticPoints");
        double both = ApiTestSupport.number(api.get(base + "?genre=27,18", null), "$.criticPoints");
        double none = ApiTestSupport.number(api.get(base + "?genre=878", null), "$.criticPoints");
        double unfiltered = ApiTestSupport.number(api.get(base, null), "$.criticPoints");

        org.junit.jupiter.api.Assertions.assertTrue(terrorPts > 0 && dramaPts > 0);
        org.junit.jupiter.api.Assertions.assertTrue(terrorPts < total && dramaPts < total);
        org.junit.jupiter.api.Assertions.assertEquals(total, terrorPts + dramaPts, 1e-6);
        org.junit.jupiter.api.Assertions.assertEquals(total, both, 1e-6);
        org.junit.jupiter.api.Assertions.assertEquals(0.0, none, 1e-9);
        org.junit.jupiter.api.Assertions.assertEquals(total, unfiltered, 1e-6);
    }
}
