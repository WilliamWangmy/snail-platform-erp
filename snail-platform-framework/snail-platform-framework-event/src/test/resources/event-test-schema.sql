DROP TABLE IF EXISTS outbox_delivery;
DROP TABLE IF EXISTS outbox_event;
DROP TABLE IF EXISTS event_inbox;

CREATE TABLE outbox_event (
    event_id VARCHAR(36) PRIMARY KEY,
    producer_module VARCHAR(64) NOT NULL,
    event_type VARCHAR(160) NOT NULL,
    event_version INT NOT NULL,
    aggregate_id VARCHAR(128) NOT NULL,
    scope VARCHAR(16) NOT NULL,
    tenant_id BIGINT,
    trace_id VARCHAR(64),
    locale VARCHAR(35),
    occurred_at TIMESTAMP(6) NOT NULL,
    payload CLOB NOT NULL,
    created_at TIMESTAMP(6) NOT NULL
);

CREATE TABLE outbox_delivery (
    delivery_seq BIGINT NOT NULL AUTO_INCREMENT,
    event_id VARCHAR(36) NOT NULL,
    consumer_name VARCHAR(128) NOT NULL,
    aggregate_id VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL,
    attempt_count INT NOT NULL,
    next_attempt_at TIMESTAMP(6) NOT NULL,
    lease_owner VARCHAR(128),
    lease_until TIMESTAMP(6),
    last_error VARCHAR(1024),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6),
    PRIMARY KEY (event_id, consumer_name),
    UNIQUE (delivery_seq)
);

CREATE TABLE event_inbox (
    consumer_name VARCHAR(128) NOT NULL,
    event_id VARCHAR(36) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (consumer_name, event_id)
);
