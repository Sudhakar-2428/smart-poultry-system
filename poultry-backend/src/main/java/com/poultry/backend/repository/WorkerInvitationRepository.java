package com.poultry.backend.repository;

import com.poultry.backend.entity.WorkerInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WorkerInvitationRepository extends JpaRepository<WorkerInvitation, Long> {

    Optional<WorkerInvitation> findByInvitationToken(String invitationToken);

    Optional<WorkerInvitation> findByEmailAndStatus(String email, String status);

    @Query("SELECT wi FROM WorkerInvitation wi WHERE wi.farm.id = :farmId AND wi.email = :email AND wi.status = 'PENDING'")
    Optional<WorkerInvitation> findPendingByFarmIdAndEmail(@Param("farmId") Long farmId, @Param("email") String email);

    @Query("SELECT wi FROM WorkerInvitation wi WHERE LOWER(wi.email) = LOWER(:email) AND wi.status = 'PENDING'")
    List<WorkerInvitation> findAllPendingByEmail(@Param("email") String email);

    @Query("SELECT wi FROM WorkerInvitation wi WHERE LOWER(wi.email) = LOWER(:email) AND wi.phoneNumber = :phone AND wi.status = 'PENDING'")
    List<WorkerInvitation> findPendingByEmailAndPhone(@Param("email") String email, @Param("phone") String phone);

    List<WorkerInvitation> findByFarmId(Long farmId);
}
