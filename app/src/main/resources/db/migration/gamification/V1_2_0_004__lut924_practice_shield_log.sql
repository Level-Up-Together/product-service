-- LUT-924: 연속 실천 방어권이 쓰인 날 기록 — 유저·날짜당 1행.
-- user_stats 는 "이번 달에 몇 개 썼는지"와 "마지막으로 방어된 날"만 갖고 있어, 월별 캘린더에 방어된 날을 표시하거나
-- 그 날을 한 번만 알리려면 날짜별 기록이 필요하다.
-- 행은 방어권이 실제로 쓰일 때 생긴다: 하루가 끝난 뒤 배치(PracticeShieldScheduler) · 배치보다 먼저 온 실천 · 이력 재계산.
-- notified_at 이 비어 있으면 알림 대기 — 방어된 다음 날 아침(유저 로컬)에 알리고 채운다. 때를 놓친 행은 알리지 않고 채운다.

CREATE TABLE IF NOT EXISTS practice_shield_log (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     VARCHAR(255) NOT NULL,
    shield_date DATE         NOT NULL,
    notified_at TIMESTAMP,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uk_practice_shield_log UNIQUE (user_id, shield_date)
);
COMMENT ON TABLE practice_shield_log IS '연속 실천 방어권이 쓰인 날 — 유저·날짜당 1행 (LUT-924)';
COMMENT ON COLUMN practice_shield_log.user_id IS '방어권이 쓰인 유저 ID';
COMMENT ON COLUMN practice_shield_log.shield_date IS '방어된 날 (유저 로컬 날짜)';
COMMENT ON COLUMN practice_shield_log.notified_at IS '알림을 낸 시각(UTC) — 알리지 않고 닫은 행도 채운다. NULL = 알림 대기';
COMMENT ON COLUMN practice_shield_log.created_at IS '기록 시각(UTC)';

-- 알림 대기 행만 훑는 배치용 (대기 행은 늘 적다)
CREATE INDEX IF NOT EXISTS idx_practice_shield_log_pending
    ON practice_shield_log (id) WHERE notified_at IS NULL;

-- 이 표가 생기기 전에 쓰인 방어권 — user_stats 에 남은 "마지막으로 방어된 날" 하루만 옮긴다(그 전 날짜는 기록이 없다).
-- 지난 일이라 알리지 않는다(notified_at 을 채운다).
INSERT INTO practice_shield_log (user_id, shield_date, notified_at, created_at)
SELECT user_id, last_practice_shield_date, now(), now()
  FROM user_stats
 WHERE last_practice_shield_date IS NOT NULL
ON CONFLICT DO NOTHING;
