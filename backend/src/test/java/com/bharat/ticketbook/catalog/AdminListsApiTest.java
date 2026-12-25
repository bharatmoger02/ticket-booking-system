package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class AdminListsApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired TestData testData;

    @BeforeEach
    void setUp() {
        testData.showWithSeats(2, "250.00");   // one movie, venue and screen with SILVER seats
    }

    private ResultActions getAsAdmin(String url) throws Exception {
        return mockMvc.perform(get(url).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void listsMovies() throws Exception {
        getAsAdmin("/api/admin/movies").andExpect(jsonPath("$[0].durationMinutes").value(150));
    }

    @Test
    void listsVenues() throws Exception {
        getAsAdmin("/api/admin/venues").andExpect(jsonPath("$[0].address").value("Address"));
    }

    @Test
    void listsScreensWithTheirSeatTypes() throws Exception {
        getAsAdmin("/api/admin/screens")
                .andExpect(jsonPath("$[0].name").value("Screen 1"))
                .andExpect(jsonPath("$[0].venueName").isNotEmpty())
                .andExpect(jsonPath("$[0].seatTypes.length()").value(1))
                .andExpect(jsonPath("$[0].seatTypes[0]").value("SILVER"));
    }
}