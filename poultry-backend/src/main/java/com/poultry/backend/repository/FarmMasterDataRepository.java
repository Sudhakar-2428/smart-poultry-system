package com.poultry.backend.repository;

import com.poultry.backend.entity.FarmMasterData;
import com.poultry.backend.entity.MasterDataCategory;
import com.poultry.backend.entity.MasterDataStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FarmMasterDataRepository extends JpaRepository<FarmMasterData, Long> {

    List<FarmMasterData> findByFarmId(Long farmId);

    List<FarmMasterData> findByFarmIdAndCategoryOrderBySortOrderAscNameAsc(Long farmId, MasterDataCategory category);

    List<FarmMasterData> findByFarmIdAndCategoryAndStatusOrderBySortOrderAscNameAsc(
            Long farmId, MasterDataCategory category, MasterDataStatus status
    );

    List<FarmMasterData> findByFarmIdAndStatusOrderByCategoryAscSortOrderAscNameAsc(
            Long farmId, MasterDataStatus status
    );

    Optional<FarmMasterData> findByFarmIdAndCategoryAndNameIgnoreCase(
            Long farmId, MasterDataCategory category, String name
    );

    boolean existsByFarmIdAndCategoryAndNameIgnoreCase(
            Long farmId, MasterDataCategory category, String name
    );

    boolean existsByFarmIdAndCategoryAndNameIgnoreCaseAndIdNot(
            Long farmId, MasterDataCategory category, String name, Long id
    );

    long countByFarmId(Long farmId);
}
