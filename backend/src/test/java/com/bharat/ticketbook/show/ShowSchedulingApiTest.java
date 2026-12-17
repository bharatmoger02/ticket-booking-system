package com.bharat.ticketbook.show;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.catalog.*;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class ShowSchedulingApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired CityRepository cityRepository;
    @Autowired VenueRepository venueRepository;
    @Autowired ScreenRepository screenRepository;
    @Autowired SeatRepository seatRepository;
    @Autowired MovieRepository movieRepository;
    @Autowired ShowSeatRepository showSeatRepository;

    private Venue venue;
    private Long screenId;
    private Long movieId;

    @BeforeEach
    void setUp() {
        City city = cityRepository.save(new City("Pune", "Maharashtra"));
        venue = venueRepository.save(new Venue("PVR Phoenix", "Viman Nagar", city));
        Screen screen = screenRepository.save(new Screen("Audi 1", venue));   // buffer 15
        screenId = screen.getId();

        // 10 SILVER in row A, 5 RECLINER in row B
        List<Seat> seats = new ArrayList<>();
        for (int n = 1; n <= 10; n++) seats.add(new Seat(screen, "A", n, SeatType.SILVER));
        for (int n = 1; n <= 5; n++) seats.add(new Seat(screen, "B", n, SeatType.RECLINER));
        seatRepository.saveAll(seats);

        movieId = movieRepository.save(new Movie("Test Movie", 150, "Hindi", "Drama", "UA",
                null, LocalDate.of(2029, 1, 1))).getId();                       // 150 minutes
    }

    private ResultActions schedule(Long screenId, String startTime, String pricing) throws Exception {
        return mockMvc.perform(post("/api/admin/shows")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"movieId": %d, "screenId": %d, "startTime": "%s", "pricing": %s}
                        """.formatted(movieId, screenId, startTime, pricing)));
    }

    private static final String FULL_PRICING = """
            {"SILVER": 250, "RECLINER": 600}
            """;

    @Test
    void schedulesShowAndGeneratesEverySeat() throws Exception {
        String body = schedule(screenId, "2030-01-10T18:00:00+05:30", FULL_PRICING)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("2030-01-10T12:30:00Z"))   // 18:00 IST = 12:30 UTC
                .andExpect(jsonPath("$.endTime").value("2030-01-10T15:15:00Z"))     // + 150 movie + 15 buffer
                .andExpect(jsonPath("$.totalSeats").value(15))
                .andReturn().getResponse().getContentAsString();
        long showId = ((Number) JsonPath.read(body, "$.id")).longValue();

        List<ShowSeat> showSeats = showSeatRepository.findAll().stream()
                .filter(ss -> ss.getShow().getId() == showId)
                .toList();
        assertThat(showSeats).hasSize(15)
                .allMatch(ss -> ss.getStatus() == ShowSeatStatus.AVAILABLE);
        assertThat(showSeats)
                .filteredOn(ss -> ss.getSeat().getSeatType() == SeatType.RECLINER)
                .hasSize(5)
                .allSatisfy(ss -> assertThat(ss.getPrice()).isEqualByComparingTo("600"));
    }

    @Test
    void backToBackShowIsAllowed() throws Exception {
        schedule(screenId, "2030-01-10T18:00:00+05:30", FULL_PRICING).andExpect(status().isCreated());
        // First show ends 20:45 IST; '[)' means the next one may start exactly then
        schedule(screenId, "2030-01-10T20:45:00+05:30", FULL_PRICING).andExpect(status().isCreated());
    }

    @Test
    void overlappingShowIs409() throws Exception {
        schedule(screenId, "2030-01-10T18:00:00+05:30", FULL_PRICING).andExpect(status().isCreated());
        schedule(screenId, "2030-01-10T20:30:00+05:30", FULL_PRICING)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This show overlaps another show on the same screen"));
    }

    @Test
    void missingPriceForSeatTypeIs400() throws Exception {
        schedule(screenId, "2030-01-10T18:00:00+05:30", """
                {"SILVER": 250}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("RECLINER")));
    }

    @Test
    void priceForSeatTypeNotOnScreenIs400() throws Exception {
        schedule(screenId, "2030-01-10T18:00:00+05:30", """
                {"SILVER": 250, "RECLINER": 600, "GOLD": 400}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("GOLD")));
    }

    @Test
    void screenWithoutSeatsIs409() throws Exception {
        Long emptyScreenId = screenRepository.save(new Screen("Audi 2", venue)).getId();
        schedule(emptyScreenId, "2030-01-10T18:00:00+05:30", FULL_PRICING)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This screen has no seat layout yet"));
    }

    @Test
    void pastStartTimeIs400() throws Exception {
        schedule(screenId, "2020-01-10T18:00:00+05:30", FULL_PRICING)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.startTime").exists());
    }

    @Test
    void startTimeWithoutOffsetIs400() throws Exception {
        schedule(screenId, "2030-01-10T18:00:00", FULL_PRICING)
                .andExpect(status().isBadRequest());
    }

    @Test
    void negativePriceIs400() throws Exception {
        schedule(screenId, "2030-01-10T18:00:00+05:30", """
                {"SILVER": -1, "RECLINER": 600}
                """)
                .andExpect(status().isBadRequest());
    }
}