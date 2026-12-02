-- LUT-894: 미션 제목·설명의 원문 언어. 저장·수정 때 서버가 문자 종류(한글·가나·아랍 문자)로 판정해 넣는다(ko·ja·ar, LUT-892 와 같은 규칙).
-- 기준은 대표 컬럼(title·description) — 어드민이 채운 다국어 컬럼(title_en 등)은 번역하지 않고 그대로 쓴다.
-- 판정할 수 없으면(라틴 문자만·한자만·짧은 글 등) NULL — 번역 때 Google 이 감지한 값은 meta_db content_translation 에 남는다.
-- 기존 미션은 배포 뒤 내부 API POST /api/internal/missions/source-locale/backfill 로 채운다(여기서 데이터를 보정하지 않는다).
ALTER TABLE mission ADD COLUMN IF NOT EXISTS source_locale VARCHAR(10);
COMMENT ON COLUMN mission.source_locale IS '원문 언어(LUT-894, 제목+설명의 문자 종류로 판정한 ko·ja·ar). NULL 이면 모름';
