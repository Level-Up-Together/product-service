-- LUT-950: 약관 다국어 — 언어별 제목·본문, 동의할 때 본 언어.
--   * 한국어(title·content)가 정본이고, 번역은 같은 버전의 사본이다. 비면 화면이 영어 → 한국어 순으로 대신 보여 준다.
--   * 번역도 버전의 일부라 게시(PUBLISHED) 뒤에는 바꿀 수 없다. 새 버전 게시는 영어 제목·본문이 있어야 한다(서비스가 막는다).
--   * agreed_locale: 동의할 때 화면에 보여 준 약관 언어(ko·en·ja·ar·zh). 이 마이그레이션 전 동의와 언어를 안 보낸 요청은 NULL.
ALTER TABLE terms ADD COLUMN IF NOT EXISTS title_en VARCHAR(255);
ALTER TABLE terms ADD COLUMN IF NOT EXISTS title_ja VARCHAR(255);
ALTER TABLE terms ADD COLUMN IF NOT EXISTS title_ar VARCHAR(255);
ALTER TABLE terms ADD COLUMN IF NOT EXISTS title_zh VARCHAR(255);

ALTER TABLE term_versions ADD COLUMN IF NOT EXISTS content_en TEXT;
ALTER TABLE term_versions ADD COLUMN IF NOT EXISTS content_ja TEXT;
ALTER TABLE term_versions ADD COLUMN IF NOT EXISTS content_ar TEXT;
ALTER TABLE term_versions ADD COLUMN IF NOT EXISTS content_zh TEXT;

ALTER TABLE user_term_agreements ADD COLUMN IF NOT EXISTS agreed_locale VARCHAR(10);

COMMENT ON COLUMN terms.title_en IS '약관 제목 영어 (LUT-950, NULL = 번역 없음)';
COMMENT ON COLUMN terms.title_ja IS '약관 제목 일본어 (LUT-950, NULL = 번역 없음)';
COMMENT ON COLUMN terms.title_ar IS '약관 제목 아랍어 (LUT-950, NULL = 번역 없음)';
COMMENT ON COLUMN terms.title_zh IS '약관 제목 중국어 간체 (LUT-950, NULL = 번역 없음)';
COMMENT ON COLUMN term_versions.content_en IS '약관 본문 영어 번역본 (LUT-950, 한국어 content 가 정본)';
COMMENT ON COLUMN term_versions.content_ja IS '약관 본문 일본어 번역본 (LUT-950, 한국어 content 가 정본)';
COMMENT ON COLUMN term_versions.content_ar IS '약관 본문 아랍어 번역본 (LUT-950, 한국어 content 가 정본)';
COMMENT ON COLUMN term_versions.content_zh IS '약관 본문 중국어 간체 번역본 (LUT-950, 한국어 content 가 정본)';
COMMENT ON COLUMN user_term_agreements.agreed_locale IS '동의할 때 화면에 보여 준 약관 언어 (LUT-950, ko·en·ja·ar·zh, NULL = 기록 없음)';
