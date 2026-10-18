package com.poultry.backend.service;

import com.poultry.backend.dto.MasterDataDTOs.UpdateWorkerPermissionRequest;
import com.poultry.backend.dto.MasterDataDTOs.WorkerPermissionResponse;

public interface WorkerPermissionService {

    WorkerPermissionResponse getWorkerPermissions(Long farmId, Long workerId, String currentUserEmail);

    WorkerPermissionResponse updateWorkerPermissions(
            Long farmId, Long workerId, UpdateWorkerPermissionRequest request, String currentUserEmail
    );

    java.util.Map<String, Object> getMyConfigurationPermissions(Long farmId, String currentUserEmail);
}
