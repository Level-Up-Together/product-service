-- LUT-879: NPC 산책 2단계 — NPC 마다 산책 설정(기본 꺼짐)과 걷는 동안의 그림(스프라이트 시트)을 둔다.
-- 기존 NPC 는 산책 꺼짐·걷는 그림 없음으로 남는다. 지금의 움직이는 그림(motion_*, LUT-864)은 서 있을 때(idle) 그림으로 그대로 쓴다.

-- 산책 설정 — walk_enabled 만 NOT NULL, 나머지는 저장한 적 없으면 NULL(읽을 때 기본값: RADIUS·90·30·4~10초·LEFT).
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_range_type VARCHAR(10);
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_radius INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_mask_url VARCHAR(500);
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_speed INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_rest_min_seconds INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_rest_max_seconds INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_art_facing VARCHAR(10);
COMMENT ON COLUMN tower_npc.walk_enabled IS '산책 켬 — 켠 NPC 만 걷는다 (LUT-879, 기본 FALSE)';
COMMENT ON COLUMN tower_npc.walk_range_type IS '산책 범위: RADIUS(집 위치 반경) / MASK(칠한 영역 마스크). NULL = RADIUS';
COMMENT ON COLUMN tower_npc.walk_radius IS '집 위치(NPC 자리) 반경 (배경 원본 px 20~400, NULL = 90)';
COMMENT ON COLUMN tower_npc.walk_mask_url IS '범위가 MASK 일 때 돌아다닐 영역 마스크 PNG URL (배경과 같은 비율)';
COMMENT ON COLUMN tower_npc.walk_speed IS '걷는 속도 (배경 px/초 5~150, NULL = 30)';
COMMENT ON COLUMN tower_npc.walk_rest_min_seconds IS '한 번 걷고 쉬는 시간 최소 (초 0~60, NULL = 4)';
COMMENT ON COLUMN tower_npc.walk_rest_max_seconds IS '한 번 걷고 쉬는 시간 최대 (초 1~120, NULL = 10)';
COMMENT ON COLUMN tower_npc.walk_art_facing IS '설정한 그림(뒤집기 반영 후)이 보는 쪽: LEFT / RIGHT. NULL = LEFT';

-- 걷는 동안의 그림 — motion_*(V1_1_9_002)와 같은 모양. 없으면 모두 NULL 이고 웹은 서 있는 그림으로 걷는다.
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_sheet_url VARCHAR(500);
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_frames JSONB;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_foot_x INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_foot_y INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_content_top INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_height INTEGER;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_flip BOOLEAN;
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_play_mode VARCHAR(12);
ALTER TABLE tower_npc ADD COLUMN IF NOT EXISTS walk_motion_interval_seconds INTEGER;
COMMENT ON COLUMN tower_npc.walk_motion_sheet_url IS '걷는 그림 시트 URL (NULL = 서 있는 그림 motion_* 으로 걷는다)';
COMMENT ON COLUMN tower_npc.walk_motion_frames IS '재생 순서대로 시트 안 칸 자리·한 장 시간 [{x,y,w,h,duration_ms}] (1~120장)';
COMMENT ON COLUMN tower_npc.walk_motion_foot_x IS '칸 안 발 가운데 x (px, 모든 장 공통)';
COMMENT ON COLUMN tower_npc.walk_motion_foot_y IS '칸 안 발(그림 맨 아래 줄) y (px)';
COMMENT ON COLUMN tower_npc.walk_motion_content_top IS '칸 안 그림 맨 위 y (px, 모든 장 중 가장 높은 곳)';
COMMENT ON COLUMN tower_npc.walk_motion_height IS '화면 그림 키 (아바타 좌표 px 24~200)';
COMMENT ON COLUMN tower_npc.walk_motion_flip IS '좌우 뒤집기';
COMMENT ON COLUMN tower_npc.walk_motion_play_mode IS 'LOOP / OCCASIONAL — motion_* 과 같은 모양으로 저장만 한다(걷는 동안은 웹이 계속 재생)';
COMMENT ON COLUMN tower_npc.walk_motion_interval_seconds IS 'OCCASIONAL 쉬는 시간(초, 1~60) — 저장만 한다';
