-- tower_db (LUT-629~): 레벨업 탑 유저 상태(마지막 입장 층)·인스턴스 점유자·미션 자리 기록·층 첫 방문·채팅 원문·NPC 에 남긴 글.
-- 층·NPC·설정은 어드민 데이터라 유저 행이 없다. 신고 이력 2개(방문객 신고·NPC 글 신고)는 감사용 보존 권장 — 기본 미삭제.
-- 사용법: psql -v ON_ERROR_STOP=1 -v uid="'<USER-UUID>'" -f tower_db.sql

\echo === tower_db: deleting data for :'uid' ===

BEGIN;

DELETE FROM tower_occupant WHERE user_id = :'uid';
-- 점유자가 빠져 빈 방이 되면 닫는다(LUT-630: 아무도 없는 인스턴스는 바로 닫음)
DELETE FROM tower_instance i WHERE NOT EXISTS (SELECT 1 FROM tower_occupant o WHERE o.instance_id = i.id);
DELETE FROM tower_user_state WHERE user_id = :'uid';
DELETE FROM tower_mission_seat WHERE user_id = :'uid';   -- LUT-632 미션 단위 자리 기록·완료 흔적
DELETE FROM tower_floor_visit WHERE user_id = :'uid';    -- LUT-634 층 첫 입장 (업적 판정 원천)
DELETE FROM tower_chat_log WHERE user_id = :'uid';       -- LUT-633 채팅 원문 (거절된 글 포함)
-- LUT-760 NPC 에 남긴 글 (암호화 이메일·IP·닉네임 스냅샷). 이 글에 달린 다른 사람의 신고는 FK CASCADE 로 함께 지워진다.
DELETE FROM tower_npc_entry WHERE user_id = :'uid';

-- ⚠️ 신고 이력 삭제는 기본 비활성. 필요 시 주석 해제:
-- DELETE FROM tower_visitor_report WHERE reporter_user_id = :'uid';          -- LUT-705 이 유저가 방문객을 신고한 기록
-- DELETE FROM tower_npc_entry_report WHERE reporter_key = 'u:' || :'uid';    -- LUT-760 이 유저가 NPC 글을 신고한 기록 (글의 report_count 는 그대로)

COMMIT;

\echo === tower_db: done ===
