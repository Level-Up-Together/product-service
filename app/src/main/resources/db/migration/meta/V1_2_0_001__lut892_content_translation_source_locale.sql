-- LUT-892: 번역 캐시의 원문 언어를 실제 값으로 기록한다.
--
-- 1) 모름(NULL)을 허용하고 Google 감지값(zh-TW 처럼 지역 표기 포함)이 들어가게 10자로 맞춘다.
ALTER TABLE content_translation ALTER COLUMN source_locale DROP NOT NULL;
ALTER TABLE content_translation ALTER COLUMN source_locale TYPE VARCHAR(10);

-- 2) 유니크 키를 실제 조회·갱신 키(콘텐츠, 필드, 대상 언어)로 바꾼다.
--    옛 키는 source_locale 을 포함해, 원문 언어가 NULL 이거나 바뀌면 같은 (콘텐츠, 필드, 대상 언어)에 행이 둘 생길 수 있었다.
--    지금까지 source_locale 은 늘 'en' 이라 기존 행은 새 키로도 겹치지 않는다(dev 확인 2026-12-02: 겹침 0).
ALTER TABLE content_translation DROP CONSTRAINT IF EXISTS uk_content_translation;
DROP INDEX IF EXISTS uk_content_translation;
CREATE UNIQUE INDEX IF NOT EXISTS uk_content_translation_target
    ON content_translation (content_type, content_id, field_name, target_locale);

-- 3) 지금까지의 행은 원문 언어를 늘 'en' 으로 적었다(실제 원문 언어가 아님 — 운영 약 1,866행). 모름(NULL)으로 돌려
--    새 코드가 이 값을 믿고 번역을 건너뛰지 않게 한다. 번역문은 그대로 쓴다(작은 표라 서버 기동 중 실행해도 된다).
UPDATE content_translation SET source_locale = NULL WHERE source_locale IS NOT NULL;

COMMENT ON COLUMN content_translation.source_locale IS '원문 언어(LUT-892 부터 실제 값 — 글에 저장된 판정값, 없으면 Google 감지값 그대로). NULL 이면 모름';
