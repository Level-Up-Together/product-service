-- LUT-893: 자동 번역 — 사용자 글(피드·댓글·길드 글)에 번역문을 기본으로 보여 줄지(기본 켬). 기기 사이에 같은 값을 쓴다.
-- 서버는 이 값과 상관없이 응답에 translation 을 싣는다(화면의 기본 표시만 바뀐다).
ALTER TABLE user_ui_preference
    ADD COLUMN IF NOT EXISTS auto_translate BOOLEAN NOT NULL DEFAULT TRUE;
COMMENT ON COLUMN user_ui_preference.auto_translate IS '자동 번역 — 사용자 글의 번역문을 기본으로 보여 줄지 (LUT-893, 기본 켬)';
