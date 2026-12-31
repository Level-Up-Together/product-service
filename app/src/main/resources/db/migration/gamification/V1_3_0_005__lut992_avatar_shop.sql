-- LUT-992: 아바타 상점 — 그림의 보이는 범위, 구매 기록.
--
-- ① avatar_part_layer.content_* : 그 그림에서 보이는 픽셀(알파 > 0)이 있는 범위(캔버스 좌표, 양끝 포함).
--    화면이 목록 칸에 그 부위만 잘라 크게 보여 주는 데 쓴다. 서버가 아이템을 저장할 때 그림 파일을 읽어 채우고,
--    읽지 못한 그림과 이 칸이 생기기 전에 등록한 그림은 NULL 이다(화면은 캔버스 전체로 본다 — 어드민에서 그 아이템을 다시 저장하면 채워진다).
--
-- ② avatar_purchase : 아바타 상점에서 다이아로 산 기록(한 번 결제에 한 행). 부위 하나를 샀으면 part_id, 묶음을 샀으면 bundle_id 를 쓴다
--    (묶음 표는 뒤에 생긴다 — 그래서 bundle_id 에는 외래 키를 걸지 않는다).
--    다이아 원장 diamond_history(type = AVATAR_SHOP)의 source_id 가 이 표의 id 다.
--    (user_id, idempotency_key) 유니크가 같은 요청의 이중 결제를 막는다(NULL 은 겹치지 않는다 — 키 없는 요청).
--    diamond_history.type 에는 CHECK 제약이 없어 새 값 AVATAR_SHOP 은 스키마 변경 없이 들어간다(칸 길이 30).

ALTER TABLE avatar_part_layer ADD COLUMN IF NOT EXISTS content_left   INTEGER;
ALTER TABLE avatar_part_layer ADD COLUMN IF NOT EXISTS content_top    INTEGER;
ALTER TABLE avatar_part_layer ADD COLUMN IF NOT EXISTS content_right  INTEGER;
ALTER TABLE avatar_part_layer ADD COLUMN IF NOT EXISTS content_bottom INTEGER;
COMMENT ON COLUMN avatar_part_layer.content_left IS '보이는 픽셀 범위의 왼쪽 끝 (캔버스 좌표, NULL = 재지 못함)';
COMMENT ON COLUMN avatar_part_layer.content_top IS '보이는 픽셀 범위의 위쪽 끝';
COMMENT ON COLUMN avatar_part_layer.content_right IS '보이는 픽셀 범위의 오른쪽 끝 (포함)';
COMMENT ON COLUMN avatar_part_layer.content_bottom IS '보이는 픽셀 범위의 아래쪽 끝 (포함)';

CREATE TABLE IF NOT EXISTS avatar_purchase (
    id              BIGSERIAL    PRIMARY KEY,
    user_id         VARCHAR(255) NOT NULL,
    part_id         BIGINT       REFERENCES avatar_part (id),
    bundle_id       BIGINT,
    price           INTEGER      NOT NULL,
    blue_spent      INTEGER      NOT NULL,
    pink_spent      INTEGER      NOT NULL,
    idempotency_key VARCHAR(64),
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uk_avatar_purchase_user_key UNIQUE (user_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_avatar_purchase_user ON avatar_purchase (user_id, id);
CREATE INDEX IF NOT EXISTS idx_avatar_purchase_part ON avatar_purchase (part_id);
COMMENT ON TABLE avatar_purchase IS '아바타 상점 구매 기록 — 한 번 결제에 한 행 (LUT-992)';
COMMENT ON COLUMN avatar_purchase.part_id IS '산 부위 avatar_part.id (묶음 구매면 NULL)';
COMMENT ON COLUMN avatar_purchase.bundle_id IS '산 묶음 ID (부위 하나를 샀으면 NULL)';
COMMENT ON COLUMN avatar_purchase.price IS '낸 다이아 합계 (blue_spent + pink_spent)';
COMMENT ON COLUMN avatar_purchase.blue_spent IS '블루 다이아에서 나간 양 (블루를 먼저 쓴다)';
COMMENT ON COLUMN avatar_purchase.pink_spent IS '핑크 다이아에서 나간 양 (블루가 모자란 만큼)';
COMMENT ON COLUMN avatar_purchase.idempotency_key IS '요청의 Idempotency-Key — 같은 유저·같은 키는 한 건(NULL 은 겹치지 않는다)';
