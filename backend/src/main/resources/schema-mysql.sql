SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS bank (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    name VARCHAR(255) NOT NULL,
    address VARCHAR(500) NOT NULL,
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    phone VARCHAR(100),
    open_time VARCHAR(255),
    service_type VARCHAR(100),
    source VARCHAR(100) NOT NULL DEFAULT '高德POI',
    source_poi_id VARCHAR(100),
    last_seen_at DATETIME,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_bank_source_poi (source, source_poi_id),
    KEY idx_bank_name (name),
    KEY idx_bank_location (lng, lat),
    KEY idx_bank_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS community (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    name VARCHAR(255) NOT NULL,
    address VARCHAR(500) NOT NULL,
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    build_year INT,
    build_year_source VARCHAR(100),
    avg_price INT,
    rent_unit_price DECIMAL(10,2),
    rent_low_density DECIMAL(10,2),
    rent_multi_storey DECIMAL(10,2),
    rent_high_rise DECIMAL(10,2),
    district VARCHAR(50),
    district_source VARCHAR(100),
    street VARCHAR(50),
    property_company VARCHAR(255),
    listing_count INT DEFAULT 0,
    source VARCHAR(100) NOT NULL DEFAULT '高德POI',
    source_poi_id VARCHAR(100),
    last_seen_at DATETIME,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_community_source_poi (source, source_poi_id),
    KEY idx_community_name (name),
    KEY idx_community_location (lng, lat),
    KEY idx_community_price (avg_price),
    KEY idx_community_year (build_year),
    KEY idx_community_city (city),
    KEY idx_community_city_district (city, district)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS property_project (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    project_code VARCHAR(64) NOT NULL,
    project_name VARCHAR(255) NOT NULL,
    project_type VARCHAR(50),
    district VARCHAR(50),
    property_company VARCHAR(255),
    community_id BIGINT,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_property_project_code (project_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS housing_listing (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    listing_code VARCHAR(100) NOT NULL,
    project_name VARCHAR(255),
    address VARCHAR(500),
    district VARCHAR(50),
    area DECIMAL(10,2),
    publish_date VARCHAR(20),
    agency VARCHAR(255),
    usage_type VARCHAR(50),
    community_id BIGINT,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_housing_listing_code (listing_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS feedback (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    target_type TINYINT NOT NULL,
    target_id BIGINT,
    action_type TINYINT NOT NULL DEFAULT 1,
    content VARCHAR(2000) NOT NULL,
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    status TINYINT NOT NULL DEFAULT 0,
    audit_note VARCHAR(500),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    audit_time DATETIME,
    KEY idx_feedback_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS crawl_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    center_lng DECIMAL(12,8),
    center_lat DECIMAL(12,8),
    radius INT NOT NULL DEFAULT 1000,
    keyword VARCHAR(100),
    task_type TINYINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0,
    trigger_type TINYINT NOT NULL DEFAULT 1,
    feedback_id BIGINT,
    requested_count INT NOT NULL DEFAULT 0,
    inserted_count INT NOT NULL DEFAULT 0,
    updated_count INT NOT NULL DEFAULT 0,
    error_message VARCHAR(1000),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    start_time DATETIME,
    finish_time DATETIME,
    KEY idx_crawl_task_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS query_hot (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    lng DECIMAL(12,8) NOT NULL,
    lat DECIMAL(12,8) NOT NULL,
    target_type TINYINT NOT NULL DEFAULT 3,
    query_count INT NOT NULL DEFAULT 0,
    last_query_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_query_hot_grid (lng, lat, target_type),
    KEY idx_query_hot_target (target_type, query_count)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS data_update_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    data_type TINYINT NOT NULL,
    data_id BIGINT NOT NULL,
    operation_type VARCHAR(20) NOT NULL,
    source VARCHAR(100),
    change_summary VARCHAR(1000),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_update_log_data (data_type, data_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS bus_stop (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    location VARCHAR(500),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    source VARCHAR(100) NOT NULL DEFAULT '深圳市政府数据开放平台',
    source_dataset VARCHAR(50) NOT NULL DEFAULT '29200_00403681',
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_bus_stop_source (source_dataset, source_id),
    KEY idx_bus_stop_name (name),
    KEY idx_bus_stop_district (district),
    KEY idx_bus_stop_city (city),
    KEY idx_bus_stop_city_district (city, district)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS district_property_community (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    district VARCHAR(50),
    project_name VARCHAR(255) NOT NULL,
    property_company VARCHAR(255),
    street VARCHAR(50),
    community_name VARCHAR(50),
    batch_no VARCHAR(50),
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_dpc_source (source_dataset, source_id),
    KEY idx_dpc_name (project_name),
    KEY idx_dpc_district (district)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS village_rent_reference (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    street VARCHAR(50),
    address VARCHAR(500),
    low_price DECIMAL(10,2),
    one_price DECIMAL(10,2),
    two_price DECIMAL(10,2),
    three_price DECIMAL(10,2),
    geom LONGTEXT,
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_village_source (source_dataset, source_id),
    KEY idx_village_name (name),
    KEY idx_village_district (district),
    KEY idx_village_rent_reference_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS industrial_park_rent_reference (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    street VARCHAR(50),
    community_name VARCHAR(50),
    address VARCHAR(500),
    wl_price DECIMAL(10,2),
    cf_price DECIMAL(10,2),
    yf_price DECIMAL(10,2),
    geom LONGTEXT,
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_industrial_source (source_dataset, source_id),
    KEY idx_industrial_name (name),
    KEY idx_industrial_district (district),
    KEY idx_industrial_park_rent_reference_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS presale_project (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    project_name VARCHAR(255),
    district VARCHAR(50),
    site_address VARCHAR(500),
    issue_organ VARCHAR(255),
    issue_date VARCHAR(50),
    pass_date VARCHAR(50),
    purpose VARCHAR(100),
    building_names VARCHAR(255),
    house_suites INT,
    presell_area DECIMAL(14,2),
    developer VARCHAR(255),
    pre_sale_no VARCHAR(100),
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_presale_source (source_dataset, source_id),
    KEY idx_presale_name (project_name),
    KEY idx_presale_district (district),
    KEY idx_presale_project_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS medical_institution (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    institution_code VARCHAR(100),
    service_status VARCHAR(50),
    agreement_status VARCHAR(50),
    chronic_status VARCHAR(50),
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_medical_source (source_dataset, source_id),
    KEY idx_medical_name (name),
    KEY idx_medical_district (district)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS housing_transaction_daily (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    stat_date VARCHAR(30),
    district VARCHAR(50),
    category VARCHAR(100),
    area_type VARCHAR(50),
    transaction_area DECIMAL(14,2),
    transaction_count INT,
    supply_area DECIMAL(14,2),
    supply_count INT,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_transaction_source (source_dataset, source_id),
    KEY idx_transaction_date (stat_date),
    KEY idx_transaction_district (district),
    KEY idx_housing_transaction_daily_city (city),
    KEY idx_tx_source_date_district (source_dataset, stat_date, district),
    KEY idx_tx_source_category (source_dataset, category),
    KEY idx_tx_source_area (source_dataset, area_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS reference_price_api (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    project_name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    street VARCHAR(50),
    price INT,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_reference_api_source (source_dataset, source_id),
    KEY idx_reference_api_name (project_name),
    KEY idx_reference_api_district (district),
    KEY idx_reference_price_api_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS parking_lot (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    street VARCHAR(50),
    address VARCHAR(500),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    price DECIMAL(10,2),
    price_unit VARCHAR(50),
    price_desc VARCHAR(500),
    spaces INT,
    area DECIMAL(14,2),
    status VARCHAR(50),
    phone VARCHAR(100),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_parking_source (source_dataset, source_id),
    KEY idx_parking_name (name),
    KEY idx_parking_district (district),
    KEY idx_parking_lot_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS community_health_station (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    street VARCHAR(50),
    address VARCHAR(500),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    phone VARCHAR(100),
    service_time VARCHAR(255),
    service_scope VARCHAR(255),
    status VARCHAR(50),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_health_source (source_dataset, source_id),
    KEY idx_health_name (name),
    KEY idx_health_district (district),
    KEY idx_community_health_station_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS kindergarten (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    address VARCHAR(500),
    street VARCHAR(50),
    level VARCHAR(50),
    nature VARCHAR(100),
    phone VARCHAR(100),
    classes INT,
    students INT,
    teachers INT,
    service_time VARCHAR(255),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_kindergarten_source (source_dataset, source_id),
    KEY idx_kindergarten_name (name),
    KEY idx_kindergarten_district (district),
    KEY idx_kindergarten_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS housing_project (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    address VARCHAR(500),
    street VARCHAR(50),
    target_group VARCHAR(255),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_housing_project_source (source_dataset, source_id),
    KEY idx_housing_project_name (name),
    KEY idx_housing_project_district (district),
    KEY idx_housing_project_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS property_service_evaluation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(64) NOT NULL,
    company_name VARCHAR(255) NOT NULL,
    company_code VARCHAR(100),
    rank_no VARCHAR(100),
    level VARCHAR(50),
    total_score DECIMAL(8,2),
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_property_eval_source (source_dataset, source_id),
    KEY idx_property_eval_name (company_name),
    KEY idx_property_service_evaluation_city (city),
    KEY idx_property_eval_score (total_score)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS school (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    address VARCHAR(500),
    street VARCHAR(50),
    school_type VARCHAR(100),
    nature VARCHAR(50),
    phone VARCHAR(100),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_school_source (source_dataset, source_id),
    KEY idx_school_name (name),
    KEY idx_school_district (district),
    KEY idx_school_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS district_medical_institution (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    address VARCHAR(500),
    institution_type VARCHAR(100),
    level VARCHAR(50),
    phone VARCHAR(100),
    owner VARCHAR(255),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_district_medical_source (source_dataset, source_id),
    KEY idx_district_medical_name (name),
    KEY idx_district_medical_district (district),
    KEY idx_district_medical_institution_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS bank_reference (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    city VARCHAR(50) NOT NULL DEFAULT '深圳',
    source_dataset VARCHAR(50) NOT NULL,
    source_id VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    address VARCHAR(500),
    business_scope VARCHAR(1000),
    industry_code VARCHAR(50),
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    geocode_status VARCHAR(20),
    geocoded_at DATETIME,
    fetched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uq_bank_reference_source (source_dataset, source_id),
    KEY idx_bank_reference_name (name),
    KEY idx_bank_reference_district (district),
    KEY idx_bank_reference_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

