-- LUT-986: 아바타 아이템(부위)과 그 그림.
-- "내 아바타"는 몸이 있는 새 캐릭터다. 프로필 꾸미기 아이템(shop_item · user_item)과 섞지 않고 표를 따로 둔다.
-- 이 릴리스에서는 어드민 등록 · 수정 · 판매 상태만 쓴다(유저 보유 · 구매 표는 뒤 마이그레이션).
--
-- 그림 한 장은 캔버스 전체 크기의 투명 배경 PNG 다. 그 부위만 그리고 나머지는 투명하다. 자리 값이 따로 없고 같은 캔버스를 포개면 맞는다.
-- 그래서 그림 행에는 좌표가 없다 — (성별, 방향, 겹치는 자리)와 주소뿐이다.
--
-- enum 값(slot · acquire_type · sale_status · gender · direction · layer_position)에는 CHECK 제약을 두지 않는다.
-- 값은 코드의 enum 이 정하고 늘어날 수 있다(자리만 잡아 둔 부위를 열거나 겹치는 자리를 더할 때 마이그레이션이 필요 없게).

CREATE TABLE IF NOT EXISTS avatar_part (
    id             BIGSERIAL     PRIMARY KEY,
    slot           VARCHAR(20)   NOT NULL,
    name           VARCHAR(50)   NOT NULL,
    name_en        VARCHAR(50),
    name_ar        VARCHAR(50),
    name_ja        VARCHAR(50),
    name_zh        VARCHAR(50),
    description    VARCHAR(2000),
    description_en VARCHAR(2000),
    description_ar VARCHAR(2000),
    description_ja VARCHAR(2000),
    description_zh VARCHAR(2000),
    acquire_type   VARCHAR(20)   NOT NULL,
    price          INTEGER,
    required_level INTEGER,
    acquire_level  INTEGER,
    sale_status    VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    sort_order     INTEGER       NOT NULL DEFAULT 0,
    created_at     TIMESTAMP     NOT NULL DEFAULT now(),
    modified_at    TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_avatar_part_slot_status ON avatar_part (slot, sale_status);
COMMENT ON TABLE avatar_part IS '아바타 아이템(부위) (LUT-986)';
COMMENT ON COLUMN avatar_part.slot IS '부위 — BODY · HAIR · TOP · BOTTOM · SHOES · HAT (등록한 뒤 바꾸지 않는다)';
COMMENT ON COLUMN avatar_part.name IS '이름 (한국어 = 대표 값)';
COMMENT ON COLUMN avatar_part.description IS '설명 (한국어 = 대표 값)';
COMMENT ON COLUMN avatar_part.acquire_type IS '얻는 방법 — DEFAULT(기본 제공) / LEVEL(레벨 획득) / PURCHASE(다이아 구매)';
COMMENT ON COLUMN avatar_part.price IS '다이아 가격 — PURCHASE 일 때만, 그 밖에는 NULL';
COMMENT ON COLUMN avatar_part.required_level IS '이 레벨부터 살 수 있다 — PURCHASE 일 때만, NULL = 제한 없음';
COMMENT ON COLUMN avatar_part.acquire_level IS '이 레벨이 되면 받는다 — LEVEL 일 때만, 그 밖에는 NULL';
COMMENT ON COLUMN avatar_part.sale_status IS '판매 상태 — DRAFT(준비 중) / ON_SALE(판매 중) / ENDED(판매 끝). DRAFT 로는 되돌리지 않는다';
COMMENT ON COLUMN avatar_part.sort_order IS '정렬 순서 (부위 안에서, 작은 값 먼저)';

CREATE TABLE IF NOT EXISTS avatar_part_layer (
    id             BIGSERIAL    PRIMARY KEY,
    part_id        BIGINT       NOT NULL REFERENCES avatar_part (id) ON DELETE CASCADE,
    gender         VARCHAR(10)  NOT NULL,
    direction      VARCHAR(10)  NOT NULL,
    layer_position VARCHAR(30)  NOT NULL,
    image_url      VARCHAR(500) NOT NULL,
    CONSTRAINT uk_avatar_part_layer UNIQUE (part_id, gender, direction, layer_position)
);
COMMENT ON TABLE avatar_part_layer IS '아바타 아이템의 그림 — (성별, 방향, 겹치는 자리)마다 한 장 (LUT-986)';
COMMENT ON COLUMN avatar_part_layer.gender IS '성별 — MALE / FEMALE / UNISEX(공용)';
COMMENT ON COLUMN avatar_part_layer.direction IS '방향 — FRONT(정면) / SIDE(옆모습)';
COMMENT ON COLUMN avatar_part_layer.layer_position IS '겹치는 자리 — 겹치는 순서 숫자는 코드의 AvatarLayerPosition 이 가진다';
COMMENT ON COLUMN avatar_part_layer.image_url IS '그림 주소 — 그림 올리기 API 가 발급한 주소만 (캔버스 전체 크기의 투명 배경 PNG)';
