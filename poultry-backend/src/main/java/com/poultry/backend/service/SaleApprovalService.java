package com.poultry.backend.service;

import com.poultry.backend.dto.SaleApprovalDTOs.*;
import com.poultry.backend.entity.SaleApprovalStatus;

import java.util.List;
import java.util.Map;

public interface SaleApprovalService {

    SaleApprovalResponse createApprovalRequest(SaleApprovalCreateRequest request, String currentUserEmail);

    List<SaleApprovalResponse> getApprovalRequests(Long farmId, SaleApprovalStatus status, String currentUserEmail);

    SaleApprovalResponse getApprovalRequestById(Long id, String currentUserEmail);

    SaleApprovalResponse getApprovalRequestByCode(String requestCode, String currentUserEmail);

    SaleApprovalResponse approveRequest(Long id, SaleApprovalDecisionRequest decision, String currentUserEmail);

    SaleApprovalResponse rejectRequest(Long id, SaleApprovalDecisionRequest decision, String currentUserEmail);

    Map<String, Long> getApprovalCounts(Long farmId, String currentUserEmail);
}
