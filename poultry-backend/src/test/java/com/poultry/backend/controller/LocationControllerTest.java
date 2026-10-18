package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.ReverseGeocodeRequest;
import com.poultry.backend.dto.ReverseGeocodeResponse;
import com.poultry.backend.service.LocationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class LocationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LocationService locationService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Reverse geocode POST endpoint returns structured address")
    void testReverseGeocode_Post_Success() throws Exception {
        ReverseGeocodeResponse mockResponse = ReverseGeocodeResponse.builder()
                .address("100 Farm Lane")
                .village("Oak Valley")
                .district("Fresno County")
                .state("California")
                .country("USA")
                .pinCode("93720")
                .latitude(36.7468)
                .longitude(-119.7726)
                .accuracy(12.0)
                .build();

        Mockito.when(locationService.reverseGeocode(any())).thenReturn(mockResponse);

        ReverseGeocodeRequest req = ReverseGeocodeRequest.builder()
                .latitude(36.7468)
                .longitude(-119.7726)
                .accuracy(12.0)
                .build();

        mockMvc.perform(post("/api/v1/location/reverse-geocode")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.address", is("100 Farm Lane")))
                .andExpect(jsonPath("$.data.village", is("Oak Valley")))
                .andExpect(jsonPath("$.data.district", is("Fresno County")))
                .andExpect(jsonPath("$.data.pinCode", is("93720")))
                .andExpect(jsonPath("$.data.accuracy", is(12.0)));
    }

    @Test
    @DisplayName("Reverse geocode GET endpoint returns structured address")
    void testReverseGeocode_Get_Success() throws Exception {
        ReverseGeocodeResponse mockResponse = ReverseGeocodeResponse.builder()
                .address("200 Valley Rd")
                .district("Bakersfield")
                .state("California")
                .country("USA")
                .latitude(35.3733)
                .longitude(-119.0187)
                .build();

        Mockito.when(locationService.reverseGeocode(any())).thenReturn(mockResponse);

        mockMvc.perform(get("/api/v1/location/reverse-geocode")
                .param("lat", "35.3733")
                .param("lon", "-119.0187"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.address", is("200 Valley Rd")))
                .andExpect(jsonPath("$.data.district", is("Bakersfield")));
    }

    @Test
    @DisplayName("Reverse geocode rejects invalid latitude > 90")
    void testReverseGeocode_InvalidLatitude_Returns400() throws Exception {
        ReverseGeocodeRequest req = ReverseGeocodeRequest.builder()
                .latitude(99.0)
                .longitude(10.0)
                .build();

        mockMvc.perform(post("/api/v1/location/reverse-geocode")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Reverse geocode rejects invalid longitude > 180")
    void testReverseGeocode_InvalidLongitude_Returns400() throws Exception {
        ReverseGeocodeRequest req = ReverseGeocodeRequest.builder()
                .latitude(10.0)
                .longitude(199.0)
                .build();

        mockMvc.perform(post("/api/v1/location/reverse-geocode")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }
}
