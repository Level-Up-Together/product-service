-- LUT-918: 중국어(간체)를 5번째 기본 언어로 추가 — 다국어 칸(*_ja) 옆에 *_zh 칸을 둔다.
-- 값은 채우지 않는다(LUT-922 가 채운다). 비어 있으면 대표 값(한국어)이 나오고, 다른 사람이 만든 미션은 번역 대상이다.
-- NULL 허용 칸 추가라 mission 표를 다시 쓰지 않는다(잠금이 짧다).
ALTER TABLE mission ADD COLUMN IF NOT EXISTS title_zh VARCHAR(200);
ALTER TABLE mission ADD COLUMN IF NOT EXISTS description_zh TEXT;
COMMENT ON COLUMN mission.title_zh IS '미션 제목 (중국어 간체, LUT-918)';
COMMENT ON COLUMN mission.description_zh IS '미션 설명 (중국어 간체, LUT-918)';

ALTER TABLE mission_template ADD COLUMN IF NOT EXISTS title_zh VARCHAR(200);
ALTER TABLE mission_template ADD COLUMN IF NOT EXISTS description_zh TEXT;
COMMENT ON COLUMN mission_template.title_zh IS '미션 템플릿 제목 (중국어 간체, LUT-918)';
COMMENT ON COLUMN mission_template.description_zh IS '미션 템플릿 설명 (중국어 간체, LUT-918)';

ALTER TABLE recommended_mission ADD COLUMN IF NOT EXISTS title_zh VARCHAR(100);
COMMENT ON COLUMN recommended_mission.title_zh IS '추천 미션 제목 (중국어 간체, LUT-918)';
