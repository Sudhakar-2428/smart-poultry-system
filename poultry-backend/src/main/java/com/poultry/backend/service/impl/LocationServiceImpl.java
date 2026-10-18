package com.poultry.backend.service.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.poultry.backend.dto.ReverseGeocodeRequest;
import com.poultry.backend.dto.ReverseGeocodeResponse;
import com.poultry.backend.exception.ValidationException;
import com.poultry.backend.service.LocationService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocationServiceImpl implements LocationService {

    private final RestTemplate restTemplate;

    private static final String NOMINATIM_URL = "https://nominatim.openstreetmap.org/reverse?format=json&lat={lat}&lon={lon}&addressdetails=1";
    private static final String BIGDATACLOUD_URL = "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude={lat}&longitude={lon}&localityLanguage=en";

    @Override
    public ReverseGeocodeResponse reverseGeocode(ReverseGeocodeRequest request) {
        Double lat = request.getLatitude();
        Double lon = request.getLongitude();

        if (lat == null || lat < -90.0 || lat > 90.0) {
            throw new ValidationException("Latitude must be between -90 and 90 degrees");
        }
        if (lon == null || lon < -180.0 || lon > 180.0) {
            throw new ValidationException("Longitude must be between -180 and 180 degrees");
        }

        log.info("Processing reverse geocoding request for lat: {}, lon: {}, accuracy: {}", lat, lon, request.getAccuracy());

        // 1. Primary provider: OpenStreetMap Nominatim with addressdetails=1
        ReverseGeocodeResponse result = tryNominatimGeocoding(lat, lon);

        // 2. Fallback provider: BigDataCloud client API
        if (result == null) {
            result = tryBigDataCloudGeocoding(lat, lon);
        }

        // 3. If neither provider resolved the address, return coordinates without fabricating fake address fields
        if (result == null) {
            log.warn("All reverse geocoding providers failed for coordinates ({}, {})", lat, lon);
            result = ReverseGeocodeResponse.builder()
                    .latitude(lat)
                    .longitude(lon)
                    .accuracy(request.getAccuracy())
                    .build();
        } else {
            result.setLatitude(lat);
            result.setLongitude(lon);
            if (request.getAccuracy() != null) {
                result.setAccuracy(request.getAccuracy());
            }
        }

        return result;
    }

    private ReverseGeocodeResponse tryNominatimGeocoding(Double lat, Double lon) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("User-Agent", "SmartPoultryManagement/1.0 (contact@smartpoultry.com)");
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            ResponseEntity<NominatimResponse> response = restTemplate.exchange(
                    NOMINATIM_URL,
                    HttpMethod.GET,
                    entity,
                    NominatimResponse.class,
                    lat, lon
            );

            NominatimResponse body = response.getBody();
            if (body != null) {
                NominatimAddress addr = body.getAddress();
                String farmAddress = null;
                String village = null;
                String district = null;
                String state = null;
                String country = null;
                String pinCode = null;

                if (addr != null) {
                    // Map road / building / house_number
                    if (isNotBlank(addr.getHouseNumber()) && isNotBlank(addr.getRoad())) {
                        farmAddress = addr.getHouseNumber().trim() + " " + addr.getRoad().trim();
                    } else if (isNotBlank(addr.getRoad())) {
                        farmAddress = addr.getRoad().trim();
                    } else if (isNotBlank(addr.getBuilding())) {
                        farmAddress = addr.getBuilding().trim();
                    } else if (isNotBlank(addr.getFarm())) {
                        farmAddress = addr.getFarm().trim();
                    }

                    // Map Village / Suburb: Most specific locality-level value returned by provider
                    village = firstNonBlank(addr.getVillage(), addr.getHamlet(), addr.getSuburb(), addr.getNeighbourhood(), addr.getQuarter(), addr.getResidential(), addr.getTown());

                    // Map District / City: Appropriate administrative city/district returned by provider
                    district = firstNonBlank(addr.getCity(), addr.getCityDistrict(), addr.getDistrict(), addr.getCounty(), addr.getStateDistrict(), addr.getTown(), addr.getMunicipality());

                    // Map State / Region
                    state = firstNonBlank(addr.getState(), addr.getStateDistrict(), addr.getRegion(), addr.getProvince());

                    // Map Country
                    country = isNotBlank(addr.getCountry()) ? addr.getCountry().trim() : null;

                    // Map Postal/PIN code
                    pinCode = isNotBlank(addr.getPostcode()) ? addr.getPostcode().trim() : null;
                }

                // If street address was blank, use first segment of display_name or locality name
                if (!isNotBlank(farmAddress)) {
                    if (isNotBlank(body.getDisplayName())) {
                        String[] parts = body.getDisplayName().split(",");
                        if (parts.length > 0 && isNotBlank(parts[0])) {
                            farmAddress = parts[0].trim();
                        }
                    } else if (isNotBlank(village)) {
                        farmAddress = village;
                    }
                }

                return ReverseGeocodeResponse.builder()
                        .address(farmAddress)
                        .village(village)
                        .district(district)
                        .state(state)
                        .country(country)
                        .pinCode(pinCode)
                        .formattedAddress(body.getDisplayName())
                        .build();
            }
        } catch (Exception e) {
            log.warn("Nominatim reverse geocoding failed for ({}, {}): {}", lat, lon, e.getMessage());
        }
        return null;
    }

    private ReverseGeocodeResponse tryBigDataCloudGeocoding(Double lat, Double lon) {
        try {
            BigDataCloudResponse response = restTemplate.getForObject(BIGDATACLOUD_URL, BigDataCloudResponse.class, lat, lon);
            if (response != null) {
                String locality = isNotBlank(response.getLocality()) ? response.getLocality().trim() : null;
                String state = isNotBlank(response.getPrincipalSubdivision()) ? response.getPrincipalSubdivision().trim() : null;
                String country = isNotBlank(response.getCountryName()) ? response.getCountryName().trim() : null;
                String pinCode = isNotBlank(response.getPostcode()) ? response.getPostcode().trim() : null;

                StringBuilder sb = new StringBuilder();
                if (locality != null) sb.append(locality).append(", ");
                if (state != null) sb.append(state).append(", ");
                if (country != null) sb.append(country);
                String formatted = sb.toString().replaceAll(", $", "");

                return ReverseGeocodeResponse.builder()
                        .address(locality)
                        .village(null)
                        .district(locality)
                        .state(state)
                        .country(country)
                        .pinCode(pinCode)
                        .formattedAddress(!formatted.isBlank() ? formatted : null)
                        .build();
            }
        } catch (Exception e) {
            log.warn("BigDataCloud reverse geocoding failed for ({}, {}): {}", lat, lon, e.getMessage());
        }
        return null;
    }

    private boolean isNotBlank(String s) {
        return s != null && !s.trim().isBlank();
    }

    private String firstNonBlank(String... values) {
        if (values == null) return null;
        for (String v : values) {
            if (isNotBlank(v)) {
                return v.trim();
            }
        }
        return null;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class NominatimResponse {
        @JsonProperty("display_name")
        private String displayName;

        @JsonProperty("address")
        private NominatimAddress address;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class NominatimAddress {
        private String road;
        @JsonProperty("house_number")
        private String houseNumber;
        private String building;
        private String pedestrian;
        private String hamlet;
        private String farm;
        private String village;
        private String suburb;
        private String neighbourhood;
        private String quarter;
        private String residential;
        private String city;
        private String town;
        private String municipality;
        @JsonProperty("city_district")
        private String cityDistrict;
        private String county;
        private String district;
        private String state;
        @JsonProperty("state_district")
        private String stateDistrict;
        private String region;
        private String province;
        private String country;
        private String postcode;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class BigDataCloudResponse {
        private String locality;
        private String principalSubdivision;
        private String countryName;
        private String postcode;
    }
}
