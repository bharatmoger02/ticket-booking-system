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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class CityApiTest {

    @Autowired MockMvc mockMvc;

    private static RequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private ResultActions createCity(String json) throws Exception {
        return mockMvc.perform(post("/api/admin/cities").with(as("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void adminCreatesCityAndAnyoneCanListIt() throws Exception {
        createCity("""
                {"name": "  Pune ", "state": "Maharashtra"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Pune"));            // trimmed

        mockMvc.perform(get("/api/cities"))                               // no token
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Pune")));
    }

    @Test
    void customerCannotCreateCity() throws Exception {
        mockMvc.perform(post("/api/admin/cities").with(as("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Pune", "state": "Maharashtra"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateCityIs409() throws Exception {
        String pune = """
                {"name": "Pune", "state": "Maharashtra"}
                """;
        createCity(pune).andExpect(status().isCreated());
        createCity(pune)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This city already exists in that state"));
    }

    @Test
    void sameNameInDifferentStatesIsAllowed() throws Exception {
        createCity("""
                {"name": "Aurangabad", "state": "Maharashtra"}
                """).andExpect(status().isCreated());
        createCity("""
                {"name": "Aurangabad", "state": "Bihar"}
                """).andExpect(status().isCreated());
    }

    @Test
    void blankFieldsAre400() throws Exception {
        createCity("""
                {"name": "   ", "state": ""}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.state").exists());
    }

    @Test
    void adminUpdatesCity() throws Exception {
        String body = createCity("""
                {"name": "Bombay", "state": "Maharashtra"}
                """).andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");

        mockMvc.perform(put("/api/admin/cities/" + id).with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Mumbai", "state": "Maharashtra"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Mumbai"));
    }

    @Test
    void updatingMissingCityIs404() throws Exception {
        mockMvc.perform(put("/api/admin/cities/999999").with(as("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Nowhere", "state": "Nowhere"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateCityIgnoringCaseIs409() throws Exception {
        createCity("""
            {"name": "Karwar", "state": "Karnataka"}
            """).andExpect(status().isCreated());
        createCity("""
            {"name": "KARWAR", "state": "karnataka"}
            """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This city already exists in that state"));
    }
}