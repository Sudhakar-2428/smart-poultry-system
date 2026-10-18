package com.poultry.backend.service;

import com.poultry.backend.dto.SalesAllocationDTOs.AllocationRequest;
import com.poultry.backend.dto.SalesAllocationDTOs.AllocationResult;

public interface InventoryAllocationService {
    
    AllocationResult allocateChickens(AllocationRequest request);
    
    AllocationResult allocateRoosters(AllocationRequest request);
    
    AllocationResult allocateChicks(AllocationRequest request);
    
    AllocationResult allocateEggs(AllocationRequest request);
}
