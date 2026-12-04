-- LUT-904: 닉네임 옆 국기 — 유저가 직접 고른 국가와 "국기 표시" 여부.
--   * country_code: ISO 3166-1 alpha-2 대문자(NULL = 안 고름). 로그인 IP 국가(last_login_country_code)와 다르다 — 접속 위치는 국적으로 쓰지 않는다.
--   * show_country_flag: 기본 꺼짐. 켠 사람의 국가만 공개 응답(프로필·피드·랭킹·길드원·탑)에 나간다.
--   * 국가 없이 표시를 켤 수 없다 — 서비스(PUT /api/v1/mypage/country)가 막고 DB 도 마지막에 막는다.
ALTER TABLE users ADD COLUMN IF NOT EXISTS country_code VARCHAR(2);
ALTER TABLE users ADD COLUMN IF NOT EXISTS show_country_flag BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN users.country_code IS '유저가 고른 국가 (LUT-904, ISO 3166-1 alpha-2 대문자, NULL = 안 고름)';
COMMENT ON COLUMN users.show_country_flag IS '닉네임 옆 국기 표시 (LUT-904, 기본 꺼짐 — 켠 사람의 국가만 공개)';

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_country_code_format') THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_country_code_format CHECK (country_code IS NULL OR country_code ~ '^[A-Z]{2}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_country_flag_requires_code') THEN
        ALTER TABLE users
            ADD CONSTRAINT chk_users_country_flag_requires_code CHECK (NOT show_country_flag OR country_code IS NOT NULL);
    END IF;
END $$;
