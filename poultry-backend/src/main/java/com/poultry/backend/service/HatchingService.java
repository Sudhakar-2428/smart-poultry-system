package com.poultry.backend.service;

import com.poultry.backend.dto.*;
import com.poultry.backend.entity.BrooderStatus;
import com.poultry.backend.entity.IncubatorStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface HatchingService {

    // Incubator methods
    IncubatorResponse createIncubator(IncubatorRequest request);
    IncubatorResponse getIncubatorById(Long id);
    IncubatorResponse updateIncubator(Long id, IncubatorRequest request);
    IncubatorResponse changeIncubatorStatus(Long id, IncubatorStatusRequest request);
    Page<IncubatorResponse> searchIncubators(
            String batchCode,
            IncubatorStatus status,
            LocalDate expectedHatchDate,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    );

    // Hatch Result methods
    HatchResultResponse saveHatchResult(HatchResultRequest request);
    HatchResultResponse getHatchResultById(Long id);
    Page<HatchResultResponse> searchHatchResults(
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    );

    // Dashboard & Stats
    HatchingDashboardStats getDashboardStats();

    // Candling methods
    CandlingRecordDTOs.CandlingRecordResponse recordCandling(CandlingRecordDTOs.CandlingRecordRequest request);
    java.util.List<CandlingRecordDTOs.CandlingRecordResponse> getCandlingRecords(Long batchId);

    // Brooder methods
    Page<BrooderResponse> searchBrooders(
            String brooderCode,
            BrooderStatus status,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable
    );
    BrooderResponse getBrooderById(Long id);
    BrooderResponse completeBrooder(Long id);

    // Module 2 Natural Hatching Lifecycle methods
    ChickRegistrationDTOs.ChickRegistrationSummaryResponse recordChicksBorn(Long batchId, NaturalHatchingDTOs.RecordChicksBornRequest request);
    IncubatorResponse markHenLeft(Long batchId, NaturalHatchingDTOs.MarkHenLeftRequest request, String currentUser);
    IncubatorResponse completeHatching(Long batchId, NaturalHatchingDTOs.CompleteHatchingRequest request, String currentUser);
    java.util.List<IncubatorResponse> getActiveNaturalHatches();
    java.util.List<IncubatorResponse> getHatchingHistory();

    // Module 7 Ready to Hatch & Natural Hatching Batch creation
    java.util.List<NaturalHatchingDTOs.EligibleHenHatchingResponse> getEligibleHensForNaturalHatching();
    NaturalHatchingDTOs.EligibleHenHatchingResponse getEligibleHatchingInfoForHen(Long henId);
    IncubatorResponse startNaturalHatchingWorkflow(NaturalHatchingDTOs.StartNaturalHatchingRequest request);
    void checkAndAutoCompleteOverdueBatches();
    java.util.List<ChickenSummaryResponse> getChicksForBatch(Long batchId);
}
