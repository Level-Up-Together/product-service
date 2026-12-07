-- LUT-877: 나의 미션의 길드별 묶음 접힘 상태 — 접어 둔 길드 ID 목록(쉼표 구분, 비면 모두 펼침). 기기 사이에 같은 상태를 유지한다.
ALTER TABLE user_ui_preference
    ADD COLUMN IF NOT EXISTS mission_collapsed_guild_ids VARCHAR(1000);
COMMENT ON COLUMN user_ui_preference.mission_collapsed_guild_ids IS '나의 미션에서 접어 둔 길드 묶음의 길드 ID (쉼표 구분, 비면 모두 펼침 — LUT-877)';
