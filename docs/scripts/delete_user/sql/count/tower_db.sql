\echo === tower_db: counting rows for :'uid' ===

SELECT 'tower_user_state' tbl, COUNT(*) cnt FROM tower_user_state WHERE user_id = :'uid';
SELECT 'tower_occupant' tbl, COUNT(*) cnt FROM tower_occupant WHERE user_id = :'uid';
SELECT 'tower_mission_seat' tbl, COUNT(*) cnt FROM tower_mission_seat WHERE user_id = :'uid';
SELECT 'tower_floor_visit' tbl, COUNT(*) cnt FROM tower_floor_visit WHERE user_id = :'uid';
SELECT 'tower_chat_log' tbl, COUNT(*) cnt FROM tower_chat_log WHERE user_id = :'uid';
SELECT 'tower_npc_entry' tbl, COUNT(*) cnt FROM tower_npc_entry WHERE user_id = :'uid';
-- 기본 보존(신고 이력) — 참고용
SELECT 'tower_visitor_report (보존)' tbl, COUNT(*) cnt FROM tower_visitor_report WHERE reporter_user_id = :'uid';
SELECT 'tower_npc_entry_report (보존)' tbl, COUNT(*) cnt FROM tower_npc_entry_report WHERE reporter_key = 'u:' || :'uid';
