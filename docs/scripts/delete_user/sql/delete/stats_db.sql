-- stats_db (LUT-598, LUT-691 추가, LUT-779·900 추가): 유저 일별 활동(DAU 원천)·일별 언어·첫날 행동별 리텐션.
-- 스냅샷 표(daily_kpi_snapshot·cohort_*)는 집계라 유저 행이 없다.
-- 주의: 이미 만들어진 daily_kpi_snapshot 의 과거 DAU 값은 그대로다 — 다시 맞추려면 POST /api/internal/kpi/rebuild.
--       언어별 사용자 수(kpi/languages)·첫날 리텐션은 조회 때 표를 읽으므로 지우면 바로 빠진다.
-- 사용법: psql -v ON_ERROR_STOP=1 -v uid="'<USER-UUID>'" -f stats_db.sql

\echo === stats_db: deleting data for :'uid' ===

BEGIN;

DELETE FROM user_daily_activity WHERE user_id = :'uid';
DELETE FROM user_daily_language WHERE user_id = :'uid';   -- LUT-900
DELETE FROM first_day_retention WHERE user_id = :'uid';   -- LUT-779

COMMIT;

\echo === stats_db: done ===
