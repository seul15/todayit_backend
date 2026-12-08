ALTER TABLE place_collection_target
    DROP CONSTRAINT ck_place_collection_target_status,
    ADD CONSTRAINT ck_place_collection_target_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED', 'TERMINAL_FAILED'));

COMMENT ON COLUMN place_collection_target.status IS 'FAILED는 배치 재개 시 재시도하며 TERMINAL_FAILED는 실패로 보존한다.';

DROP INDEX ix_external_place_raw_ingestion_pending;
CREATE INDEX ix_external_place_raw_ingestion_pending
    ON external_place_raw (provider, external_place_raw_id)
    WHERE status = 'SUCCESS' AND ingestion_status IN ('PENDING', 'REGION_NOT_FOUND');

CREATE TABLE place_collection_list_page (
    job_instance_id BIGINT NOT NULL REFERENCES batch_job_instance (job_instance_id),
    scope_index INTEGER NOT NULL,
    requested_date DATE NOT NULL,
    request_cursor VARCHAR NOT NULL,
    next_cursor VARCHAR NOT NULL,
    total_count BIGINT NOT NULL,
    source_ids TEXT[] NOT NULL,
    covers_later_dates BOOLEAN NOT NULL,
    PRIMARY KEY (job_instance_id, scope_index, requested_date, request_cursor)
);

COMMENT ON TABLE place_collection_list_page IS '증분 목록의 커밋된 페이지와 다음 조회 위치';
