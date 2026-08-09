CREATE TABLE IF NOT EXISTS egg_production_predictions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    prediction_date DATE NOT NULL,
    predicted_eggs_today INT NOT NULL,
    today_confidence DOUBLE NOT NULL,
    predicted_eggs_week INT NOT NULL,
    week_confidence DOUBLE NOT NULL,
    predicted_eggs_month INT NOT NULL,
    month_confidence DOUBLE NOT NULL,
    estimated_monthly_production INT NOT NULL,
    production_trend VARCHAR(50) NOT NULL,
    collection_efficiency DOUBLE NOT NULL,
    best_breed VARCHAR(100),
    best_hen_code VARCHAR(50),
    best_worker_email VARCHAR(100),
    consistency_score DOUBLE NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
