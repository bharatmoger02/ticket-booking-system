package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class VenueScreenApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired CityRepository cityRepository;

    private Long cityId;

    @BeforeEach
    void createCity() {
        // Cities are already tested via HTTP in CityApiTest; here they're just setup
        cityId = cityRepository.save(new City("Pune", "Maharashtra")).getId();
    }

    private static RequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private ResultActions send(String method, String url, String json) throws Exception {
        var request = method.equals("PUT") ? put(url) : post(url);
        return mockMvc.perform(request.with(admin())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private Long idOf(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private Long createVenue(String name) throws Exception {
        return idOf(send("POST", "/api/admin/venues", """
                {"cityId": %d, "name": "%s", "address": "FC Road"}
                """.formatted(cityId, name)).andExpect(status().isCreated()));
    }

    // ---------- venues ----------

    @Test
    void adminCreatesVenueInCity() throws Exception {
        send("POST", "/api/admin/venues", """
                {"cityId": %d, "name": " PVR Phoenix ", "address": "Viman Nagar"}
                """.formatted(cityId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("PVR Phoenix"))
                .andExpect(jsonPath("$.cityId").value(cityId));
    }

    @Test
    void venueInMissingCityIs404() throws Exception {
        send("POST", "/api/admin/venues", """
                {"cityId": 999999, "name": "PVR", "address": "Nowhere"}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("City not found"));
    }

    @Test
    void duplicateVenueNameIgnoringCaseIs409() throws Exception {
        createVenue("PVR Phoenix");
        send("POST", "/api/admin/venues", """
                {"cityId": %d, "name": "pvr phoenix", "address": "Elsewhere"}
                """.formatted(cityId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A venue with this name already exists in this city"));
    }

    @Test
    void venueCannotMoveToAnotherCity() throws Exception {
        Long venueId = createVenue("PVR Phoenix");
        Long otherCityId = cityRepository.save(new City("Nagpur", "Maharashtra")).getId();

        send("PUT", "/api/admin/venues/" + venueId, """
                {"cityId": %d, "name": "PVR Phoenix", "address": "FC Road"}
                """.formatted(otherCityId))
                .andExpect(status().isConflict());
    }

    // ---------- screens ----------

    @Test
    void screenBufferDefaultsTo15() throws Exception {
        Long venueId = createVenue("PVR Phoenix");
        send("POST", "/api/admin/screens", """
                {"venueId": %d, "name": "Audi 1"}
                """.formatted(venueId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cleaningBufferMinutes").value(15))
                .andExpect(jsonPath("$.venueId").value(venueId));
    }

    @Test
    void negativeBufferIs400() throws Exception {
        Long venueId = createVenue("PVR Phoenix");
        send("POST", "/api/admin/screens", """
                {"venueId": %d, "name": "Audi 1", "cleaningBufferMinutes": -5}
                """.formatted(venueId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.cleaningBufferMinutes").exists());
    }

    @Test
    void duplicateScreenNameIgnoringCaseIs409() throws Exception {
        Long venueId = createVenue("PVR Phoenix");
        String audi = """
                {"venueId": %d, "name": "%s"}
                """;
        send("POST", "/api/admin/screens", audi.formatted(venueId, "Audi 1")).andExpect(status().isCreated());
        send("POST", "/api/admin/screens", audi.formatted(venueId, "AUDI 1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A screen with this name already exists in this venue"));
    }

    @Test
    void sameScreenNameInAnotherVenueIsAllowed() throws Exception {
        Long first = createVenue("PVR Phoenix");
        Long second = createVenue("INOX Amanora");
        String audi = """
                {"venueId": %d, "name": "Audi 1"}
                """;
        send("POST", "/api/admin/screens", audi.formatted(first)).andExpect(status().isCreated());
        send("POST", "/api/admin/screens", audi.formatted(second)).andExpect(status().isCreated());
    }

    @Test
    void adminUpdatesScreenBuffer() throws Exception {
        Long venueId = createVenue("PVR Phoenix");
        Long screenId = idOf(send("POST", "/api/admin/screens", """
                {"venueId": %d, "name": "IMAX"}
                """.formatted(venueId)));

        send("PUT", "/api/admin/screens/" + screenId, """
                {"venueId": %d, "name": "IMAX", "cleaningBufferMinutes": 30}
                """.formatted(venueId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cleaningBufferMinutes").value(30));
    }
}