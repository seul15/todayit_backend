ALTER TABLE course
    ADD COLUMN confirmation_request_id UUID,
    ADD COLUMN confirmation_expires_at TIMESTAMP WITH TIME ZONE,
    ADD CONSTRAINT ck_course_confirmation_lease CHECK (
        (confirmation_request_id IS NULL) = (confirmation_expires_at IS NULL)
    );
