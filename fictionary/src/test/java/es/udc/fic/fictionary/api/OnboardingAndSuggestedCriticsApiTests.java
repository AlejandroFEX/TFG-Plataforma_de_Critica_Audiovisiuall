package es.udc.fic.fictionary.api;

import es.udc.fic.fictionary.TestcontainersConfiguration;
import es.udc.fic.fictionary.api.ApiTestSupport.Session;
import es.udc.fic.fictionary.catalog.TmdbClient;
import es.udc.fic.fictionary.catalog.dto.TmdbMovieDto;
import es.udc.fic.fictionary.catalog.dto.TmdbPage;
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
import java.util.ArrayList;
import java.util.List;

import static es.udc.fic.fictionary.api.TmdbFixtures.DRAMA;
import static es.udc.fic.fictionary.api.TmdbFixtures.HORROR;
import static es.udc.fic.fictionary.api.TmdbFixtures.movie;
import static es.udc.fic.fictionary.api.TmdbFixtures.tv;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Onboarding de gustos al registrarse y críticos sugeridos según esos gustos. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class OnboardingAndSuggestedCriticsApiTests {

    private static final long TERROR_ID = 301;
    private static final long DRAMA_ID = 302;
    private static final long TERROR_2_ID = 303;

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
        when(tmdbClient.getMovie(TERROR_2_ID))
                .thenReturn(movie(TERROR_2_ID, "Otro terror", 3.0, List.of(27), List.of(HORROR)));
        when(tmdbClient.buildPosterUrl(any())).thenAnswer(inv ->
                inv.getArgument(0) == null ? null : "https://img.test" + inv.getArgument(0));
    }

    private static String selections(String... items) {
        return "{\"selections\": [" + String.join(",", items) + "]}";
    }

    private static String selection(long tmdbId, String type, int... genres) {
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < genres.length; i++) {
            ids.append(i == 0 ? "" : ",").append(genres[i]);
        }
        return "{\"tmdbId\": %d, \"mediaType\": \"%s\", \"genreIds\": [%s]}"
                .formatted(tmdbId, type, ids);
    }

    // ------------------------------------------------------------------ títulos al azar

    @Test
    void onboardingTitlesRequireLogin() throws Exception {
        api.get("/api/onboarding/titles", null).andExpect(status().isUnauthorized());
    }

    @Test
    void onboardingTitlesAreAUniqueMixOfMoviesAndSeriesWithPosterAndGenres() throws Exception {
        Session user = api.register("nuevo_ob");
        List<TmdbMovieDto> movies = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            movies.add(movie(500 + i, "Peli " + i, 40.0, List.of(27), List.of(HORROR)));
        }
        // Sin póster o sin géneros no sirven para elegir
        movies.add(new TmdbMovieDto(999, "Sin poster", "x", null, LocalDate.of(2000, 1, 1),
                40.0, 100, List.of(27), List.of(HORROR)));
        movies.add(new TmdbMovieDto(998, "Sin generos", "x", "/p998.jpg", LocalDate.of(2000, 1, 1),
                40.0, 100, List.of(), List.of()));
        List<TmdbTvDto> series = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            series.add(tv(600 + i, "Serie " + i, 40.0, List.of(18), List.of(DRAMA)));
        }
        when(tmdbClient.moviePage(any(), any(), anyBoolean(), anyInt(), any(), any()))
                .thenReturn(new TmdbPage<>(movies, 500));
        when(tmdbClient.tvPage(any(), any(), anyBoolean(), anyInt(), any(), any()))
                .thenReturn(new TmdbPage<>(series, 500));

        api.get("/api/onboarding/titles", user)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(26)))
                .andExpect(jsonPath("$[*].name", not(hasItem("Sin poster"))))
                .andExpect(jsonPath("$[*].name", not(hasItem("Sin generos"))))
                .andExpect(jsonPath("$[*].mediaType", hasItem("MOVIE")))
                .andExpect(jsonPath("$[*].mediaType", hasItem("TV")))
                .andExpect(jsonPath("$[0].posterUrl").isString())
                .andExpect(jsonPath("$[0].genreIds").isNotEmpty());
    }

    @Test
    void onboardingTitlesAreEmptyWhenTmdbFails() throws Exception {
        Session user = api.register("nuevo_ob2");
        when(tmdbClient.moviePage(any(), any(), anyBoolean(), anyInt(), any(), any())).thenReturn(TmdbPage.empty());
        when(tmdbClient.tvPage(any(), any(), anyBoolean(), anyInt(), any(), any())).thenReturn(TmdbPage.empty());

        api.get("/api/onboarding/titles", user)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    // ------------------------------------------------------------------ preferencias

    @Test
    void preferencesRequireLogin() throws Exception {
        api.get("/api/users/me/preferences", null).andExpect(status().isUnauthorized());
        api.put("/api/users/me/preferences", null, selections()).andExpect(status().isUnauthorized());
    }

    @Test
    void aNewUserHasNoPreferencesAndHasNotCompletedOnboarding() throws Exception {
        Session user = api.register("sin_prefs");
        api.get("/api/users/me/preferences", user)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed", is(false)))
                .andExpect(jsonPath("$.genres", hasSize(0)));
    }

    @Test
    void savingPreferencesWeighsEachGenreByTheNumberOfChosenTitles() throws Exception {
        Session user = api.register("eligiendo");
        api.put("/api/users/me/preferences", user, selections(
                        selection(1, "MOVIE", 27, 18),
                        selection(2, "MOVIE", 27),
                        selection(3, "TV", 878)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed", is(true)))
                .andExpect(jsonPath("$.genres", hasSize(3)))
                .andExpect(jsonPath("$.genres[0].genreId", is(27)))
                .andExpect(jsonPath("$.genres[0].weight", is(2)))
                .andExpect(jsonPath("$.genres[1].genreId", is(18)))
                .andExpect(jsonPath("$.genres[2].genreId", is(878)));

        api.get("/api/users/me/preferences", user)
                .andExpect(jsonPath("$.completed", is(true)))
                .andExpect(jsonPath("$.genres[0].genreId", is(27)))
                .andExpect(jsonPath("$.genres[0].weight", is(2)));
    }

    @Test
    void savingPreferencesAgainReplacesThePreviousOnes() throws Exception {
        Session user = api.register("cambia_gustos");
        api.put("/api/users/me/preferences", user, selections(selection(1, "MOVIE", 27)))
                .andExpect(status().isOk());
        api.put("/api/users/me/preferences", user, selections(selection(2, "MOVIE", 18)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genres", hasSize(1)))
                .andExpect(jsonPath("$.genres[0].genreId", is(18)));
    }

    @Test
    void theSameTitleSentTwiceCountsOnce() throws Exception {
        Session user = api.register("duplicador");
        api.put("/api/users/me/preferences", user, selections(
                        selection(1, "MOVIE", 27, 27),
                        selection(1, "MOVIE", 27)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genres[0].weight", is(1)));
    }

    @Test
    void skippingOnboardingMarksItCompletedWithoutGenres() throws Exception {
        Session user = api.register("omite");
        api.put("/api/users/me/preferences", user, selections())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed", is(true)))
                .andExpect(jsonPath("$.genres", hasSize(0)));
    }

    @Test
    void preferencesBelongToEachUser() throws Exception {
        Session ana = api.register("ana_pref");
        Session beto = api.register("beto_pref");
        api.put("/api/users/me/preferences", ana, selections(selection(1, "MOVIE", 27)))
                .andExpect(status().isOk());
        api.get("/api/users/me/preferences", beto)
                .andExpect(jsonPath("$.completed", is(false)))
                .andExpect(jsonPath("$.genres", hasSize(0)));
    }

    @Test
    void invalidPreferencesAreRejected() throws Exception {
        Session user = api.register("invalido");
        List<String> tooMany = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            tooMany.add(selection(i + 1, "MOVIE", 27));
        }
        api.put("/api/users/me/preferences", user, selections(tooMany.toArray(String[]::new)))
                .andExpect(status().isBadRequest());
        api.put("/api/users/me/preferences", user, selections(selection(1, "MOVIE", 0)))
                .andExpect(status().isBadRequest());
        api.put("/api/users/me/preferences", user, selections(selection(1, "BOOK", 27)))
                .andExpect(status().isBadRequest());
        api.put("/api/users/me/preferences", user, "{}").andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ críticos sugeridos

    @Test
    void suggestedCriticsRequireLogin() throws Exception {
        api.get("/api/users/me/suggested-critics", null).andExpect(status().isUnauthorized());
    }

    @Test
    void suggestedCriticsAreTheBestOnesInThePreferredGenres() throws Exception {
        Session ana = api.register("ana_terror");
        Session cris = api.register("cris_terror");
        Session beto = api.register("beto_drama");
        Session lector = api.register("lector_s");
        Session nuevo = api.register("nuevo_s");
        api.rate(lector, api.publish(ana, TERROR_ID, "MOVIE"), 10);
        api.rate(lector, api.publish(cris, TERROR_2_ID, "MOVIE"), 1);
        api.rate(lector, api.publish(beto, DRAMA_ID, "MOVIE"), 10);

        api.put("/api/users/me/preferences", nuevo, selections(selection(1, "MOVIE", 27)))
                .andExpect(status().isOk());

        // Solo terror, con el mejor primero; el crítico de drama no aparece
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].username", contains("ana_terror", "cris_terror")))
                .andExpect(jsonPath("$[0].criticPoints").isNumber());
    }

    @Test
    void suggestedCriticsFollowTheTopGenresOfTheUser() throws Exception {
        Session ana = api.register("ana_t2");
        Session beto = api.register("beto_d2");
        Session lector = api.register("lector_s2");
        Session nuevo = api.register("nuevo_s2");
        api.rate(lector, api.publish(ana, TERROR_ID, "MOVIE"), 10);
        api.rate(lector, api.publish(beto, DRAMA_ID, "MOVIE"), 10);

        api.put("/api/users/me/preferences", nuevo, selections(selection(1, "MOVIE", 18)))
                .andExpect(status().isOk());
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", contains("beto_d2")));

        api.put("/api/users/me/preferences", nuevo, selections(
                        selection(1, "MOVIE", 18), selection(2, "MOVIE", 27)))
                .andExpect(status().isOk());
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", hasItem("beto_d2")))
                .andExpect(jsonPath("$[*].username", hasItem("ana_t2")));
    }

    @Test
    void anyOfTheChosenGenresIsEnoughEvenWithMoreThanThree() throws Exception {
        Session ana = api.register("ana_solo_terror");
        Session lector = api.register("lector_s6");
        Session nuevo = api.register("nuevo_s6");
        api.rate(lector, api.publish(ana, TERROR_ID, "MOVIE"), 10);

        // 5 géneros elegidos; ana solo tiene uno de ellos (27) y aun así se sugiere
        api.put("/api/users/me/preferences", nuevo, selections(
                        selection(1, "MOVIE", 18, 878, 12, 35),
                        selection(2, "MOVIE", 27)))
                .andExpect(status().isOk());
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", hasItem("ana_solo_terror")));
    }

    @Test
    void suggestedCriticsExcludeTheUserAndThoseAlreadyFollowed() throws Exception {
        Session ana = api.register("ana_t3");
        Session cris = api.register("cris_t3");
        Session lector = api.register("lector_s3");
        api.rate(lector, api.publish(ana, TERROR_ID, "MOVIE"), 10);
        api.rate(lector, api.publish(cris, TERROR_2_ID, "MOVIE"), 9);

        api.put("/api/users/me/preferences", ana, selections(selection(1, "MOVIE", 27)))
                .andExpect(status().isOk());
        // ana no se sugiere a sí misma
        api.get("/api/users/me/suggested-critics", ana)
                .andExpect(jsonPath("$[*].username", not(hasItem("ana_t3"))))
                .andExpect(jsonPath("$[*].username", hasItem("cris_t3")));

        api.follow(ana, cris.id());
        api.get("/api/users/me/suggested-critics", ana)
                .andExpect(jsonPath("$[*].username", not(hasItem("cris_t3"))));
    }

    @Test
    void withoutPreferencesTheSuggestionsFallBackToTheGlobalRanking() throws Exception {
        Session ana = api.register("ana_g4");
        Session lector = api.register("lector_s4");
        Session nuevo = api.register("nuevo_s4");
        api.rate(lector, api.publish(ana, DRAMA_ID, "MOVIE"), 10);

        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username", is("ana_g4")))
                .andExpect(jsonPath("$[*].username", not(hasItem("nuevo_s4"))));
    }

    @Test
    void suggestedCriticsAreCappedAtFive() throws Exception {
        for (int i = 0; i < 12; i++) {
            Session critic = api.register("terror_fan_" + i);
            api.publish(critic, TERROR_ID, "MOVIE");
        }
        Session nuevo = api.register("nuevo_s5");
        api.put("/api/users/me/preferences", nuevo, selections(selection(1, "MOVIE", 27)))
                .andExpect(status().isOk());
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$", hasSize(5)));
    }

    // ------------------------------------------------------------------ gustos que se afinan al valorar

    @Test
    void suggestedCriticsAdaptWhenTheUserRatesRecommendationsPositively() throws Exception {
        Session ana = api.register("ana_t7");
        Session beto = api.register("beto_d7");
        Session lector = api.register("lector_s7");
        Session nuevo = api.register("nuevo_s7");
        long terror = api.publish(ana, TERROR_ID, "MOVIE");
        api.rate(lector, terror, 10);
        api.rate(lector, api.publish(beto, DRAMA_ID, "MOVIE"), 10);

        api.put("/api/users/me/preferences", nuevo, selections(selection(1, "MOVIE", 18)))
                .andExpect(status().isOk());
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", contains("beto_d7")));

        // Una nota baja no cambia los gustos
        api.rate(nuevo, terror, 3);
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", not(hasItem("ana_t7"))));

        // Al cambiarla a positiva aparece el crítico de terror
        api.rate(nuevo, terror, 9);
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", hasItem("ana_t7")))
                .andExpect(jsonPath("$[*].username", hasItem("beto_d7")));

        // Y al retirar la valoración vuelve a desaparecer
        api.delete("/api/recommendations/" + terror + "/ratings", nuevo);
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", not(hasItem("ana_t7"))));
    }

    @Test
    void withoutOnboardingPreferencesPositiveRatingsAlreadyPersonaliseTheSuggestions() throws Exception {
        Session ana = api.register("ana_t8");
        Session beto = api.register("beto_d8");
        Session lector = api.register("lector_s8");
        Session nuevo = api.register("nuevo_s8");
        long terror = api.publish(ana, TERROR_ID, "MOVIE");
        api.rate(lector, terror, 10);
        api.rate(lector, api.publish(beto, DRAMA_ID, "MOVIE"), 10);

        // Sin gustos ni valoraciones: ranking global, con los dos
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", hasItem("beto_d8")));

        // Tras valorar bien una de terror, solo los críticos de terror
        api.rate(nuevo, terror, 8);
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[*].username", contains("ana_t8")));
    }

    @Test
    void theOrderOfSuggestedCriticsFollowsHowMuchTheUserLikesEachGenre() throws Exception {
        Session drama = api.register("aaa_d9");
        Session terror = api.register("zzz_t9");
        Session lector = api.register("lector_s9");
        Session nuevo = api.register("nuevo_s9");
        long terrorRec = api.publish(terror, TERROR_ID, "MOVIE");
        api.rate(lector, terrorRec, 10);
        api.rate(lector, api.publish(drama, DRAMA_ID, "MOVIE"), 10);

        // Solo eligió drama: el crítico de drama va primero
        api.put("/api/users/me/preferences", nuevo, selections(selection(1, "MOVIE", 18)))
                .andExpect(status().isOk());
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[0].username", is("aaa_d9")));

        // Valora con un 10 una recomendación de terror: ese género pasa a pesar más y el
        // crítico de terror se coloca por delante, con las mismas contribuciones de partida
        api.rate(nuevo, terrorRec, 10);
        api.get("/api/users/me/suggested-critics", nuevo)
                .andExpect(jsonPath("$[0].username", is("zzz_t9")))
                .andExpect(jsonPath("$[1].username", is("aaa_d9")));

        // El gusto actual refleja los dos géneros, con más peso el de terror
        api.get("/api/users/me/taste", nuevo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genres[0].genreId", is(27)))
                .andExpect(jsonPath("$.genres[1].genreId", is(18)));
    }
}
