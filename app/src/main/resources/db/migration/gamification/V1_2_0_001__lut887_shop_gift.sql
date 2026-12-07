-- LUT-887: 상점 아이템 선물하기 — 선물 원장 · 선물에 쓰인 핑크 다이아의 결제 건 · 선물 제한(현재 상태 + 이력).
-- diamond_history.type 에는 CHECK 제약이 없어(2026-12-02 dev 확인) 새 값 GIFT 는 스키마 변경 없이 들어간다.

CREATE TABLE IF NOT EXISTS shop_gift (
    id                  BIGSERIAL    PRIMARY KEY,
    sender_id           VARCHAR(255) NOT NULL,
    recipient_id        VARCHAR(255) NOT NULL,
    shop_item_id        BIGINT       NOT NULL,
    price_pink          INTEGER      NOT NULL,
    message             VARCHAR(120),
    status              VARCHAR(20)  NOT NULL DEFAULT 'DELIVERED',
    idempotency_key     VARCHAR(64),
    opened_at           TIMESTAMP,
    revoked_at          TIMESTAMP,
    revoke_reason       VARCHAR(20),
    revoked_purchase_id BIGINT,
    created_at          TIMESTAMP    NOT NULL DEFAULT now(),
    modified_at         TIMESTAMP,
    CONSTRAINT uk_shop_gift_sender_key UNIQUE (sender_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_shop_gift_sender ON shop_gift (sender_id, created_at);
CREATE INDEX IF NOT EXISTS idx_shop_gift_recipient ON shop_gift (recipient_id, created_at);
COMMENT ON TABLE shop_gift IS '상점 아이템 선물 원장 (LUT-887)';
COMMENT ON COLUMN shop_gift.sender_id IS '보낸 사람 유저 ID';
COMMENT ON COLUMN shop_gift.recipient_id IS '받는 사람 유저 ID';
COMMENT ON COLUMN shop_gift.shop_item_id IS '선물한 상점 아이템 ID';
COMMENT ON COLUMN shop_gift.price_pink IS '보낸 사람에게서 차감한 핑크 다이아';
COMMENT ON COLUMN shop_gift.message IS '한 줄 메시지 — 금칙어를 가린 뒤 문장(입력 40자, 가리면 길어질 수 있어 120)';
COMMENT ON COLUMN shop_gift.status IS 'DELIVERED(전달됨) / REVOKED(회수됨)';
COMMENT ON COLUMN shop_gift.idempotency_key IS '보낸 사람이 붙인 Idempotency-Key — 같은 보낸 사람·같은 키는 한 건(NULL 은 겹치지 않는다)';
COMMENT ON COLUMN shop_gift.opened_at IS '받는 사람이 선물 상자를 연 시각(UTC)';
COMMENT ON COLUMN shop_gift.revoked_at IS '회수 시각(UTC)';
COMMENT ON COLUMN shop_gift.revoke_reason IS '회수 사유 — REFUND(선물에 쓴 핑크의 원 결제 환불)';
COMMENT ON COLUMN shop_gift.revoked_purchase_id IS '회수를 일으킨 환불 결제 건 diamond_bundle_purchase.id';

CREATE TABLE IF NOT EXISTS shop_gift_funding (
    id          BIGSERIAL PRIMARY KEY,
    gift_id     BIGINT    NOT NULL,
    purchase_id BIGINT,
    pink_amount INTEGER   NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT now(),
    modified_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_shop_gift_funding_purchase ON shop_gift_funding (purchase_id);
CREATE INDEX IF NOT EXISTS idx_shop_gift_funding_gift ON shop_gift_funding (gift_id);
COMMENT ON TABLE shop_gift_funding IS '선물에 쓰인 핑크 다이아가 어느 결제 건에서 왔는가 — 환불 시 회수 대상 선물을 찾는다 (LUT-887)';
COMMENT ON COLUMN shop_gift_funding.purchase_id IS 'diamond_bundle_purchase.id, NULL = 결제 건으로 추적되지 않는 핑크';
COMMENT ON COLUMN shop_gift_funding.pink_amount IS '그 결제 건에서 이 선물에 쓰인 핑크 다이아 수';

CREATE TABLE IF NOT EXISTS shop_gift_restriction (
    id            BIGSERIAL    PRIMARY KEY,
    user_id       VARCHAR(255) NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT FALSE,
    source        VARCHAR(20),
    reason        VARCHAR(255),
    admin_id      BIGINT,
    restricted_at TIMESTAMP,
    lifted_at     TIMESTAMP,
    created_at    TIMESTAMP    NOT NULL DEFAULT now(),
    modified_at   TIMESTAMP,
    CONSTRAINT uk_shop_gift_restriction_user UNIQUE (user_id)
);
COMMENT ON TABLE shop_gift_restriction IS '선물 기능 제한 — 유저당 1행, 현재 상태 (LUT-887)';
COMMENT ON COLUMN shop_gift_restriction.active IS '지금 제한 중인가';
COMMENT ON COLUMN shop_gift_restriction.source IS '마지막 제한의 출처 — AUTO_REFUND(선물 관련 환불 2건 이상) / ADMIN(운영자)';
COMMENT ON COLUMN shop_gift_restriction.reason IS '마지막 제한·해제 사유';
COMMENT ON COLUMN shop_gift_restriction.admin_id IS '마지막으로 제한·해제한 운영자 ID(자동 제한은 NULL)';

CREATE TABLE IF NOT EXISTS shop_gift_restriction_log (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     VARCHAR(255) NOT NULL,
    action      VARCHAR(20)  NOT NULL,
    source      VARCHAR(20)  NOT NULL,
    reason      VARCHAR(255),
    admin_id    BIGINT,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    modified_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_shop_gift_restriction_log_user ON shop_gift_restriction_log (user_id, id);
COMMENT ON TABLE shop_gift_restriction_log IS '선물 제한·해제 이력 — 추가만 한다 (LUT-887)';
COMMENT ON COLUMN shop_gift_restriction_log.action IS 'RESTRICT / LIFT';
COMMENT ON COLUMN shop_gift_restriction_log.source IS 'AUTO_REFUND / ADMIN';
