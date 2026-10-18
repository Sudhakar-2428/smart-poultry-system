package com.poultry.backend.repository;

import com.poultry.backend.entity.SaleApprovalRequest;
import com.poultry.backend.entity.SaleApprovalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SaleApprovalRequestRepository extends JpaRepository<SaleApprovalRequest, Long> {

    List<SaleApprovalRequest> findByFarmIdOrderByRequestedAtDesc(Long farmId);

    List<SaleApprovalRequest> findByFarmIdAndStatusOrderByRequestedAtDesc(Long farmId, SaleApprovalStatus status);

    Optional<SaleApprovalRequest> findByRequestCode(String requestCode);

    Optional<SaleApprovalRequest> findByFarmIdAndRequestCode(Long farmId, String requestCode);

    boolean existsByFarmIdAndItemCodeAndStatus(Long farmId, String itemCode, SaleApprovalStatus status);

    boolean existsByFarmIdAndItemIdAndStatus(Long farmId, Long itemId, SaleApprovalStatus status);

    List<SaleApprovalRequest> findByFarmIdAndItemCode(Long farmId, String itemCode);

    long countByFarmIdAndStatus(Long farmId, SaleApprovalStatus status);
}
