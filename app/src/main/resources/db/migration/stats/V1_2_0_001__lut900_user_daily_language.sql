-- LUT-900: 유저 일별 요청 언어 — 4개 밖 언어 수요 측정.
-- 언어 = 유효한 X-Content-Language(기기·브라우저 언어, LUT-895)를 정규화한 값(es·pt·zh-TW …), 없으면 화면 언어(ko·en·ja·ar).
-- Redis active:lang:{KST날짜}:{언어} 집합을 매일 00:20 KST 활동 flush 와 함께 옮긴다. 하루에 언어가 둘일 수 있어 유니크에 language 를 넣는다.
CREATE TABLE IF NOT EXISTS user_daily_language (
    id            BIGSERIAL   PRIMARY KEY,
    user_id       VARCHAR(36) NOT NULL,
    activity_date DATE        NOT NULL,
    language      VARCHAR(10) NOT NULL,
    created_at    TIMESTAMP   NOT NULL DEFAULT now(),
    CONSTRAINT uk_user_daily_language UNIQUE (user_id, activity_date, language)
);
CREATE INDEX IF NOT EXISTS idx_user_daily_language_date ON user_daily_language (activity_date);

COMMENT ON TABLE  user_daily_language               IS '유저 일별 요청 언어 — 그날(KST) 그 언어로 인증된 API 요청을 1건 이상 보낸 유저 (LUT-900)';
COMMENT ON COLUMN user_daily_language.user_id       IS '사용자 ID';
COMMENT ON COLUMN user_daily_language.activity_date IS '활동 날짜 (KST)';
COMMENT ON COLUMN user_daily_language.language      IS '요청 언어 — X-Content-Language 정규화 값, 없으면 화면 언어';
COMMENT ON COLUMN user_daily_language.created_at    IS '생성 일시';
