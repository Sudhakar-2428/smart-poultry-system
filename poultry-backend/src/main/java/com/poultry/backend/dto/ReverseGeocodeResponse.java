package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReverseGeocodeResponse {
    private String address;
    private String village;
    private String district;
    private String state;
    private String country;
    private String pinCode;
    private Double latitude;
    private Double longitude;
    private Double accuracy;
    private String formattedAddress;
}
