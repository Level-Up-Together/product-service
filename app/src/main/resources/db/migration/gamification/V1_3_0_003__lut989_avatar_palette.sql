-- LUT-989: 아바타 색 목록 — 유저가 아바타에 고를 수 있는 색(지금은 피부색)을 어드민이 종류마다 순서대로 등록한다.
--
-- 유저의 아바타는 색을 이 표의 행 ID 로 가리킨다(유저의 아바타 표는 뒤에 생긴다). 그래서 색을 고칠 때는 행을 그대로 두고 값만 바꾼다.
-- 다른 표에 묶지 않는다(부위 · 그림과 관계가 없다) — 피부색을 그림에 입히는 방식이 바뀌어도 이 표는 그대로 쓰인다.
--
-- color 칸에 형식 CHECK 제약을 두지 않는다. 색은 서버가 #rrggbb(소문자)로 다듬어 저장하지만, 두 색을 서로 맞바꾸는 저장은
-- 한 트랜잭션 안에서 잠깐 임시 값('~0', '~1' …)을 거친다 — (palette_type, color) 유니크 제약이 문장마다 바로 검사되기 때문이다.
-- palette_type 에도 CHECK 제약을 두지 않는다(값은 코드의 enum 이 정한다 — SKIN · HAIR · EYE, 지금 쓰는 것은 SKIN).
--
-- 초기 색은 넣지 않는다. 색은 어드민이 등록한다(목록이 비어 있으면 유저는 피부색을 고르지 않는다).

CREATE TABLE IF NOT EXISTS avatar_palette (
    id           BIGSERIAL   PRIMARY KEY,
    palette_type VARCHAR(20) NOT NULL,
    color        VARCHAR(7)  NOT NULL,
    sort_order   INTEGER     NOT NULL,
    created_at   TIMESTAMP   NOT NULL DEFAULT now(),
    modified_at  TIMESTAMP,
    CONSTRAINT uk_avatar_palette_type_color UNIQUE (palette_type, color)
);
COMMENT ON TABLE avatar_palette IS '아바타 색 목록 — 유저가 고를 수 있는 색 (LUT-989)';
COMMENT ON COLUMN avatar_palette.palette_type IS '색 종류 — SKIN(피부색) / HAIR · EYE(값만 잡아 둠)';
COMMENT ON COLUMN avatar_palette.color IS '색 — #rrggbb 소문자';
COMMENT ON COLUMN avatar_palette.sort_order IS '보이는 순서 (종류 안에서, 0부터)';
