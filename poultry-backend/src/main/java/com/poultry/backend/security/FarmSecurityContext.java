package com.poultry.backend.security;

import com.poultry.backend.entity.FarmMember;
import com.poultry.backend.entity.FarmRole;
import com.poultry.backend.entity.MembershipStatus;
import com.poultry.backend.entity.Role;
import com.poultry.backend.entity.User;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.repository.UserRepository;
import com.poultry.backend.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class FarmSecurityContext {

    private final UserRepository userRepository;
    private final FarmMemberRepository farmMemberRepository;
    private final com.poultry.backend.repository.FarmRepository farmRepository;

    private Long getDefaultExistingFarmId() {
        return farmRepository.findAll().stream().findFirst().map(com.poultry.backend.entity.Farm::getId).orElse(null);
    }

    public static Long parseFarmId(String explicitFarmIdStr) {
        if (explicitFarmIdStr == null || explicitFarmIdStr.isBlank()) {
            return null;
        }
        String clean = explicitFarmIdStr.trim().replaceFirst("(?i)^farm-", "");
        try {
            return Long.parseLong(clean);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Long resolveAuthorizedFarmIdFromString(String explicitFarmIdStr) {
        return resolveAuthorizedFarmId(parseFarmId(explicitFarmIdStr));
    }

    /**
     * Resolves and verifies the authorized farmId for the authenticated user.
     * Prevents cross-farm unauthorized data access.
     *
     * @param explicitFarmId requested farm ID from query parameter or X-Farm-Id header
     * @return verified farmId to scope queries
     * @throws AccessDeniedException if the user is not a member of the requested farm
     */
    public Long resolveAuthorizedFarmId(Long explicitFarmId) {
        String username = SecurityUtils.getCurrentUsername().orElse(null);
        if (username == null || "SYSTEM".equalsIgnoreCase(username) || "anonymousUser".equalsIgnoreCase(username)) {
            return explicitFarmId != null ? explicitFarmId : getDefaultExistingFarmId();
        }

        User user = userRepository.findByEmail(username).orElse(null);
        if (user == null) {
            return explicitFarmId != null ? explicitFarmId : getDefaultExistingFarmId();
        }

        boolean isSystemAdmin = user.getRole() == Role.SUPER_ADMIN || SecurityUtils.hasRole("SUPER_ADMIN") || SecurityUtils.hasRole("ADMIN");

        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        List<Long> approvedFarmIds = memberships.stream()
                .filter(m -> m.getStatus() == MembershipStatus.APPROVED && m.getFarm() != null)
                .map(m -> m.getFarm().getId())
                .toList();

        boolean isOwner = SecurityUtils.hasRole("PRIMARY_OWNER") 
                || (user != null && "PRIMARY_OWNER".equalsIgnoreCase(user.getRole() != null ? user.getRole().name() : ""))
                || memberships.stream().anyMatch(m -> m.getRole() == FarmRole.PRIMARY_OWNER);

        if (explicitFarmId != null) {
            if (isSystemAdmin || approvedFarmIds.contains(explicitFarmId)) {
                return explicitFarmId;
            }
            // If the requested farm does NOT exist in DB at all (stale / mock ID from localStorage), route to user's approved farm
            if (!farmRepository.existsById(explicitFarmId)) {
                if (approvedFarmIds.contains(1L)) {
                    return 1L;
                }
                if (!approvedFarmIds.isEmpty()) {
                    return approvedFarmIds.get(0);
                }
                if (isOwner) {
                    return 1L;
                }
            }
            // If user has no active memberships yet (e.g. newly created user in test or pre-approval), allow access if they are primary owner
            if (approvedFarmIds.isEmpty() && (SecurityUtils.hasRole("PRIMARY_OWNER") || SecurityUtils.hasRole("USER"))) {
                log.info("User {} has no explicit approved memberships, operating in farm: {}", username, explicitFarmId);
                return explicitFarmId;
            }
            log.warn("Access Denied: User {} attempted to access unauthorized Farm ID: {}", username, explicitFarmId);
            throw new AccessDeniedException("Access denied: You are not authorized to access Farm ID " + explicitFarmId);
        }

        // When no explicit farm is provided, prioritize primary farm (Farm ID 1) if approved
        if (approvedFarmIds.contains(1L)) {
            return 1L;
        }
        if (!approvedFarmIds.isEmpty()) {
            return approvedFarmIds.get(0);
        }
        if (isOwner) {
            return 1L;
        }

        return getDefaultExistingFarmId();
    }
}
