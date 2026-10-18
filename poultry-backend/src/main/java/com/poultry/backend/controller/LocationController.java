package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.ReverseGeocodeRequest;
import com.poultry.backend.dto.ReverseGeocodeResponse;
import com.poultry.backend.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping({"/api/v1/location", "/location"})
@RequiredArgsConstructor
@Tag(name = "Location Service", description = "Endpoints for reverse geocoding coordinates to structured addresses")
public class LocationController {

    private final LocationService locationService;

    @PostMapping({"/reverse-geocode", "/api/v1/location/reverse-geocode", "/location/reverse-geocode"})
    @Operation(summary = "Reverse geocode latitude and longitude", description = "Convert GPS coordinates (latitude, longitude) into structured address fields")
    public ResponseEntity<ApiResponse<ReverseGeocodeResponse>> reverseGeocode(
            @Valid @RequestBody ReverseGeocodeRequest request) {
        log.info("REST POST request to reverse geocode lat: {}, lon: {}", request.getLatitude(), request.getLongitude());
        ReverseGeocodeResponse responseData = locationService.reverseGeocode(request);
        ApiResponse<ReverseGeocodeResponse> response = ApiResponse.success(responseData, "Address retrieved successfully");
        return ResponseEntity.ok(response);
    }

    @GetMapping({"/reverse-geocode", "/api/v1/location/reverse-geocode", "/location/reverse-geocode"})
    @Operation(summary = "Reverse geocode latitude and longitude via GET", description = "Convert GPS coordinates via query parameters")
    public ResponseEntity<ApiResponse<ReverseGeocodeResponse>> reverseGeocodeGet(
            @RequestParam("lat") Double latitude,
            @RequestParam("lon") Double longitude,
            @RequestParam(value = "accuracy", required = false) Double accuracy) {
        log.info("REST GET request to reverse geocode lat: {}, lon: {}, accuracy: {}", latitude, longitude, accuracy);
        ReverseGeocodeRequest request = ReverseGeocodeRequest.builder()
                .latitude(latitude)
                .longitude(longitude)
                .accuracy(accuracy)
                .build();
        ReverseGeocodeResponse responseData = locationService.reverseGeocode(request);
        ApiResponse<ReverseGeocodeResponse> response = ApiResponse.success(responseData, "Address retrieved successfully");
        return ResponseEntity.ok(response);
    }
}
