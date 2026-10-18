package com.poultry.backend.controller;

import com.poultry.backend.common.ApiResponse;
import com.poultry.backend.entity.FarmMember;
import com.poultry.backend.entity.MembershipStatus;
import com.poultry.backend.entity.Role;
import com.poultry.backend.entity.User;
import com.poultry.backend.repository.FarmMemberRepository;
import com.poultry.backend.security.CustomUserDetails;
import com.poultry.backend.service.FarmSyncEventBroker;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping({"/api/v1/farms/{farmId}/sync-events", "/farms/{farmId}/sync-events"})
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Real-Time Sync", description = "Server-Sent Events and version polling for farm data synchronization")
public class FarmSyncEventController {

    private final FarmSyncEventBroker syncEventBroker;
    private final FarmMemberRepository farmMemberRepository;

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to farm real-time synchronization stream", description = "Server-Sent Events emitter for live cross-tab/cross-browser updates")
    public SseEmitter subscribeToSyncEvents(
            @PathVariable Long farmId,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        verifyFarmMember(farmId, userDetails);
        log.info("Client '{}' subscribed to SSE real-time stream for Farm ID {}",
                userDetails != null ? userDetails.getUsername() : "anon", farmId);
        return syncEventBroker.subscribe(farmId);
    }

    @GetMapping("/version")
    @Operation(summary = "Get current farm configuration version", description = "Poll current atomic version counter for fallback cache invalidation")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getVersion(
            @PathVariable Long farmId,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        verifyFarmMember(farmId, userDetails);
        long version = syncEventBroker.getVersion(farmId);
        return ResponseEntity.ok(ApiResponse.success(
                Map.of("farmId", farmId, "version", version, "timestamp", System.currentTimeMillis()),
                "Version retrieved successfully"
        ));
    }

    private void verifyFarmMember(Long farmId, CustomUserDetails userDetails) {
        if (userDetails == null || userDetails.getUser() == null) {
            throw new AccessDeniedException("Authentication required");
        }
        User user = userDetails.getUser();
        if (user.getRole() == Role.SUPER_ADMIN) {
            return;
        }
        List<FarmMember> memberships = farmMemberRepository.findByUserId(user.getId());
        boolean isMember = memberships.stream().anyMatch(m ->
                m.getFarm() != null && m.getFarm().getId().equals(farmId)
                        && m.getStatus() == MembershipStatus.APPROVED);
        if (!isMember) {
            throw new AccessDeniedException("Access Denied: You do not have permission to access farm " + farmId);
        }
    }
}
