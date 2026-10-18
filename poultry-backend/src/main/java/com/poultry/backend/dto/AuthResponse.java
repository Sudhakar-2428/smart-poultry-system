package com.poultry.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String token;
    @Builder.Default
    private String tokenType = "Bearer";
    private Long expiresIn; // Token lifetime in milliseconds
    private UserDto user;
    private String systemRole;
    private String currentFarmRole;
    private Long farmId;
    private String farmUniqueId;
    private String farmName;
}
