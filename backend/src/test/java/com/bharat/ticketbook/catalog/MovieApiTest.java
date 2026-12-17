package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class MovieApiTest {

    @Autowired MockMvc mockMvc;

    private ResultActions createMovie(String json) throws Exception {
        return mockMvc.perform(post("/api/admin/movies")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static String movie(String title, String language, String releaseDate) {
        return """
                {"title": "%s", "durationMinutes": 163, "language": "%s", "genre": "Thriller",
                 "certificate": "UA 13+", "posterUrl": "https://example.com/poster.jpg",
                 "releaseDate": "%s"}
                """.formatted(title, language, releaseDate);
    }

    @Test
    void adminCreatesMovieAndAnyoneCanReadIt() throws Exception {
        String body = createMovie(movie(" Drishyam ", "Malayalam", "2013-12-19"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Drishyam"))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.id");

        mockMvc.perform(get("/api/movies/" + id))                    // no token
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificate").value("UA 13+"))
                .andExpect(jsonPath("$.releaseDate").value("2013-12-19"));
    }

    @Test
    void remakeAndDubbedVersionAreSeparateMovies() throws Exception {
        createMovie(movie("Drishyam", "Malayalam", "2013-12-19")).andExpect(status().isCreated());
        createMovie(movie("Drishyam", "Hindi", "2015-07-31")).andExpect(status().isCreated());   // remake
        createMovie(movie("Drishyam", "Tamil", "2013-12-19")).andExpect(status().isCreated());   // same day, other language
    }

    @Test
    void duplicateMovieIgnoringCaseIs409() throws Exception {
        createMovie(movie("RRR", "Hindi", "2022-03-25")).andExpect(status().isCreated());
        createMovie(movie("rrr", "HINDI", "2022-03-25"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This movie already exists for that language and release date"));
    }

    @Test
    void invalidFieldsAre400() throws Exception {
        createMovie("""
                {"title": "  ", "durationMinutes": 0, "language": "Hindi", "genre": "Drama",
                 "certificate": "PG-13", "posterUrl": "not-a-url", "releaseDate": "2024-01-01"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.durationMinutes").exists())
                .andExpect(jsonPath("$.errors.certificate").exists())
                .andExpect(jsonPath("$.errors.posterUrl").exists());
    }

    @Test
    void blankPosterUrlIsStoredAsNull() throws Exception {
        createMovie("""
                {"title": "Jawan", "durationMinutes": 169, "language": "Hindi", "genre": "Action",
                 "certificate": "UA", "posterUrl": "   ", "releaseDate": "2023-09-07"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.posterUrl").value(nullValue()));
    }

    @Test
    void adminUpdatesDuration() throws Exception {
        String body = createMovie(movie("Pathaan", "Hindi", "2023-01-25"))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.id");

        mockMvc.perform(put("/api/admin/movies/" + id)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(movie("Pathaan", "Hindi", "2023-01-25").replace("163", "146")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationMinutes").value(146));
    }

    @Test
    void missingMovieIs404() throws Exception {
        mockMvc.perform(get("/api/movies/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Movie not found"));
    }
}