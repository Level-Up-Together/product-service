-- LUT-993: 아바타 묶음(한 벌) — 부위 여러 개를 한 번에 사는 상품.
--
-- avatar_bundle       : 묶음. 이름 · 설명은 avatar_part 와 같은 칸 관례(한국어가 대표 값). price = 묶음 가격(다이아).
--                       판매 상태는 부위와 같다(DRAFT → ON_SALE, ON_SALE ↔ ENDED). 준비 중인 묶음만 지울 수 있다.
-- avatar_bundle_part  : 묶음에 든 부위. 부위를 지우려면 먼저 묶음에서 빼야 한다(part_id 외래 키 — 서버도 409 로 막는다).
--
-- 묶음을 사면 avatar_purchase 에 bundle_id 로 한 행이 남고, 이번에 새로 받은 부위마다 user_avatar_part 에
-- acquire_source = 'BUNDLE' · purchase_id = 그 구매 기록으로 행이 생긴다(이미 가진 부위는 건너뛴다).
-- user_avatar_part.purchase_id 는 "이 부위를 어느 구매로 얻었는가"다 — 낱개 구매도 채운다. 같은 Idempotency-Key 재요청에
-- "그때 새로 받은 부위"를 그대로 돌려주는 데 쓴다. 이 칸이 생기기 전의 행과 구매가 아닌 길(레벨 · 운영 지급)은 NULL 이다.
--
-- avatar_purchase.bundle_id 에 외래 키를 건다 — 구매 기록이 있는 묶음은 판매한 적이 있어 지울 수 없다.

CREATE TABLE IF NOT EXISTS avatar_bundle (
    id             BIGSERIAL     PRIMARY KEY,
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
    price          INTEGER       NOT NULL,
    sale_status    VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    sort_order     INTEGER       NOT NULL DEFAULT 0,
    created_at     TIMESTAMP     NOT NULL DEFAULT now(),
    modified_at    TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_avatar_bundle_status ON avatar_bundle (sale_status, sort_order);
COMMENT ON TABLE avatar_bundle IS '아바타 묶음(한 벌) — 부위 여러 개를 한 번에 사는 상품 (LUT-993)';
COMMENT ON COLUMN avatar_bundle.price IS '묶음 가격(다이아) — 유저가 낼 값은 여기서 이미 가진 부위의 낱개 가격을 뺀 값(0 이상)';
COMMENT ON COLUMN avatar_bundle.sale_status IS '판매 상태 — DRAFT(준비 중) / ON_SALE(판매 중) / ENDED(판매 끝)';

CREATE TABLE IF NOT EXISTS avatar_bundle_part (
    id        BIGSERIAL PRIMARY KEY,
    bundle_id BIGINT    NOT NULL REFERENCES avatar_bundle (id) ON DELETE CASCADE,
    part_id   BIGINT    NOT NULL REFERENCES avatar_part (id),
    CONSTRAINT uk_avatar_bundle_part UNIQUE (bundle_id, part_id)
);
CREATE INDEX IF NOT EXISTS idx_avatar_bundle_part_part ON avatar_bundle_part (part_id);
COMMENT ON TABLE avatar_bundle_part IS '아바타 묶음에 든 부위 (LUT-993)';

ALTER TABLE user_avatar_part ADD COLUMN IF NOT EXISTS purchase_id BIGINT REFERENCES avatar_purchase (id);
CREATE INDEX IF NOT EXISTS idx_user_avatar_part_purchase ON user_avatar_part (purchase_id);
COMMENT ON COLUMN user_avatar_part.purchase_id IS '이 부위를 얻은 구매 기록 avatar_purchase.id (구매가 아니면 NULL)';
COMMENT ON COLUMN user_avatar_part.acquire_source IS '얻은 길 — PURCHASE(낱개 구매) / BUNDLE(묶음 구매) / LEVEL(레벨 보상) / ADMIN(운영 지급)';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_avatar_purchase_bundle'
    ) THEN
        ALTER TABLE avatar_purchase
            ADD CONSTRAINT fk_avatar_purchase_bundle FOREIGN KEY (bundle_id) REFERENCES avatar_bundle (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_avatar_purchase_bundle ON avatar_purchase (bundle_id);
