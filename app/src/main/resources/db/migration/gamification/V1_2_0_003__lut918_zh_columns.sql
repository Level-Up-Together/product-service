-- LUT-918: 중국어(간체)를 5번째 기본 언어로 추가 — 다국어 칸(*_ja) 옆에 *_zh 칸을 둔다.
-- 값은 채우지 않는다(LUT-922 가 채운다). 비어 있으면 화면에는 대표 값(한국어)이 나온다.
-- NULL 허용 칸 추가라 표를 다시 쓰지 않는다(잠금이 짧다).
ALTER TABLE title ADD COLUMN IF NOT EXISTS name_zh VARCHAR(50);
ALTER TABLE title ADD COLUMN IF NOT EXISTS description_zh VARCHAR(200);
COMMENT ON COLUMN title.name_zh IS '칭호 이름 (중국어 간체, LUT-918)';
COMMENT ON COLUMN title.description_zh IS '칭호 설명 (중국어 간체, LUT-918)';

ALTER TABLE achievement ADD COLUMN IF NOT EXISTS name_zh VARCHAR(100);
ALTER TABLE achievement ADD COLUMN IF NOT EXISTS description_zh VARCHAR(500);
COMMENT ON COLUMN achievement.name_zh IS '업적 이름 (중국어 간체, LUT-918)';
COMMENT ON COLUMN achievement.description_zh IS '업적 설명 (중국어 간체, LUT-918)';

ALTER TABLE event ADD COLUMN IF NOT EXISTS name_zh VARCHAR(100);
ALTER TABLE event ADD COLUMN IF NOT EXISTS description_zh TEXT;
COMMENT ON COLUMN event.name_zh IS '이벤트 이름 (중국어 간체, LUT-918)';
COMMENT ON COLUMN event.description_zh IS '이벤트 설명 (중국어 간체, LUT-918)';

ALTER TABLE shop_item ADD COLUMN IF NOT EXISTS name_zh VARCHAR(50);
ALTER TABLE shop_item ADD COLUMN IF NOT EXISTS description_zh VARCHAR(2000);
COMMENT ON COLUMN shop_item.name_zh IS '아이템 이름 (중국어 간체, LUT-918)';
COMMENT ON COLUMN shop_item.description_zh IS '아이템 설명 (중국어 간체, LUT-918)';

ALTER TABLE diamond_bundle ADD COLUMN IF NOT EXISTS name_zh VARCHAR(50);
ALTER TABLE diamond_bundle ADD COLUMN IF NOT EXISTS description_zh VARCHAR(2000);
COMMENT ON COLUMN diamond_bundle.name_zh IS '묶음상품 이름 (중국어 간체, LUT-918)';
COMMENT ON COLUMN diamond_bundle.description_zh IS '묶음상품 설명 (중국어 간체, LUT-918)';

ALTER TABLE item_push_message ADD COLUMN IF NOT EXISTS message_zh VARCHAR(500);
COMMENT ON COLUMN item_push_message.message_zh IS '푸시 대사 (중국어 간체, LUT-918)';
