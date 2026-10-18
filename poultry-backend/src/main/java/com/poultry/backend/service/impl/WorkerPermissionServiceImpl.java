package com.poultry.backend.service.impl;

import com.poultry.backend.dto.MasterDataDTOs.UpdateWorkerPermissionRequest;
import com.poultry.backend.dto.MasterDataDTOs.WorkerPermissionResponse;
import com.poultry.backend.entity.ConfigurationAuditLog;
import com.poultry.backend.entity.FarmMember;
import com.poultry.backend.entity.FarmRole;
import com.poultry.backend.entity.MembershipStatus;
import com.poultry.backend.entity.User;
import com.poultry.backend.exception.NotFoundException;
import com.poultry.backend.repository.ConfigurationAuditLogRepository;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.FarmRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.service.WorkerPermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkerPermissionServiceImpl implements WorkerPermissionService {

    private final FarmRepository farmRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final UserRepository userRepository;
    private final ConfigurationAuditLogRepository auditLogRepository;

    private User validatePrimaryOwner(Long farmId, String currentUserEmail) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new AccessDeniedException("User not found: " + currentUserEmail));

        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        boolean isOwner = memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && (m.getRole() == FarmRole.PRIMARY_OWNER)
                        && m.getStatus() == MembershipStatus.APPROVED);

        if (!isOwner) {
            log.warn("Access Denied: User {} is not the Primary Owner of farm {}", currentUserEmail, farmId);
            throw new AccessDeniedException("Access Denied: Only the Primary Owner can configure manager permissions.");
        }
        return user;
    }

    private FarmMember resolveTargetMember(Long farmId, Long workerId) {
        // workerId could be the FarmMember ID or the User ID
        return farmMemberRepository.findByFarmIdAndUserId(farmId, workerId)
                .or(() -> farmMemberRepository.findById(workerId).filter(m -> m.getFarm().getId().equals(farmId)))
                .orElseThrow(() -> new NotFoundException("Farm member not found with ID: " + workerId + " for farm: " + farmId));
    }

    @Override
    @Transactional(readOnly = true)
    public WorkerPermissionResponse getWorkerPermissions(Long farmId, Long workerId, String currentUserEmail) {
        validatePrimaryOwner(farmId, currentUserEmail);
        FarmMember member = resolveTargetMember(farmId, workerId);

        return WorkerPermissionResponse.builder()
                .workerId(member.getUser().getId())
                .farmMemberId(member.getId())
                .farmId(farmId)
                .fullName(member.getUser().getFullName())
                .email(member.getUser().getEmail())
                .role(member.getRole())
                .canManageMasterData(Boolean.TRUE.equals(member.getCanManageMasterData()))
                .canManageLifecycleSettings(Boolean.TRUE.equals(member.getCanManageLifecycleSettings()))
                .build();
    }

    @Override
    @Transactional
    public WorkerPermissionResponse updateWorkerPermissions(
            Long farmId, Long workerId, UpdateWorkerPermissionRequest request, String currentUserEmail
    ) {
        User actor = validatePrimaryOwner(farmId, currentUserEmail);
        FarmMember target = resolveTargetMember(farmId, workerId);

        if (target.getRole() == FarmRole.PRIMARY_OWNER) {
            throw new AccessDeniedException("Primary Owner permissions are implicit and cannot be modified.");
        }

        String prevVal = String.format("canManageMasterData=%s, canManageLifecycleSettings=%s",
                target.getCanManageMasterData(), target.getCanManageLifecycleSettings());

        target.setCanManageMasterData(Boolean.TRUE.equals(request.getCanManageMasterData()));
        target.setCanManageLifecycleSettings(Boolean.TRUE.equals(request.getCanManageLifecycleSettings()));
        FarmMember saved = farmMemberRepository.save(target);

        String newVal = String.format("canManageMasterData=%s, canManageLifecycleSettings=%s",
                saved.getCanManageMasterData(), saved.getCanManageLifecycleSettings());

        // Audit Log
        ConfigurationAuditLog auditLog = ConfigurationAuditLog.builder()
                .farmId(farmId)
                .actorId(actor.getId())
                .actorName(actor.getFullName())
                .actorRole(FarmRole.PRIMARY_OWNER.name())
                .permissionUsed("PRIMARY_OWNER")
                .operationType("UPDATE_PERMISSIONS")
                .entityType("MANAGER_PERMISSIONS")
                .entityName("Manager Permissions: " + target.getUser().getFullName())
                .category("PERMISSIONS")
                .previousValue(prevVal)
                .newValue(newVal)
                .details(String.format("Primary Owner '%s' updated permissions for %s (%s)",
                        actor.getFullName(), target.getUser().getFullName(), target.getRole()))
                .build();
        auditLogRepository.save(auditLog);

        log.info("Permissions updated for user {} on farm {}: MasterData={}, Lifecycle={}",
                target.getUser().getEmail(), farmId, saved.getCanManageMasterData(), saved.getCanManageLifecycleSettings());

        return WorkerPermissionResponse.builder()
                .workerId(saved.getUser().getId())
                .farmMemberId(saved.getId())
                .farmId(farmId)
                .fullName(saved.getUser().getFullName())
                .email(saved.getUser().getEmail())
                .role(saved.getRole())
                .canManageMasterData(saved.getCanManageMasterData())
                .canManageLifecycleSettings(saved.getCanManageLifecycleSettings())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getMyConfigurationPermissions(Long farmId, String currentUserEmail) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new AccessDeniedException("User not found: " + currentUserEmail));
        boolean isSuperAdmin = user.getRole() == com.poultry.backend.entity.Role.SUPER_ADMIN;
        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());

        // 1. Check for membership matching explicit farmId
        FarmMember membership = null;
        if (farmId != null && farmId > 0) {
            membership = memberships.stream()
                    .filter(m -> m.getFarm() != null && m.getFarm().getId().equals(farmId) && m.getStatus() == MembershipStatus.APPROVED)
                    .findFirst()
                    .orElse(null);
        }

        // 2. If client supplied fallback/unspecified farmId (like 1) and user has no approved membership in farmId,
        // resolve to user's verified current approved farm membership
        if (membership == null && !memberships.isEmpty()) {
            FarmMember approvedMember = memberships.stream()
                    .filter(m -> m.getStatus() == MembershipStatus.APPROVED)
                    .findFirst()
                    .orElse(null);

            if (approvedMember != null) {
                boolean isOwnerOfApproved = approvedMember.getRole() == FarmRole.PRIMARY_OWNER || approvedMember.getRole() == FarmRole.CO_OWNER;
                // If farmId is null, not found in DB, or generic client fallback (1L) where user has no membership, resolve to verified farm
                if (farmId == null || !farmRepository.existsById(farmId) || (farmId.equals(1L) && isOwnerOfApproved)) {
                    membership = approvedMember;
                }
            }
        }

        boolean isOwner = isSuperAdmin || (membership != null && (membership.getRole() == FarmRole.PRIMARY_OWNER || membership.getRole() == FarmRole.CO_OWNER));
        boolean canMD = isSuperAdmin || isOwner || (membership != null && Boolean.TRUE.equals(membership.getCanManageMasterData()));
        boolean canLC = isSuperAdmin || isOwner || (membership != null && Boolean.TRUE.equals(membership.getCanManageLifecycleSettings()));
        String role = isSuperAdmin ? "SUPER_ADMIN" : (membership != null && membership.getRole() != null ? membership.getRole().name() : "NONE");

        Long resolvedFarmId = membership != null && membership.getFarm() != null ? membership.getFarm().getId() : farmId;
        String farmUniqueId = membership != null && membership.getFarm() != null ? membership.getFarm().getFarmUniqueId() : null;
        String farmName = membership != null && membership.getFarm() != null ? membership.getFarm().getName() : null;

        java.util.Map<String, Object> result = new java.util.HashMap<>();
        result.put("farmId", resolvedFarmId);
        result.put("farmUniqueId", farmUniqueId);
        result.put("farmName", farmName);
        result.put("isPrimaryOwner", isOwner);
        result.put("canManageMasterData", canMD);
        result.put("canManageLifecycleSettings", canLC);
        result.put("farmRole", role);
        return result;
    }
}
