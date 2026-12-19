CREATE TABLE IF NOT EXISTS bank (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    last_seen_at TIMESTAMP,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_bank_source_poi UNIQUE (source, source_poi_id)
);

CREATE INDEX IF NOT EXISTS idx_bank_name ON bank(name);
CREATE INDEX IF NOT EXISTS idx_bank_location ON bank(lng, lat);

CREATE TABLE IF NOT EXISTS community (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    last_seen_at TIMESTAMP,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_community_source_poi UNIQUE (source, source_poi_id)
);

CREATE INDEX IF NOT EXISTS idx_community_name ON community(name);
CREATE INDEX IF NOT EXISTS idx_community_location ON community(lng, lat);
CREATE INDEX IF NOT EXISTS idx_community_price ON community(avg_price);
CREATE INDEX IF NOT EXISTS idx_community_year ON community(build_year);

CREATE TABLE IF NOT EXISTS property_project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_code VARCHAR(64) NOT NULL,
    project_name VARCHAR(255) NOT NULL,
    project_type VARCHAR(50),
    district VARCHAR(50),
    property_company VARCHAR(255),
    community_id BIGINT,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_property_project_code UNIQUE (project_code)
);

CREATE TABLE IF NOT EXISTS housing_listing (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    listing_code VARCHAR(100) NOT NULL,
    project_name VARCHAR(255),
    address VARCHAR(500),
    district VARCHAR(50),
    area DECIMAL(10,2),
    publish_date VARCHAR(20),
    agency VARCHAR(255),
    usage_type VARCHAR(50),
    community_id BIGINT,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_housing_listing_code UNIQUE (listing_code)
);

CREATE TABLE IF NOT EXISTS feedback (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    target_type TINYINT NOT NULL,
    target_id BIGINT,
    action_type TINYINT NOT NULL DEFAULT 1,
    content VARCHAR(2000) NOT NULL,
    lng DECIMAL(12,8),
    lat DECIMAL(12,8),
    status TINYINT NOT NULL DEFAULT 0,
    audit_note VARCHAR(500),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    audit_time TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_feedback_status ON feedback(status);

CREATE TABLE IF NOT EXISTS crawl_task (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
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
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    start_time TIMESTAMP,
    finish_time TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_crawl_task_status ON crawl_task(status);

CREATE TABLE IF NOT EXISTS query_hot (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lng DECIMAL(12,8) NOT NULL,
    lat DECIMAL(12,8) NOT NULL,
    target_type TINYINT NOT NULL DEFAULT 3,
    query_count INT NOT NULL DEFAULT 0,
    last_query_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_query_hot_grid UNIQUE (lng, lat, target_type)
);

CREATE TABLE IF NOT EXISTS data_update_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    data_type TINYINT NOT NULL,
    data_id BIGINT NOT NULL,
    operation_type VARCHAR(20) NOT NULL,
    source VARCHAR(100),
    change_summary VARCHAR(1000),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS bus_stop (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_id VARCHAR(100) NOT NULL,
    name VARCHAR(255) NOT NULL,
    district VARCHAR(50),
    location VARCHAR(500),
    source VARCHAR(100) NOT NULL DEFAULT '深圳市政府数据开放平台',
    source_dataset VARCHAR(50) NOT NULL DEFAULT '29200_00403681',
    fetched_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_bus_stop_source UNIQUE (source_dataset, source_id)
);

CREATE INDEX IF NOT EXISTS idx_bus_stop_name ON bus_stop(name);
CREATE INDEX IF NOT EXISTS idx_bus_stop_district ON bus_stop(district);

