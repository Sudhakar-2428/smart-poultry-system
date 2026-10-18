package com.poultry.backend.service;

import com.poultry.backend.dto.MasterDataDTOs.CreateMasterDataRequest;
import com.poultry.backend.dto.MasterDataDTOs.MasterDataResponse;
import com.poultry.backend.dto.MasterDataDTOs.UpdateMasterDataRequest;
import com.poultry.backend.entity.MasterDataCategory;
import com.poultry.backend.security.CustomUserDetails;

import java.util.List;

public interface FarmMasterDataService {

    List<MasterDataResponse> getAllMasterData(Long farmId, Boolean activeOnly);

    List<MasterDataResponse> getMasterDataByCategory(Long farmId, MasterDataCategory category, Boolean activeOnly);

    MasterDataResponse getMasterDataById(Long farmId, Long id);

    MasterDataResponse createMasterData(Long farmId, CreateMasterDataRequest request, CustomUserDetails user);

    MasterDataResponse updateMasterData(Long farmId, Long id, UpdateMasterDataRequest request, CustomUserDetails user);

    MasterDataResponse toggleMasterDataStatus(Long farmId, Long id, CustomUserDetails user);

    MasterDataResponse deleteMasterData(Long farmId, Long id, CustomUserDetails user);

    void seedDefaultsIfEmpty(Long farmId);
}
