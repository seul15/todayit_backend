ALTER TABLE course
    ADD COLUMN total_travel_minutes INT,
    ADD COLUMN estimated_total_minutes INT,
    ADD COLUMN time_estimate_version BIGINT,
    ADD COLUMN time_calculated_at TIMESTAMP,
    ADD COLUMN time_expires_at TIMESTAMP;

COMMENT ON COLUMN course.total_travel_minutes IS 'FE가 계산해 전달한 장소 간 이동시간 합계(분)';
COMMENT ON COLUMN course.estimated_total_minutes IS '체류시간 합계 + 장소 간 이동시간 합계(분, 미확인 시 NULL)';
COMMENT ON COLUMN course.time_estimate_version IS '저장된 이동시간 계산의 기준 편집 버전 (basedOnVersion)';
COMMENT ON COLUMN course.time_calculated_at IS '이동시간 계산 시각';
COMMENT ON COLUMN course.time_expires_at IS '이동시간 유효 만료 시각 (기본 계산 시각 + 24시간)';
