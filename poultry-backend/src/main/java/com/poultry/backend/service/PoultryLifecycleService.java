package com.poultry.backend.service;

import com.poultry.backend.entity.Chicken;
import com.poultry.backend.entity.HenLifecycleStage;

import java.util.List;

public interface PoultryLifecycleService {

    /**
     * Authoritatively derives the hen's mutually exclusive lifecycle stage from operational facts.
     */
    HenLifecycleStage deriveLifecycleStage(Chicken hen);

    /**
     * Synchronizes and persists the hen's current lifecycle stage and repairs stale operational flags.
     */
    HenLifecycleStage syncHenLifecycleStage(Long henId);

    /**
     * Synchronizes all active hens in the database on startup or on demand.
     */
    void syncAllHensLifecycleStage();

    /**
     * Checks if a hen is currently eligible for pairing (base point).
     */
    boolean isHenEligibleForPairing(Long henId);

    /**
     * Retrieves all hens strictly eligible for pairing (base point).
     */
    List<Chicken> getHensEligibleForPairing();
}
