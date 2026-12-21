-- LUT-969: 길드 마스터 자동 승계 기록.
-- 두 가지 일을 한다.
--  1) 오래 출석하지 않은 마스터에게 예고한 뒤 기한까지 기다리는 상태(NOTICED)를 들고 있는다 — 길드마다 많아야 한 행.
--  2) 마스터가 실제로 넘어간 일(TRANSFERRED)과 예고를 거둔 일(CANCELED)을 이력으로 남긴다.
-- 회원 탈퇴로 넘어간 것은 예고 없이 바로 TRANSFERRED 행이 생긴다(reason = WITHDRAWAL).
-- 행은 서버가 만든다: 하루 한 번 배치(GuildMasterSuccessionScheduler) · 마스터의 회원 탈퇴 처리.

CREATE TABLE IF NOT EXISTS guild_master_succession (
    id                  BIGSERIAL    PRIMARY KEY,
    guild_id            BIGINT       NOT NULL,
    reason              VARCHAR(20)  NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    previous_master_id  VARCHAR(255) NOT NULL,
    new_master_id       VARCHAR(255),
    noticed_at          TIMESTAMP,
    due_at              TIMESTAMP,
    transferred_at      TIMESTAMP,
    canceled_at         TIMESTAMP,
    cancel_reason       VARCHAR(30),
    selection           VARCHAR(20),
    participation_count BIGINT,
    participation_exp   BIGINT,
    created_at          TIMESTAMP,
    modified_at         TIMESTAMP
);
COMMENT ON TABLE guild_master_succession IS '길드 마스터 자동 승계 기록 — 예고·승계·예고 거둠 (LUT-969)';
COMMENT ON COLUMN guild_master_succession.guild_id IS '길드 ID';
COMMENT ON COLUMN guild_master_succession.reason IS '까닭 — INACTIVE(마스터가 오래 출석하지 않음) / WITHDRAWAL(마스터가 회원 탈퇴함)';
COMMENT ON COLUMN guild_master_succession.status IS '상태 — NOTICED(예고함) / TRANSFERRED(넘김) / CANCELED(예고를 거둠)';
COMMENT ON COLUMN guild_master_succession.previous_master_id IS '앞선 길드 마스터 (예고를 받은 사람)';
COMMENT ON COLUMN guild_master_succession.new_master_id IS '새 길드 마스터 (넘긴 뒤에 채운다)';
COMMENT ON COLUMN guild_master_succession.noticed_at IS '예고한 시각(UTC)';
COMMENT ON COLUMN guild_master_succession.due_at IS '이 시각(UTC)까지 마스터가 출석하지 않으면 넘긴다';
COMMENT ON COLUMN guild_master_succession.transferred_at IS '마스터를 넘긴 시각(UTC)';
COMMENT ON COLUMN guild_master_succession.canceled_at IS '예고를 거둔 시각(UTC)';
COMMENT ON COLUMN guild_master_succession.cancel_reason IS '예고를 거둔 까닭 — MASTER_ATTENDED(마스터가 출석함) / MASTER_CHANGED(그사이 마스터가 바뀜) / GUILD_CLOSED(길드 해체·정지)';
COMMENT ON COLUMN guild_master_succession.selection IS '새 마스터를 고른 기준 — ACTIVITY(최근 길드 미션 참여) / SENIORITY(활동한 길드원이 없어 가입 순, 회원 탈퇴 때만)';
COMMENT ON COLUMN guild_master_succession.participation_count IS '새 마스터의 최근 길드 미션 참여 횟수 (고를 때의 값)';
COMMENT ON COLUMN guild_master_succession.participation_exp IS '새 마스터가 그 참여로 얻은 경험치 (고를 때의 값)';

-- 예고 상태는 길드마다 하나만 — 배치가 두 번 돌거나 겹쳐도 예고가 두 번 나가지 않는다
CREATE UNIQUE INDEX IF NOT EXISTS uk_guild_master_succession_noticed
    ON guild_master_succession (guild_id) WHERE status = 'NOTICED';

-- 길드별 이력 조회용
CREATE INDEX IF NOT EXISTS idx_guild_master_succession_guild
    ON guild_master_succession (guild_id, id);
