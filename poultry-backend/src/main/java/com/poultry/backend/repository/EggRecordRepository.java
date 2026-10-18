package com.poultry.backend.repository;

import com.poultry.backend.entity.EggRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

@Repository
public interface EggRecordRepository extends JpaRepository<EggRecord, Long>, JpaSpecificationExecutor<EggRecord> {

    Optional<EggRecord> findByHenIdAndRecordDate(Long henId, LocalDate recordDate);

    Optional<EggRecord> findTopByHenIdOrderByRecordDateDesc(Long henId);

    @Query("SELECT COALESCE(SUM(r.numberOfEggs), 0) FROM EggRecord r")
    long sumTotalEggsProduced();

    @Query("SELECT COALESCE(SUM(r.damagedEggs), 0) FROM EggRecord r")
    long sumTotalDamagedEggs();

    @Query("SELECT COALESCE(SUM(r.numberOfEggs), 0) FROM EggRecord r WHERE r.recordDate >= :start AND r.recordDate <= :end")
    long sumTotalEggsProducedInRange(@Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("SELECT COALESCE(SUM(r.damagedEggs), 0) FROM EggRecord r WHERE r.recordDate >= :start AND r.recordDate <= :end")
    long sumDamagedEggsInRange(@Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("SELECT COALESCE(SUM(r.numberOfEggs), 0) FROM EggRecord r WHERE r.hen.id = :henId")
    long sumTotalEggsByHenId(@Param("henId") Long henId);

    @Query("SELECT COALESCE(SUM(r.damagedEggs), 0) FROM EggRecord r WHERE r.hen.id = :henId")
    long sumDamagedEggsByHenId(@Param("henId") Long henId);

    @Query("SELECT COALESCE(SUM(r.numberOfEggs), 0) FROM EggRecord r WHERE r.hen.id = :henId AND r.recordDate >= :startDate")
    long sumEggsByHenIdAndStartDate(@Param("henId") Long henId, @Param("startDate") LocalDate startDate);

    java.util.List<EggRecord> findByHenId(Long henId);
}

