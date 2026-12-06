-- LUT-918: 중국어(간체)를 5번째 기본 언어로 추가 — 다국어 칸(*_ja) 옆에 *_zh 칸을 둔다.
-- 값은 채우지 않는다(LUT-922 가 채운다). 비어 있으면 공통 코드·카테고리는 한국어, 위젯 문장은 en → ko 가 나온다.
ALTER TABLE common_code ADD COLUMN IF NOT EXISTS code_title_zh VARCHAR(50);
COMMENT ON COLUMN common_code.code_title_zh IS '중국어(간체) 제목 (LUT-918)';

ALTER TABLE mission_category ADD COLUMN IF NOT EXISTS name_zh VARCHAR(50);
ALTER TABLE mission_category ADD COLUMN IF NOT EXISTS description_zh VARCHAR(200);
COMMENT ON COLUMN mission_category.name_zh IS '카테고리 이름 (중국어 간체, LUT-918)';
COMMENT ON COLUMN mission_category.description_zh IS '카테고리 설명 (중국어 간체, LUT-918)';

ALTER TABLE widget_message ADD COLUMN IF NOT EXISTS text_zh VARCHAR(200);
COMMENT ON COLUMN widget_message.text_zh IS '문장(zh, 간체 — LUT-918). 비면 en → ko';
