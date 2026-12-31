-- LUT-988: 유저의 아바타 — 성별 · 피부색 · 지금 입은 부위, 그리고 가진 부위.
--
-- user_avatar 는 유저당 1행이고 처음 저장할 때 만든다(행이 없으면 아바타를 만들지 않은 유저다).
-- version 은 저장할 때마다 1 오른다(화면이 그림을 다시 그릴지 가르는 값). 0 은 "행은 있지만 아직 저장을 끝내지 못함"이다 —
-- 서버는 동시 저장을 견디려고 빈 행(version 0)을 먼저 만들고 같은 요청에서 채운다. 0 인 행은 만들지 않은 유저로 본다.
--
-- 기본 제공 부위(avatar_part.acquire_type = DEFAULT, 판매 중 · 판매 끝)는 모든 유저가 가진 것으로 보고 user_avatar_part 행을
-- 만들지 않는다. user_avatar_part 에는 구매 · 레벨 보상 · 운영 지급으로 얻은 부위만 들어간다(이 릴리스에는 넣는 API 가 아직 없다).
--
-- BODY · HAIR 는 고르지 않으면 user_avatar_slot 에 행이 없다 — 그릴 때 그 성별의 그림이 있는 기본 제공 부위로 채운다
-- (판매 중을 먼저, 없으면 판매 끝난 것에서 sort_order 가 가장 작은 것).

CREATE TABLE IF NOT EXISTS user_avatar (
    user_id         VARCHAR(255) PRIMARY KEY,
    gender          VARCHAR(10)  NOT NULL,
    skin_palette_id BIGINT       REFERENCES avatar_palette (id) ON DELETE SET NULL,
    version         INTEGER      NOT NULL DEFAULT 1,
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    modified_at     TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_user_avatar_skin_palette ON user_avatar (skin_palette_id);
COMMENT ON TABLE user_avatar IS '유저의 아바타 — 유저당 1행 (LUT-988)';
COMMENT ON COLUMN user_avatar.gender IS '성별 — MALE / FEMALE';
COMMENT ON COLUMN user_avatar.skin_palette_id IS '고른 피부색 avatar_palette.id, NULL = 고르지 않음(색을 입히지 않고 그린다)';
COMMENT ON COLUMN user_avatar.version IS '저장할 때마다 1 오른다. 0 = 아직 저장을 끝내지 못한 빈 행(만들지 않은 유저로 본다)';

CREATE TABLE IF NOT EXISTS user_avatar_slot (
    id      BIGSERIAL    PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL REFERENCES user_avatar (user_id) ON DELETE CASCADE,
    slot    VARCHAR(20)  NOT NULL,
    part_id BIGINT       NOT NULL REFERENCES avatar_part (id),
    CONSTRAINT uk_user_avatar_slot UNIQUE (user_id, slot)
);
CREATE INDEX IF NOT EXISTS idx_user_avatar_slot_part ON user_avatar_slot (part_id);
COMMENT ON TABLE user_avatar_slot IS '유저가 지금 입은 부위 — 슬롯마다 한 행 (LUT-988)';
COMMENT ON COLUMN user_avatar_slot.slot IS '슬롯 — BODY · HAIR · TOP · BOTTOM · SHOES · HAT';
COMMENT ON COLUMN user_avatar_slot.part_id IS '입은 부위 avatar_part.id';

CREATE TABLE IF NOT EXISTS user_avatar_part (
    id             BIGSERIAL    PRIMARY KEY,
    user_id        VARCHAR(255) NOT NULL,
    part_id        BIGINT       NOT NULL REFERENCES avatar_part (id),
    acquire_source VARCHAR(20)  NOT NULL,
    paid_price     INTEGER,
    acquired_at    TIMESTAMP    NOT NULL,
    CONSTRAINT uk_user_avatar_part UNIQUE (user_id, part_id)
);
CREATE INDEX IF NOT EXISTS idx_user_avatar_part_part ON user_avatar_part (part_id);
COMMENT ON TABLE user_avatar_part IS '유저가 가진 부위 — 기본 제공 부위는 행 없이 모두가 가진 것으로 본다 (LUT-988)';
COMMENT ON COLUMN user_avatar_part.acquire_source IS '얻은 길 — PURCHASE(다이아 구매) / LEVEL(레벨 보상) / ADMIN(운영 지급)';
COMMENT ON COLUMN user_avatar_part.paid_price IS '낸 다이아 — 구매가 아니면 NULL';
COMMENT ON COLUMN user_avatar_part.acquired_at IS '얻은 시각(UTC)';
