-- LUT-918: 중국어(간체)를 5번째 기본 언어로 추가 — 다국어 칸(*_ja) 옆에 *_zh 칸을 둔다.
-- 기존 4개 언어 칸과 달리 NULL 허용이다 — 중국어는 선택 값이고(구 어드민은 보내지 않는다) 비면 화면이 다른 언어로 대신한다.
-- 값은 채우지 않는다(LUT-922 가 채운다).
ALTER TABLE tower_floor ADD COLUMN IF NOT EXISTS name_zh VARCHAR(100);
COMMENT ON COLUMN tower_floor.name_zh IS '층 이름 (중국어 간체, LUT-918 — 선택)';

ALTER TABLE tower_floor_guide ADD COLUMN IF NOT EXISTS mission_button_label_zh VARCHAR(30);
ALTER TABLE tower_floor_guide_line ADD COLUMN IF NOT EXISTS text_zh VARCHAR(200);

ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS name_zh VARCHAR(30);
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS status_text_zh VARCHAR(30);
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS card_link_label_zh VARCHAR(30);
COMMENT ON COLUMN tower_npc.name_zh IS 'NPC 이름 (중국어 간체, LUT-918 — 선택)';

ALTER TABLE tower_npc_line ADD COLUMN IF NOT EXISTS text_zh VARCHAR(200);
ALTER TABLE tower_npc_locked_line ADD COLUMN IF NOT EXISTS text_zh VARCHAR(200);

ALTER TABLE tower_npc_form ADD COLUMN IF NOT EXISTS placeholder_zh VARCHAR(100);
ALTER TABLE tower_npc_form ADD COLUMN IF NOT EXISTS submit_label_zh VARCHAR(30);
ALTER TABLE tower_npc_form ADD COLUMN IF NOT EXISTS consent_text_zh VARCHAR(200);
