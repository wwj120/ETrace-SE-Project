CREATE TABLE sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    phone VARCHAR(20),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE service_zone (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    risk_level VARCHAR(20) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE time_slot_capacity (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    zone_id BIGINT NOT NULL,
    slot_date DATE NOT NULL,
    slot_code VARCHAR(20) NOT NULL,
    start_time VARCHAR(10) NOT NULL,
    end_time VARCHAR(10) NOT NULL,
    capacity INT NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_zone_date_slot UNIQUE (zone_id, slot_date, slot_code),
    CONSTRAINT fk_slot_zone FOREIGN KEY (zone_id) REFERENCES service_zone(id)
);

CREATE TABLE pickup_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(40) NOT NULL UNIQUE,
    resident_id BIGINT NOT NULL,
    zone_id BIGINT NOT NULL,
    slot_date DATE NOT NULL,
    slot_code VARCHAR(20) NOT NULL,
    address_text VARCHAR(255) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    batch_no VARCHAR(50),
    reject_reason_code VARCHAR(50),
    resident_confirmed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_order_resident FOREIGN KEY (resident_id) REFERENCES sys_user(id),
    CONSTRAINT fk_order_zone FOREIGN KEY (zone_id) REFERENCES service_zone(id)
);

CREATE INDEX idx_order_slot ON pickup_order (zone_id, slot_date, slot_code, status);
CREATE INDEX idx_order_resident ON pickup_order (resident_id);

CREATE TABLE order_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    CONSTRAINT chk_qty CHECK (quantity >= 1),
    CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES pickup_order(id),
    CONSTRAINT fk_item_category FOREIGN KEY (category_id) REFERENCES category(id)
);
CREATE INDEX idx_item_order ON order_item (order_id);

CREATE TABLE assignment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    collector_id BIGINT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assign_order FOREIGN KEY (order_id) REFERENCES pickup_order(id),
    CONSTRAINT fk_assign_collector FOREIGN KEY (collector_id) REFERENCES sys_user(id)
);
CREATE INDEX idx_assign_order ON assignment (order_id);
CREATE INDEX idx_assign_collector ON assignment (collector_id);

CREATE TABLE risk_acknowledgement (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE,
    method VARCHAR(30) NOT NULL,
    text_version VARCHAR(20) NOT NULL,
    acknowledged_by BIGINT NOT NULL,
    acknowledged_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ack_order FOREIGN KEY (order_id) REFERENCES pickup_order(id),
    CONSTRAINT fk_ack_user FOREIGN KEY (acknowledged_by) REFERENCES sys_user(id)
);

CREATE TABLE custody_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    from_status VARCHAR(30) NOT NULL,
    to_status VARCHAR(30) NOT NULL,
    actor_id BIGINT NOT NULL,
    evidence_ref VARCHAR(255),
    note VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_event_order FOREIGN KEY (order_id) REFERENCES pickup_order(id),
    CONSTRAINT fk_event_actor FOREIGN KEY (actor_id) REFERENCES sys_user(id)
);
CREATE INDEX idx_event_order_time ON custody_event (order_id, created_at);

CREATE TABLE certificate (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE,
    cert_no VARCHAR(50) NOT NULL UNIQUE,
    content_html CLOB NOT NULL,
    issued_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cert_order FOREIGN KEY (order_id) REFERENCES pickup_order(id)
);