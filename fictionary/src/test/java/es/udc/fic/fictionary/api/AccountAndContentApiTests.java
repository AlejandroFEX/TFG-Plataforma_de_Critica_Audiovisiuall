package es.udc.fic.fictionary.api;

import es.udc.fic.fictionary.TestcontainersConfiguration;
import es.udc.fic.fictionary.api.ApiTestSupport.Session;
import es.udc.fic.fictionary.catalog.TmdbClient;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
import es.udc.fic.fictionary.catalog.dto.TmdbSeasonDto;
import es.udc.fic.fictionary.catalog.dto.TmdbTvDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.List;

import static es.udc.fic.fictionary.api.TmdbFixtures.DRAMA;
import static es.udc.fic.fictionary.api.TmdbFixtures.movie;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Edición de recomendaciones, acceso con correo o usuario, contraseña, borrado de cuenta, temporadas y año. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AccountAndContentApiTests {

    private static final long MOVIE_ID = 301;
    private static final long SERIES_ID = 302;

    @Autowired WebApplicationContext context;
    @MockitoBean TmdbClient tmdbClient;

    private ApiTestSupport api;

    @BeforeEach
    void setUp() {
        api = ApiTestSupport.create(context);
        when(tmdbClient.getMovie(MOVIE_ID))
                .thenReturn(movie(MOVIE_ID, "Drama raro", 3.0, List.of(18), List.of(DRAMA)));
        when(tmdbClient.getTv(SERIES_ID)).thenReturn(new TmdbTvDto(
                SERIES_ID, "Serie rara", "Sinopsis", "/s.jpg", LocalDate.of(2015, 3, 1),
                3.0, 50, List.of(18), List.of(DRAMA),
                List.of(new TmdbSeasonDto(2, "Temporada 2", 8, LocalDate.of(2016, 3, 1)),
                        new TmdbSeasonDto(1, "Temporada 1", 10, LocalDate.of(2015, 3, 1)))));
    }

    // ------------------------------------------------------------------ editar recomendación

    @Test
    void authorCanEditTheTextAndTheContributionIsKept() throws Exception {
        Session ana = api.register("ana_e");
        Session lector = api.register("lector_e");
        long id = api.publish(ana, MOVIE_ID, "MOVIE");
        api.rate(lector, id, 10);
        double before = ApiTestSupport.number(api.get("/api/recommendations/" + id, null), "$.contribution");

        api.patch("/api/recommendations/" + id, ana, "{\"text\": \"Texto corregido por la autora.\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text", is("Texto corregido por la autora.")))
                .andExpect(jsonPath("$.ratingCount", is(1)));
        org.junit.jupiter.api.Assertions.assertEquals(before,
                ApiTestSupport.number(api.get("/api/recommendations/" + id, null), "$.contribution"), 1e-9);
        api.get("/api/recommendations/" + id, null)
                .andExpect(jsonPath("$.text", is("Texto corregido por la autora.")));
    }

    @Test
    void onlyTheAuthorCanEditAndTheTextIsValidated() throws Exception {
        Session ana = api.register("ana_e");
        Session otra = api.register("otra_e");
        long id = api.publish(ana, MOVIE_ID, "MOVIE");

        api.patch("/api/recommendations/" + id, otra, "{\"text\": \"Intento ajeno\"}")
                .andExpect(status().isForbidden());
        api.patch("/api/recommendations/" + id, null, "{\"text\": \"Sin sesion\"}")
                .andExpect(status().isUnauthorized());
        api.patch("/api/recommendations/" + id, ana, "{\"text\": \"   \"}")
                .andExpect(status().isBadRequest());
        api.patch("/api/recommendations/" + id, ana,
                        "{\"text\": \"" + "x".repeat(2001) + "\"}")
                .andExpect(status().isBadRequest());
        api.get("/api/recommendations/" + id, null)
                .andExpect(jsonPath("$.text", is(ApiTestSupport.TEXT)));
    }

    // ------------------------------------------------------------------ iniciar sesión

    @Test
    void loginAcceptsEmailOrUsernameCaseInsensitive() throws Exception {
        api.register("Marta_L");

        api.post("/api/auth/login", null,
                        "{\"email\": \"marta_l@example.com\", \"password\": \"Test1234\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("Marta_L")))
                .andExpect(jsonPath("$.token").isString());
        api.post("/api/auth/login", null,
                        "{\"identifier\": \"marta_l\", \"password\": \"Test1234\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is("Marta_L")));
        api.post("/api/auth/login", null,
                        "{\"username\": \"Marta_L\", \"password\": \"Test1234\"}")
                .andExpect(status().isOk());
        api.post("/api/auth/login", null,
                        "{\"identifier\": \"marta_l\", \"password\": \"Incorrecta1\"}")
                .andExpect(status().isUnauthorized());
        api.post("/api/auth/login", null,
                        "{\"identifier\": \"nadie\", \"password\": \"Test1234\"}")
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ contraseña

    @Test
    void changePasswordRequiresTheCurrentOneAndReplacesIt() throws Exception {
        Session luis = api.register("luis_p");

        api.put("/api/users/me/password", luis,
                        "{\"currentPassword\": \"Equivocada1\", \"newPassword\": \"Nueva12345\"}")
                .andExpect(status().isForbidden());
        api.put("/api/users/me/password", luis,
                        "{\"currentPassword\": \"Test1234\", \"newPassword\": \"corta\"}")
                .andExpect(status().isBadRequest());
        api.put("/api/users/me/password", luis,
                        "{\"currentPassword\": \"Test1234\", \"newPassword\": \"Test1234\"}")
                .andExpect(status().isConflict());
        api.put("/api/users/me/password", luis,
                        "{\"currentPassword\": \"Test1234\", \"newPassword\": \"Nueva12345\"}")
                .andExpect(status().isNoContent());

        api.post("/api/auth/login", null, "{\"identifier\": \"luis_p\", \"password\": \"Test1234\"}")
                .andExpect(status().isUnauthorized());
        api.post("/api/auth/login", null, "{\"identifier\": \"luis_p\", \"password\": \"Nueva12345\"}")
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ borrar cuenta

    @Test
    void deletingAnAccountRequiresThePasswordAndWithdrawsItsRatings() throws Exception {
        Session curadora = api.register("curadora_d");
        Session lector = api.register("lector_d");
        long id = api.publish(curadora, MOVIE_ID, "MOVIE");
        api.rate(lector, id, 10);
        org.junit.jupiter.api.Assertions.assertTrue(ApiTestSupport.number(api.get("/api/users/" + curadora.id() + "/profile", curadora), "$.criticPoints") > 0.0);

        api.delete("/api/users/me", lector) // sin cuerpo: contraseña obligatoria
                .andExpect(status().isBadRequest());
        api.mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/users/me")
                        .header("Authorization", "Bearer " + lector.token())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"password\": \"Equivocada1\"}"))
                .andExpect(status().isForbidden());

        api.mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/users/me")
                        .header("Authorization", "Bearer " + lector.token())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"password\": \"Test1234\"}"))
                .andExpect(status().isNoContent());

        // Sus valoraciones desaparecen y los CP de la curadora se recalculan
        api.get("/api/recommendations/" + id, null)
                .andExpect(jsonPath("$.ratingCount", is(0)));
        org.junit.jupiter.api.Assertions.assertEquals(0.0, ApiTestSupport.number(api.get("/api/users/" + curadora.id() + "/profile", curadora), "$.criticPoints"), 1e-9);
        api.post("/api/auth/login", null, "{\"identifier\": \"lector_d\", \"password\": \"Test1234\"}")
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ temporadas

    @Test
    void seriesTitleStoresAndShowsItsSeasonsInOrder() throws Exception {
        api.get("/api/catalog/" + SERIES_ID + "?type=TV", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seasons", hasSize(2)))
                .andExpect(jsonPath("$.seasons[0].number", is(1)))
                .andExpect(jsonPath("$.seasons[0].episodeCount", is(10)))
                .andExpect(jsonPath("$.seasons[1].name", is("Temporada 2")));
        // La segunda lectura sale de la copia local
        api.get("/api/catalog/" + SERIES_ID + "?type=TV", null)
                .andExpect(jsonPath("$.seasons", hasSize(2)));
        api.get("/api/catalog/" + MOVIE_ID + "?type=MOVIE", null)
                .andExpect(jsonPath("$.seasons", hasSize(0)));
    }

    // ------------------------------------------------------------------ filtro por año

    @Test
    void browseFiltersByExactDateAndByDateRange() throws Exception {
        TmdbMovieDto a = movie(1, "Alpha A", 4.0, List.of(18), List.of(DRAMA));
        TmdbMovieDto b = movie(2, "Alpha B", 4.0, List.of(18), List.of(DRAMA));
        TmdbMovieDto c = movie(3, "Alpha C", 4.0, List.of(18), List.of(DRAMA));
        when(tmdbClient.moviePage(eq("alpha"), any(), anyBoolean(), eq(1), any(), any()))
                .thenReturn(new TmdbPage<>(List.of(a, b, c), 1));
        String dates = "alpha";
        // Fecha de estreno de cada película de prueba
        java.time.LocalDate da = a.releaseDate(), db = b.releaseDate(), dc = c.releaseDate();

        // Fecha exacta: from = to = día de estreno de A
        api.get("/api/catalog/browse?query=alpha&type=MOVIE&from=" + da + "&to=" + da, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[*].tmdbId", org.hamcrest.Matchers.everyItem(
                        org.hamcrest.Matchers.is((int) a.id()))));

        // Intervalo que contiene a las tres (extremos incluidos)
        java.time.LocalDate min = java.util.Collections.min(List.of(da, db, dc));
        java.time.LocalDate max = java.util.Collections.max(List.of(da, db, dc));
        api.get("/api/catalog/browse?query=alpha&type=MOVIE&from=" + min + "&to=" + max, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(3)));

        // Intervalo vacío
        api.get("/api/catalog/browse?query=alpha&type=MOVIE&from=1950-01-01&to=1950-12-31", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results", hasSize(0)));

        // Inválidos: orden invertido y fuera de rango
        api.get("/api/catalog/browse?query=alpha&type=MOVIE&from=2020-02-01&to=2020-01-01", null)
                .andExpect(status().isBadRequest());
        api.get("/api/catalog/browse?query=alpha&type=MOVIE&from=1500-01-01", null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void yearAloneBrowsesTheCatalogInsteadOfTheDefaultList() throws Exception {
        when(tmdbClient.moviePage(any(), any(), anyBoolean(), eq(1), eq(2001)))
                .thenReturn(new TmdbPage<>(List.of(
                        movie(5, "De 2001", 4.0, List.of(18), List.of(DRAMA))), 1));

        api.get("/api/catalog/browse?type=MOVIE&year=2001", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].name", is("De 2001")));
    }
}
