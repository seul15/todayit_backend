ALTER TABLE course ADD COLUMN version BIGINT NOT NULL DEFAULT 1;

COMMENT ON COLUMN course.version IS '코스 임시저장 편집 버전 (1부터 시작, 내용 변경 시 1씩 증가)';
