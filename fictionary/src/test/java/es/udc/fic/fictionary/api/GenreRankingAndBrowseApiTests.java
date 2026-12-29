package es.udc.fic.fictionary.api;

import es.udc.fic.fictionary.TestcontainersConfiguration;
import es.udc.fic.fictionary.api.ApiTestSupport.Session;
import es.udc.fic.fictionary.catalog.TmdbClient;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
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
import static es.udc.fic.fictionary.api.TmdbFixtures.SCI_FI;
import static es.udc.fic.fictionary.api.TmdbFixtures.movie;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ranking filtrado por género (máx. 3 géneros, 100 críticos) y búsqueda paginada. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class GenreRankingAndBrowseApiTests {

    private static final long TERROR_ID = 201;
    private static final long DRAMA_ID = 202;
    private static final long MIXTO_ID = 203;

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
    }

    /** ana publica terror y drama; beto solo drama. Cada recomendación la valora un tercero. */
    private void scenario() throws Exception {
        Session ana = api.register("ana_g");
        Session beto = api.register("beto_g");
        Session lector = api.register("lector_g");
        api.rate(lector, api.publish(ana, TERROR_ID, "MOVIE"), 10);
        api.rate(lector, api.publish(ana, DRAMA_ID, "MOVIE"), 10);
        api.rate(lector, api.publish(beto, DRAMA_ID, "MOVIE"), 10);
    }

    // ------------------------------------------------------------------ ranking por género

    @Test
    void rankingByGenreOnlyCountsRecommendationsOfThatGenre() throws Exception {
        scenario();

        api.get("/api/ranking?genre=27", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", contains("ana_g")))
                .andExpect(jsonPath("$[0].criticPoints").isNumber());
        api.get("/api/ranking?genre=18", null)
                .andExpect(jsonPath("$[*].username", hasItem("ana_g")))
                .andExpect(jsonPath("$[*].username", hasItem("beto_g")))
                .andExpect(jsonPath("$[*].username", not(hasItem("lector_g"))));
    }

    @Test
    void matchAllRequiresEveryGenreInTheSameTitle() throws Exception {
        Session ana = api.register("ana_g");
        Session beto = api.register("beto_g");
        Session lector = api.register("lector_g");
        api.rate(lector, api.publish(ana, MIXTO_ID, "MOVIE"), 10);   // terror Y drama
        api.rate(lector, api.publish(beto, TERROR_ID, "MOVIE"), 10); // solo terror

        api.get("/api/ranking?genre=27,18&match=all", null)
                .andExpect(jsonPath("$[*].username", contains("ana_g")));
        api.get("/api/ranking?genre=27,18&match=any", null)
                .andExpect(jsonPath("$[*].username", hasItem("ana_g")))
                .andExpect(jsonPath("$[*].username", hasItem("beto_g")));
    }

    @Test
    void rankingAcceptsAtMostThreeGenres() throws Exception {
        api.get("/api/ranking?genre=27,18,878", null).andExpect(status().isOk());
        api.get("/api/ranking?genre=27,18,878,12", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void rankingRejectsAnUnknownMatchMode() throws Exception {
        api.get("/api/ranking?genre=27&match=xor", null).andExpect(status().isBadRequest());
    }

    @Test
    void rankingIsCappedAtOneHundredCritics() throws Exception {
        for (int i = 0; i < 105; i++) {
            api.register("critico_" + i);
        }
        api.get("/api/ranking", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(100)));
    }

    // ------------------------------------------------------------------ búsqueda paginada

    @Test
    void browseReturnsAPageWithPaginationInfo() throws Exception {
        TmdbMovieDto a = movie(1, "Alpha", 4.0, List.of(878), List.of(SCI_FI));
        when(tmdbClient.moviePage(eq("alpha"), any(), anyBoolean(), eq(1), any(), any()))
                .thenReturn(new TmdbPage<>(List.of(a), 3));

        api.get("/api/catalog/browse?query=alpha&type=MOVIE&page=1", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(1)))
                .andExpect(jsonPath("$.results[0].name", is("Alpha")))
                .andExpect(jsonPath("$.page", is(1)))
                .andExpect(jsonPath("$.totalPages", is(3)))
                .andExpect(jsonPath("$.hasMore", is(true)));
    }

    @Test
    void browseLastPageHasNoMoreAndPageIsClampedToTmdbLimit() throws Exception {
        when(tmdbClient.moviePage(eq("alpha"), any(), anyBoolean(), anyInt(), any(), any()))
                .thenReturn(new TmdbPage<>(List.of(), 700));

        api.get("/api/catalog/browse?query=alpha&type=MOVIE&page=999", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page", is(500)))
                .andExpect(jsonPath("$.totalPages", is(500)))
                .andExpect(jsonPath("$.hasMore", is(false)));
    }

    @Test
    void browseFiltersTextSearchByGenre() throws Exception {
        TmdbMovieDto scifi = movie(1, "Alpha SF", 4.0, List.of(878), List.of(SCI_FI));
        TmdbMovieDto drama = movie(2, "Alpha Drama", 4.0, List.of(18), List.of(DRAMA));
        when(tmdbClient.moviePage(eq("alpha"), eq(878), anyBoolean(), eq(1), any(), any()))
                .thenReturn(new TmdbPage<>(List.of(scifi, drama), 1));

        api.get("/api/catalog/browse?query=alpha&type=MOVIE&genre=878", null)
                .andExpect(jsonPath("$.results[*].name", contains("Alpha SF")));
    }

    @Test
    void browseWithoutCriteriaReturnsAnEmptyPage() throws Exception {
        api.get("/api/catalog/browse?type=MOVIE", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(0)))
                .andExpect(jsonPath("$.hasMore", is(false)));
    }
}
