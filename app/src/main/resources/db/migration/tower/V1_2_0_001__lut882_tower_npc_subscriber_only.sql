-- LUT-882: 구독자 전용 NPC(등불의 정령) — 모두에게 보이지만 대사는 구독자만 받는다.
-- 구독자가 아닌 사람(비로그인·방문객 포함)에게는 대체 대사를 대신 내려 준다. 기존 NPC 는 모두 FALSE 로 남는다.
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS subscriber_only BOOLEAN NOT NULL DEFAULT FALSE;
COMMENT ON COLUMN tower_npc.subscriber_only IS '구독자 전용 — 대사는 구독자만 받고 나머지는 대체 대사를 받는다 (LUT-882, 기본 FALSE)';

-- 대체 대사 목록 — 대사(tower_npc_line)와 같은 구조. 비어 있으면 서버 기본 문장을 쓴다.
CREATE TABLE IF NOT EXISTS tower_npc_locked_line (
    npc_id     BIGINT       NOT NULL REFERENCES tower_npc (id) ON DELETE CASCADE,
    line_order INTEGER      NOT NULL,
    text       VARCHAR(200) NOT NULL,
    text_en    VARCHAR(200) NOT NULL,
    text_ja    VARCHAR(200) NOT NULL,
    text_ar    VARCHAR(200) NOT NULL,
    PRIMARY KEY (npc_id, line_order)
);
COMMENT ON TABLE tower_npc_locked_line IS '레벨업 탑 구독자 전용 NPC 의 대체 대사 — 구독자가 아닌 사람에게 보여 준다 (LUT-882)';
