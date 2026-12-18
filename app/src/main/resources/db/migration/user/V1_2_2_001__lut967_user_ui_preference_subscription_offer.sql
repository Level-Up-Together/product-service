-- LUT-967: 레벨업 구독 권유의 계정 기준 기록 3개 — "나중에" 를 누른 횟수 · 구독 화면에 마지막으로 자동 이동한 시각(UTC) ·
-- 이미 권유한 레벨 목록(쉼표 구분, 비면 없음). 기기에만 두면 재설치·다른 기기에서 다시 권유한다.
-- 권유를 띄울지는 웹이 판정하고, 서버는 저장하고 돌려주기만 한다.
-- 횟수는 기본값 0, 나머지는 NULL 허용 — 롤링 배포 중 옛 코드가 넣는 행도 그대로 들어간다.
ALTER TABLE user_ui_preference
    ADD COLUMN IF NOT EXISTS subscription_offer_dismiss_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS subscription_offer_last_auto_at  TIMESTAMP,
    ADD COLUMN IF NOT EXISTS subscription_offer_shown_levels  VARCHAR(2000);
COMMENT ON COLUMN user_ui_preference.subscription_offer_dismiss_count IS '레벨업 구독 권유 — 구독 화면의 ''나중에'' 를 누른 횟수 (LUT-967, 기본 0)';
COMMENT ON COLUMN user_ui_preference.subscription_offer_last_auto_at IS '레벨업 구독 권유 — 구독 화면에 마지막으로 자동 이동한 시각 (UTC, 없으면 NULL — LUT-967)';
COMMENT ON COLUMN user_ui_preference.subscription_offer_shown_levels IS '레벨업 구독 권유 — 이미 권유한 레벨 목록 (쉼표 구분 오름차순, 비면 없음 — LUT-967)';
