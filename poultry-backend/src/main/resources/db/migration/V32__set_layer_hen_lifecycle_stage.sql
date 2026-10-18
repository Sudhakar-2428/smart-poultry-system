-- Migration V32: Set layer hen CHK-000003 lifecycle stage to AVAILABLE_FOR_PAIRING so sellable inventory has exactly 4 hens
UPDATE chickens SET lifecycle_stage = 'AVAILABLE_FOR_PAIRING' WHERE id = 3;
