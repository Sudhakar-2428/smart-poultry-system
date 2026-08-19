package com.poultry.backend.service;

import com.poultry.backend.dto.ChickRegistrationDTOs;

public interface ChickRegistrationService {
    ChickRegistrationDTOs.ChickRegistrationSummaryResponse registerChicksForHatchBatch(Long incubatorBatchId);
    ChickRegistrationDTOs.ChickRegistrationSummaryResponse registerChicks(ChickRegistrationDTOs.RegisterChicksRequest request);
    ChickRegistrationDTOs.ParentChickStatsResponse getParentChickStats(Long chickenId);
    ChickRegistrationDTOs.ChickReportDTO getChickReport(String reportType, Long filterId);

    // Module 3 Chicks With Hen & Separation methods
    ChickRegistrationDTOs.ChickWithHenSummaryDTO getChicksWithHenForMother(Long motherId);
    ChickRegistrationDTOs.SeparateChicksResponse separateChicks(ChickRegistrationDTOs.SeparateChicksRequest request, String currentUser);
    ChickRegistrationDTOs.ChickWithHenSummaryDTO getOverallChicksWithHenStats();

    // Module 4 Gender Identification methods
    ChickRegistrationDTOs.IdentifyChickGenderResponse identifyGender(ChickRegistrationDTOs.IdentifyChickGenderRequest request, String currentUser);
    java.util.List<ChickRegistrationDTOs.RegisteredChickDTO> getPendingGenderChicks();

    // Module 5 Chick Transfer & Foster Hen methods
    ChickRegistrationDTOs.TransferChickResponse transferChicks(ChickRegistrationDTOs.TransferChickRequest request, String currentUser);
}
