ALTER TABLE member
    ADD COLUMN withdrawn_at TIMESTAMP WITH TIME ZONE;

COMMENT ON COLUMN member.withdrawn_at
    IS '회원 탈퇴 처리 시각';

ALTER TABLE member
DROP CONSTRAINT ck_member_local_password;

ALTER TABLE member
    ADD CONSTRAINT ck_member_local_password CHECK (
        (
            provider = 'LOCAL'
                AND (
                (withdrawn_at IS NULL AND password IS NOT NULL)
                    OR
                (withdrawn_at IS NOT NULL AND password IS NULL)
                )
            )
            OR
        (provider <> 'LOCAL' AND password IS NULL)
        );

ALTER TABLE member
    ADD CONSTRAINT ck_member_withdrawal_status CHECK (
        withdrawn_at IS NULL
            OR (
            is_active = FALSE
                AND email IS NULL
                AND password IS NULL
                AND provider_user_id IS NULL
            )
        );