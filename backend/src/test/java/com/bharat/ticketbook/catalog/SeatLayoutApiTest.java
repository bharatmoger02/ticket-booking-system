package com.bharat.ticketbook.catalog;

import com.bharat.ticketbook.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class SeatLayoutApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired SeatRepository seatRepository;

    private Long screenId;

    @BeforeEach
    void createScreen() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        Venue venue = venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", city));
        screenId = screenRepository.save(new Screen("Audi 1", venue)).getId();
    }

    private ResultActions createLayout(Long screenId, String json) throws Exception {
        return mockMvc.perform(post("/api/admin/screens/" + screenId + "/seats")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private static final String SMALL_LAYOUT = """
            {"rows": [
                {"rowLabel": "A", "seatCount": 10, "seatType": "SILVER"},
                {"rowLabel": "B", "seatCount": 10, "seatType": "SILVER"},
                {"rowLabel": "c", "seatCount": 6,  "seatType": "RECLINER"}
            ]}
            """;

    @Test
    void createsEverySeatAndSummarisesByType() throws Exception {
        createLayout(screenId, SMALL_LAYOUT)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalSeats").value(26))
                .andExpect(jsonPath("$.seatsByType.SILVER").value(20))
                .andExpect(jsonPath("$.seatsByType.RECLINER").value(6))
                .andExpect(jsonPath("$.seatsByType.GOLD").doesNotExist());

        assertThat(seatRepository.findAll())
                .filteredOn(seat -> seat.getScreen().getId().equals(screenId))
                .hasSize(26)
                .anyMatch(seat -> seat.getRowLabel().equals("C") && seat.getSeatNumber() == 6)   // "c" upper-cased
                .noneMatch(seat -> seat.getSeatNumber() == 0 || seat.getSeatNumber() > 10);
    }

    @Test
    void secondLayoutForSameScreenIs409() throws Exception {
        createLayout(screenId, SMALL_LAYOUT).andExpect(status().isCreated());
        createLayout(screenId, """
                {"rows": [{"rowLabel": "Z", "seatCount": 5, "seatType": "GOLD"}]}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This screen already has a seat layout"));
    }

    @Test
    void duplicateRowInRequestIs400() throws Exception {
        createLayout(screenId, """
                {"rows": [
                    {"rowLabel": "A", "seatCount": 5, "seatType": "SILVER"},
                    {"rowLabel": "a", "seatCount": 5, "seatType": "GOLD"}
                ]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Row A appears more than once"));
    }

    @Test
    void invalidRowsAre400WithFieldPaths() throws Exception {
        createLayout(screenId, """
                {"rows": [
                    {"rowLabel": "A1", "seatCount": 0, "seatType": "SILVER"}
                ]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors['rows[0].rowLabel']").exists())
                .andExpect(jsonPath("$.errors['rows[0].seatCount']").exists());
    }

    @Test
    void emptyLayoutIs400() throws Exception {
        createLayout(screenId, """
                {"rows": []}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.rows").exists());
    }

    @Test
    void missingScreenIs404() throws Exception {
        createLayout(999999L, SMALL_LAYOUT)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Screen not found"));
    }
}