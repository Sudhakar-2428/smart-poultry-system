package com.poultry.backend;

import com.poultry.backend.dto.ChickGrowthDTOs;
import com.poultry.backend.entity.Chicken;
import com.poultry.backend.entity.ChickenCategory;
import com.poultry.backend.entity.User;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.service.ChickGrowthService;
import com.poultry.backend.service.ChickenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

@SpringBootTest
public class DataVerificationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ChickenRepository chickenRepository;

    @Autowired
    private ChickGrowthService chickGrowthService;

    @Autowired
    private ChickenService chickenService;

    @Autowired
    private com.poultry.backend.repository.FarmRepository farmRepository;

    @Autowired
    private com.poultry.backend.repository.FarmMemberRepository farmMemberRepository;

    @Test
    @org.springframework.transaction.annotation.Transactional
    public void verifyDataState() {
        System.err.println("=== USERS IN DB ===");
        List<User> users = userRepository.findAll();
        for (User u : users) {
            System.err.println("User ID: " + u.getId() + ", Email: " + u.getEmail() + ", Name: " + u.getFullName() + ", Role: " + u.getRole() + ", Phone: " + u.getPhoneNumber());
        }

        System.err.println("=== ALL FARMS IN DB ===");
        List<com.poultry.backend.entity.Farm> allFarms = farmRepository.findAll();
        for (com.poultry.backend.entity.Farm f : allFarms) {
            System.err.println("Farm ID: " + f.getId() + ", Name: " + f.getName() + ", UniqueID: " + f.getFarmUniqueId() + ", Phone: " + f.getPhone() + ", Email: " + f.getEmail());
        }

        System.err.println("=== ALL FARM MEMBERS IN DB ===");
        List<com.poultry.backend.entity.FarmMember> allMembers = farmMemberRepository.findAll();
        for (com.poultry.backend.entity.FarmMember m : allMembers) {
            System.err.println("Member ID: " + m.getId() + ", FarmID: " + (m.getFarm() != null ? m.getFarm().getId() : "null") 
                + ", UserID: " + (m.getUser() != null ? m.getUser().getId() + " (" + m.getUser().getEmail() + ")" : "null")
                + ", Role: " + m.getRole() + ", Status: " + m.getStatus());
        }

        System.err.println("=== CHICK GROWTH OVERVIEW MOTHER GROUPS ===");
        ChickGrowthDTOs.ChickGrowthOverviewResponse overview = chickGrowthService.getChickGrowthOverview();
        for (ChickGrowthDTOs.MotherHenGroupDTO g : overview.getMotherGroups()) {
            System.err.println("Mother Hen: " + g.getHenCode() + " (" + g.getHenName() + "), HenId: " + g.getHenId() 
                    + ", ChicksWithHen: " + g.getChicksWithHen() + ", TotalChicks: " + g.getTotalChicks());
        }

        System.out.println("=== SEARCH CHICKENS RESULT ===");
        org.springframework.data.domain.Page<com.poultry.backend.dto.ChickenSummaryResponse> searchRes =
                chickenService.searchChickens(null, null, null, null, null, null, null, null, null, null, null, null, null, null, 1L, org.springframework.data.domain.PageRequest.of(0, 50));
        System.out.println("Search Total Elements: " + searchRes.getTotalElements());
        for (com.poultry.backend.dto.ChickenSummaryResponse s : searchRes.getContent()) {
            System.out.println("Summary -> ID: " + s.getId() + ", Code: " + s.getChickenCode() 
                    + ", Name: " + s.getName() + ", Gender: " + s.getGender() 
                    + ", Status: " + s.getStatus() + ", Eligibility: " + s.getSaleEligibility()
                    + ", Reason: " + s.getSaleEligibilityReason());
        }
    }

    @Autowired
    private com.poultry.backend.service.FarmService farmService;

    @Test
    @org.springframework.transaction.annotation.Transactional
    public void testAuthoritativeFarmIdentity() {
        com.poultry.backend.entity.Farm farm1 = farmRepository.findById(1L).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals("Sudhakar's Farm", farm1.getName());
        org.junit.jupiter.api.Assertions.assertEquals("FARM-55538", farm1.getFarmUniqueId());
        org.junit.jupiter.api.Assertions.assertNotEquals("9876543210", farm1.getPhone());

        List<com.poultry.backend.entity.FarmMember> members = farmMemberRepository.findByFarmId(1L);
        boolean hasLocalDev = members.stream().anyMatch(m -> m.getUser() != null && "localdev@poultry.com".equalsIgnoreCase(m.getUser().getEmail()));
        org.junit.jupiter.api.Assertions.assertFalse(hasLocalDev, "localdev@poultry.com must NOT be a member of Farm 1");

        com.poultry.backend.dto.FarmProfileResponse profile = farmService.getFarmProfile(1L, "sudhakar@gmail.com");
        org.junit.jupiter.api.Assertions.assertEquals("Sudhakar's Farm", profile.getFarmName());
        org.junit.jupiter.api.Assertions.assertEquals("Sudhakar", profile.getOwnerName());
        org.junit.jupiter.api.Assertions.assertEquals("sudhakar@gmail.com", profile.getEmail());
        org.junit.jupiter.api.Assertions.assertEquals("8825912206", profile.getPhone());
        org.junit.jupiter.api.Assertions.assertEquals("FARM-55538", profile.getFarmUniqueId());
    }
}
