package com.poultry.backend.dto;

import com.poultry.backend.entity.CustomerStatus;
import com.poultry.backend.entity.CustomerType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerRequest {

    @Size(min = 2, max = 50, message = "Customer code length must be between 2 and 50 characters")
    private String customerCode;

    @NotNull(message = "Customer name is required")
    @Size(min = 2, max = 100, message = "Customer name length must be between 2 and 100 characters")
    private String customerName;

    @jakarta.validation.constraints.Pattern(regexp = "^$|^[0-9]{10}$", message = "Enter a valid 10-digit Indian mobile number.")
    private String phoneNumber;

    private String areaOrVillage;

    private Long farmId;

    @Email(message = "Invalid email format")
    private String email;

    private String address;

    private CustomerType customerType;

    private CustomerStatus status;

    private String remarks;
}
