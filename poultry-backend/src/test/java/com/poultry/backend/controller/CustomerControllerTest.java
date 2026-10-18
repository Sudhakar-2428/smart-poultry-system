package com.poultry.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.poultry.backend.dto.CustomerRequest;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        customerRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testCustomerRegistration_Success_AutoGeneratesCustomerId() throws Exception {
        CustomerRequest request = CustomerRequest.builder()
                .customerName("Sudhakar")
                .phoneNumber("9876543210")
                .areaOrVillage("Dharapuram")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.customerName").value("Sudhakar"))
                .andExpect(jsonPath("$.data.phoneNumber").value("9876543210"))
                .andExpect(jsonPath("$.data.areaOrVillage").value("Dharapuram"))
                .andExpect(jsonPath("$.data.customerCode", startsWith("CUST-")));
    }

    @Test
    @WithMockUser(username = "sales@farm.com", roles = {"SALES_MANAGER"})
    void testCustomerRegistration_SalesManagerRole_Allowed() throws Exception {
        CustomerRequest request = CustomerRequest.builder()
                .customerName("Suresh Kumar")
                .phoneNumber("9876123456")
                .areaOrVillage("Karur")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.customerName").value("Suresh Kumar"));
    }

    @Test
    @WithMockUser(username = "worker@farm.com", roles = {"WORKER"})
    void testCustomerRegistration_UnauthorizedWorker_Forbidden() throws Exception {
        CustomerRequest request = CustomerRequest.builder()
                .customerName("Ramesh")
                .phoneNumber("9876543211")
                .areaOrVillage("Vellakoil")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testCustomerRegistration_DuplicatePhoneNumber_Rejected() throws Exception {
        Customer c1 = Customer.builder()
                .customerCode("CUST-000001")
                .customerName("Existing Customer")
                .phoneNumber("9876543210")
                .areaOrVillage("Dharapuram")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build();
        customerRepository.save(c1);

        CustomerRequest duplicateReq = CustomerRequest.builder()
                .customerName("New Person")
                .phoneNumber("9876543210")
                .areaOrVillage("Different Area")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateReq)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("A customer with this mobile number already exists.")));
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testCustomerRegistration_InvalidPhoneNumber_Rejected() throws Exception {
        CustomerRequest req1 = CustomerRequest.builder()
                .customerName("Sudhakar")
                .phoneNumber("12345") // Too short
                .areaOrVillage("Dharapuram")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testCustomerRegistration_EmptyNameOrArea_Rejected() throws Exception {
        CustomerRequest reqNoName = CustomerRequest.builder()
                .customerName("   ")
                .phoneNumber("9876543210")
                .areaOrVillage("Dharapuram")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqNoName)))
                .andExpect(status().isBadRequest());

        CustomerRequest reqNoArea = CustomerRequest.builder()
                .customerName("Sudhakar")
                .phoneNumber("9876543210")
                .areaOrVillage("   ")
                .build();

        mockMvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqNoArea)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testContactSearch_PartialName_PrefixMiddleSuffix() throws Exception {
        Customer c = Customer.builder()
                .customerCode("CUST-000001")
                .customerName("Sudhakar")
                .phoneNumber("9876543210")
                .areaOrVillage("Dharapuram")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build();
        customerRepository.save(c);

        // Search by prefix "su"
        mockMvc.perform(get("/api/v1/customers/search?q=su"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].customerName").value("Sudhakar"));

        // Search by middle "dhak"
        mockMvc.perform(get("/api/v1/customers/search?q=dhak"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].customerName").value("Sudhakar"));

        // Search by suffix "kar"
        mockMvc.perform(get("/api/v1/customers/search?q=kar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].customerName").value("Sudhakar"));
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testContactSearch_PartialPhoneDigits_FirstAndLast() throws Exception {
        Customer c = Customer.builder()
                .customerCode("CUST-000001")
                .customerName("Sudhakar")
                .phoneNumber("9876543210")
                .areaOrVillage("Dharapuram")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build();
        customerRepository.save(c);

        // Search by first phone digits "98"
        mockMvc.perform(get("/api/v1/customers/search?q=98"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].phoneNumber").value("9876543210"));

        // Search by last phone digits "10"
        mockMvc.perform(get("/api/v1/customers/search?q=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].phoneNumber").value("9876543210"));
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testContactSearch_CaseInsensitive() throws Exception {
        Customer c = Customer.builder()
                .customerCode("CUST-000001")
                .customerName("Sudhakar")
                .phoneNumber("9876543210")
                .areaOrVillage("Dharapuram")
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build();
        customerRepository.save(c);

        mockMvc.perform(get("/api/v1/customers/search?q=SUDHAKAR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].customerName").value("Sudhakar"));
    }

    @Test
    @WithMockUser(username = "owner@farm.com", roles = {"PRIMARY_OWNER"})
    void testContactSearch_FarmScoping() throws Exception {
        Customer cFarm1 = Customer.builder()
                .customerCode("CUST-000001")
                .customerName("Farm 1 Customer")
                .phoneNumber("9876543211")
                .areaOrVillage("Area 1")
                .farmId(1L)
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build();
        Customer cFarm2 = Customer.builder()
                .customerCode("CUST-000002")
                .customerName("Farm 2 Customer")
                .phoneNumber("9876543222")
                .areaOrVillage("Area 2")
                .farmId(2L)
                .customerType(CustomerType.RETAIL)
                .status(CustomerStatus.ACTIVE)
                .build();
        customerRepository.save(cFarm1);
        customerRepository.save(cFarm2);

        // Searching with farmId=1 should only return Farm 1 customer
        mockMvc.perform(get("/api/v1/customers/search?q=Customer&farmId=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].customerName").value("Farm 1 Customer"));
    }
}
