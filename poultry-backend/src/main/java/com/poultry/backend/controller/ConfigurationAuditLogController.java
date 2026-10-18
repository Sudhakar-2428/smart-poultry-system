package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.dto.MasterDataDTOs.ConfigurationAuditLogResponse;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.ConfigurationAuditLogRepository;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping({"/api/v1/farms/{farmId}/configuration-audit-logs", "/farms/{farmId}/configuration-audit-logs"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Configuration Audit Logs", description = "Audit trail for Master-Data and Lifecycle settings changes")
public class ConfigurationAuditLogController {

    private final ConfigurationAuditLogRepository auditLogRepository;
    private final FarmMemberRepository farmMemberRepository;

    @GetMapping
    @Operation(summary = "Get configuration audit history", description = "Retrieve immutable log of configuration actions for the farm")
    public ResponseEntity<ApiResponse<List<ConfigurationAuditLogResponse>>> getAuditLogs(
            @PathVariable Long farmId,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        verifyFarmAccess(farmId, userDetails);

        List<ConfigurationAuditLog> logs = auditLogRepository.findByFarmIdOrderByCreatedAtDesc(farmId);
        List<ConfigurationAuditLogResponse> responseList = logs.stream().map(l ->
                ConfigurationAuditLogResponse.builder()
                        .id(l.getId())
                        .farmId(l.getFarmId())
                        .actorId(l.getActorId())
                        .actorName(l.getActorName())
                        .actorRole(l.getActorRole())
                        .permissionUsed(l.getPermissionUsed())
                        .operationType(l.getOperationType())
                        .entityType(l.getEntityType())
                        .entityName(l.getEntityName())
                        .category(l.getCategory())
                        .previousValue(l.getPreviousValue())
                        .newValue(l.getNewValue())
                        .details(l.getDetails())
                        .createdAt(l.getCreatedAt())
                        .build()
        ).collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(responseList, "Audit logs retrieved successfully"));
    }

    private void verifyFarmAccess(Long farmId, CustomUserDetails userDetails) {
        if (userDetails == null || userDetails.getUser() == null) {
            throw new AccessDeniedException("Authentication required");
        }
        User user = userDetails.getUser();
        if (user.getRole() == Role.SUPER_ADMIN) {
            return;
        }

        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        boolean hasAccess = memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && m.getStatus() == MembershipStatus.APPROVED
                        && (m.getRole() == FarmRole.PRIMARY_OWNER
                        || m.getRole() == FarmRole.CO_OWNER
                        || Boolean.TRUE.equals(m.getCanManageMasterData())
                        || Boolean.TRUE.equals(m.getCanManageLifecycleSettings())));

        if (!hasAccess) {
            throw new AccessDeniedException("Access Denied: You do not have permission to view configuration audit history for this farm.");
        }
    }
}
