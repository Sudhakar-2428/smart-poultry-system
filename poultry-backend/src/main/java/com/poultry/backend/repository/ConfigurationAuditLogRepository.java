package com.poultry.backend.repository;

import com.poultry.backend.entity.ConfigurationAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConfigurationAuditLogRepository extends JpaRepository<ConfigurationAuditLog, Long> {

    List<ConfigurationAuditLog> findByFarmIdOrderByCreatedAtDesc(Long farmId);

    Page<ConfigurationAuditLog> findByFarmIdOrderByCreatedAtDesc(Long farmId, Pageable pageable);
}
