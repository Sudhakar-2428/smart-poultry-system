package com.poultry.backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "worker_invitations", indexes = {
        @Index(name = "idx_worker_inv_farm_email", columnList = "farm_id, email"),
        @Index(name = "idx_worker_inv_token", columnList = "invitation_token")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkerInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Farm is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "farm_id", nullable = false)
    @ToString.Exclude
    private Farm farm;

    @NotBlank(message = "Worker email is required")
    @Email(message = "Valid email is required")
    @Column(nullable = false, length = 100)
    private String email;

    @NotBlank(message = "Worker phone number is required")
    @Column(name = "phone_number", nullable = false, length = 20)
    private String phoneNumber;

    @NotBlank(message = "Worker name is required")
    @Column(name = "worker_name", nullable = false, length = 100)
    private String workerName;

    @NotNull(message = "Invited role is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "invited_role", nullable = false, length = 30)
    private FarmRole invitedRole;

    @NotBlank(message = "Invited by is required")
    @Column(name = "invited_by", nullable = false, length = 100)
    private String invitedBy;

    @NotBlank(message = "Invitation token is required")
    @Column(name = "invitation_token", nullable = false, unique = true, length = 100)
    private String invitationToken;

    @Column(name = "verification_code", length = 10)
    private String verificationCode;

    @Column(name = "verification_code_expires_at")
    private LocalDateTime verificationCodeExpiresAt;

    @Builder.Default
    @Column(name = "is_email_verified", nullable = false)
    private boolean isEmailVerified = false;

    @Builder.Default
    @Column(nullable = false, length = 20)
    private String status = "PENDING"; // PENDING, ACCEPTED, EXPIRED, CANCELLED

    @NotNull(message = "Expiration time is required")
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public boolean isExpired() {
        return expiresAt != null && LocalDateTime.now().isAfter(expiresAt);
    }
}
