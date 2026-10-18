package com.poultry.backend.service.impl;

import com.poultry.backend.dto.SalesAllocationDTOs.AllocatedItem;
import com.poultry.backend.dto.SalesAllocationDTOs.AllocationRequest;
import com.poultry.backend.dto.SalesAllocationDTOs.AllocationResult;
import com.poultry.backend.entity.*;
import com.poultry.backend.repository.ChickenRepository;
import com.poultry.backend.repository.EggBatchRepository;
import com.poultry.backend.repository.EggRecordRepository;
import com.poultry.backend.service.InventoryAllocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryAllocationServiceImpl implements InventoryAllocationService {

    private final ChickenRepository chickenRepository;
    private final EggBatchRepository eggBatchRepository;
    private final EggRecordRepository eggRecordRepository;

    @Override
    @Transactional(readOnly = true)
    public AllocationResult allocateChickens(AllocationRequest request) {
        return allocateBirds(request, ChickenCategory.LAYER);
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationResult allocateRoosters(AllocationRequest request) {
        return allocateBirds(request, ChickenCategory.ROOSTER);
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationResult allocateChicks(AllocationRequest request) {
        return allocateBirds(request, ChickenCategory.CHICK);
    }

    private AllocationResult allocateBirds(AllocationRequest request, ChickenCategory category) {
        log.info("Allocating {} birds. Quantity: {}", category, request.getQuantity());

        // Find all active birds of this category
        List<Chicken> allActiveBirds = chickenRepository.findAll().stream()
                .filter(c -> c.getStatus() == ChickenStatus.ACTIVE)
                .filter(c -> {
                    if (category == ChickenCategory.LAYER) {
                        return c.getCategory() == ChickenCategory.LAYER || c.getCategory() == ChickenCategory.COUNTRY_CHICKEN || c.getCategory() == ChickenCategory.BROILER;
                    }
                    return c.getCategory() == category;
                })
                .collect(Collectors.toList());

        // Apply filters
        if (request.getBreed() != null && !request.getBreed().isBlank()) {
            allActiveBirds = allActiveBirds.stream()
                    .filter(c -> request.getBreed().equalsIgnoreCase(c.getBreed().name()))
                    .collect(Collectors.toList());
        }

        if (request.getTargetWeight() != null && request.getWeightTolerance() != null) {
            double minW = request.getTargetWeight() - request.getWeightTolerance();
            double maxW = request.getTargetWeight() + request.getWeightTolerance();
            allActiveBirds = allActiveBirds.stream()
                    .filter(c -> c.getWeight() != null && c.getWeight() >= minW && c.getWeight() <= maxW)
                    .collect(Collectors.toList());
        }

        List<AllocatedItem> matchedItems = new ArrayList<>();
        List<AllocatedItem> protectedItems = new ArrayList<>();

        for (Chicken bird : allActiveBirds) {
            if (bird.getSaleEligibility() == SaleEligibility.SOLD || bird.getSaleEligibility() == SaleEligibility.RESERVED) {
                continue;
            }

            AllocatedItem item = AllocatedItem.builder()
                    .referenceId(bird.getId())
                    .itemType(ItemType.CHICKEN)
                    .quantity(1)
                    .weight(bird.getWeight())
                    .code(bird.getChickenCode())
                    .build();

            if (bird.getSaleEligibility() == null || bird.getSaleEligibility() == SaleEligibility.AVAILABLE_FOR_SALE) {
                if (matchedItems.size() < request.getQuantity()) {
                    matchedItems.add(item);
                }
            } else if (bird.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || bird.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED) {
                if (matchedItems.size() + protectedItems.size() < request.getQuantity()) {
                    protectedItems.add(item);
                }
            }

            if (matchedItems.size() + protectedItems.size() >= request.getQuantity()) {
                break; // Met quantity needs (some might require approval)
            }
        }

        return AllocationResult.builder()
                .productType(category.name())
                .requestedQuantity(request.getQuantity())
                .matchedQuantity(matchedItems.size())
                .approvalRequiredQuantity(protectedItems.size())
                .isFullyAllocated((matchedItems.size() + protectedItems.size()) == request.getQuantity())
                .items(matchedItems)
                .protectedItems(protectedItems)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationResult allocateEggs(AllocationRequest request) {
        log.info("Allocating {} eggs.", request.getQuantity());

        List<EggBatch> availableBatches = eggBatchRepository.findAll().stream()
                .filter(b -> b.getStatus() == EggBatchStatus.ACTIVE)
                .filter(b -> b.getGoodEggs() > b.getSelectedForSale() + b.getSelectedForHatching() + b.getSelectedForHomeUse())
                .sorted(Comparator.comparing(EggBatch::getBatchDate)) // Oldest first
                .collect(Collectors.toList());

        List<AllocatedItem> matchedItems = new ArrayList<>();
        List<AllocatedItem> protectedItems = new ArrayList<>();
        
        int remainingNeeded = request.getQuantity();

        for (EggBatch batch : availableBatches) {
            if (remainingNeeded <= 0) break;
            if (batch.getSaleEligibility() == SaleEligibility.SOLD || batch.getSaleEligibility() == SaleEligibility.RESERVED) {
                continue;
            }

            int availableInBatch = batch.getGoodEggs() - (batch.getSelectedForSale() + batch.getSelectedForHatching() + batch.getSelectedForHomeUse());
            int allocateCount = Math.min(availableInBatch, remainingNeeded);

            AllocatedItem item = AllocatedItem.builder()
                    .referenceId(batch.getId())
                    .itemType(ItemType.EGG_BATCH)
                    .quantity(allocateCount)
                    .weight(null)
                    .code(batch.getBatchCode())
                    .build();

            if (batch.getSaleEligibility() == null || batch.getSaleEligibility() == SaleEligibility.AVAILABLE_FOR_SALE) {
                matchedItems.add(item);
            } else if (batch.getSaleEligibility() == SaleEligibility.NOT_FOR_SALE || batch.getSaleEligibility() == SaleEligibility.APPROVAL_REQUIRED) {
                protectedItems.add(item);
            }

            remainingNeeded -= allocateCount;
        }

        // If batch eggs didn't fulfill requirement, allocate from daily egg collection records
        if (remainingNeeded > 0) {
            List<EggRecord> eggRecords = eggRecordRepository.findAll().stream()
                    .filter(r -> (r.getNumberOfEggs() != null ? r.getNumberOfEggs() : 0) > (r.getDamagedEggs() != null ? r.getDamagedEggs() : 0))
                    .sorted(Comparator.comparing(EggRecord::getRecordDate))
                    .collect(Collectors.toList());

            for (EggRecord rec : eggRecords) {
                if (remainingNeeded <= 0) break;
                int usable = Math.max(0, (rec.getNumberOfEggs() != null ? rec.getNumberOfEggs() : 0) - (rec.getDamagedEggs() != null ? rec.getDamagedEggs() : 0));
                if (usable <= 0) continue;

                int alloc = Math.min(usable, remainingNeeded);
                String sourceCode = rec.getHen() != null ? "Hen " + rec.getHen().getChickenCode() : "Collection #" + rec.getId();

                matchedItems.add(AllocatedItem.builder()
                        .referenceId(rec.getId())
                        .itemType(ItemType.EGG_BATCH)
                        .quantity(alloc)
                        .weight(null)
                        .code(sourceCode)
                        .build());

                remainingNeeded -= alloc;
            }
        }

        int totalMatched = matchedItems.stream().mapToInt(AllocatedItem::getQuantity).sum();
        int totalProtected = protectedItems.stream().mapToInt(AllocatedItem::getQuantity).sum();

        return AllocationResult.builder()
                .productType("EGG")
                .requestedQuantity(request.getQuantity())
                .matchedQuantity(totalMatched)
                .approvalRequiredQuantity(totalProtected)
                .isFullyAllocated((totalMatched + totalProtected) == request.getQuantity())
                .items(matchedItems)
                .protectedItems(protectedItems)
                .build();
    }
}
