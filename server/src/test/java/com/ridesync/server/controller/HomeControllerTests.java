package com.ridesync.server.controller;

import com.ridesync.server.config.SecurityConfig;
import com.ridesync.server.dto.HomeResponse;
import com.ridesync.server.repository.UserRepository;
import com.ridesync.server.security.JwtTokenProvider;
import com.ridesync.server.service.HomeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(HomeController.class)
@Import({SecurityConfig.class, JwtTokenProvider.class})
class HomeControllerTests {
    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider jwt;
    @MockitoBean UserRepository users;
    @MockitoBean HomeService home;

    @Test void rejectsMissingAndInvalidJwt() throws Exception {
        mvc.perform(get("/api/v1/users/me/home")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me/home").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(home);
    }

    @Test void usesJwtUserAndSerializesContractIncludingUnsavedNulls() throws Exception {
        when(users.existsById(2L)).thenReturn(true);
        when(home.getHome(2L)).thenReturn(new HomeResponse(BigDecimal.TEN, new BigDecimal("12.34"), 2,
                LocalDate.of(2026, 11, 25), List.of(new HomeResponse.RecentRide(10L, "한강모임",
                LocalDateTime.of(2026, 11, 25, 14, 0), null, null))));
        mvc.perform(get("/api/v1/users/me/home").param("userId", "99")
                .header("Authorization", "Bearer " + jwt.createToken(2L)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.totalDistance").value(10))
                .andExpect(jsonPath("$.averageSpeed").value(12.34))
                .andExpect(jsonPath("$.totalRides").value(2))
                .andExpect(jsonPath("$.lastRideDate").value("2026-11-25"))
                .andExpect(jsonPath("$.recentRides[0].length()").value(5))
                .andExpect(jsonPath("$.recentRides[0].rideSessionId").value(10))
                .andExpect(jsonPath("$.recentRides[0].groupName").value("한강모임"))
                .andExpect(jsonPath("$.recentRides[0].startedAt").value("2026-11-25T14:00:00"))
                .andExpect(jsonPath("$.recentRides[0].distance").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.recentRides[0].averageSpeed").value(org.hamcrest.Matchers.nullValue()));
        verify(home).getHome(2L);
    }
}
