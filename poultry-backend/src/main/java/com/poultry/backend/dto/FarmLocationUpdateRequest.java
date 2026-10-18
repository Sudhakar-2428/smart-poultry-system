package com.poultry.backend.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class FarmLocationUpdateRequest {
    @Size(max = 255, message = "Farm address cannot exceed 255 characters")
    @JsonAlias({"farmAddress", "address"})
    private String farmAddress;

    @Size(max = 100, message = "Village/suburb cannot exceed 100 characters")
    @JsonAlias({"village", "suburb"})
    private String village;

    @Size(max = 100, message = "District/city cannot exceed 100 characters")
    @JsonAlias({"district", "city"})
    private String district;

    @Size(max = 100, message = "State/region cannot exceed 100 characters")
    @JsonAlias({"state", "region"})
    private String state;

    @Size(max = 100, message = "Country cannot exceed 100 characters")
    private String country;

    @Pattern(regexp = "^$|^[a-zA-Z0-9\\-\\s]{3,12}$", message = "PIN/Postal code format is invalid")
    @JsonAlias({"pinCode", "postalCode", "zipCode"})
    private String pinCode;

    @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
    private Double latitude;

    @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
    private Double longitude;

    private Double locationAccuracyMeters;
}
