package com.poultry.backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "sale_approval_requests")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SaleApprovalRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Request code is required")
    @Column(name = "request_code", nullable = false, unique = true, length = 50)
    private String requestCode;

    @NotNull(message = "Farm is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "farm_id", nullable = false)
    private Farm farm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @Column(name = "customer_name", length = 150)
    private String customerName;

    @NotBlank(message = "Product type is required")
    @Column(name = "product_type", nullable = false, length = 50)
    private String productType; // CHICKEN, ROOSTER, CHICK, EGG

    @NotNull(message = "Department is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private SaleApprovalDepartment department;

    @NotNull(message = "Requested quantity is required")
    @Column(name = "requested_quantity", nullable = false)
    private Integer requestedQuantity;

    @NotNull(message = "Eligible quantity is required")
    @Column(name = "eligible_quantity", nullable = false)
    private Integer eligibleQuantity;

    @NotNull(message = "Protected quantity is required")
    @Column(name = "protected_quantity", nullable = false)
    private Integer protectedQuantity;

    @Column(columnDefinition = "TEXT")
    private String reason;

    @Column(name = "source_details", columnDefinition = "TEXT")
    private String sourceDetails;

    @Column(name = "items_json", columnDefinition = "TEXT")
    private String itemsJson;

    @Column(name = "item_id")
    private Long itemId;

    @Column(name = "item_code", length = 50)
    private String itemCode;

    @Column(name = "mother_hen_id")
    private Long motherHenId;

    @Column(name = "mother_hen_code", length = 50)
    private String motherHenCode;

    @Column(name = "requester_role", length = 50)
    private String requesterRole;

    @Column(name = "requested_by_email", length = 100)
    private String requestedByEmail;

    @Builder.Default
    @NotNull(message = "Status is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SaleApprovalStatus status = SaleApprovalStatus.PENDING;

    @NotBlank(message = "Requested by user is required")
    @Column(name = "requested_by", nullable = false, length = 100)
    private String requestedBy;

    @NotNull(message = "Requested at timestamp is required")
    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_by", length = 100)
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_reason", columnDefinition = "TEXT")
    private String decisionReason;

    @Column(name = "sales_order_id")
    private Long salesOrderId;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
