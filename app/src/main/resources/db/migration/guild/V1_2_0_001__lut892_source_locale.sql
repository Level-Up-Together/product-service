-- LUT-892: 사용자 글의 원문 언어. 저장·수정 때 서버가 문자 종류(한글·가나·아랍 문자)로 판정해 넣는다(ko·ja·ar).
-- 판정할 수 없으면(라틴 문자만·한자만·짧은 글 등) NULL — 번역 때 Google 이 감지한 값은 meta_db content_translation 에 남는다.
-- 기존 글은 배포 뒤 내부 API POST /api/internal/guilds/source-locale/backfill 로 채운다(여기서 데이터를 보정하지 않는다).
ALTER TABLE guild_post ADD COLUMN IF NOT EXISTS source_locale VARCHAR(10);
COMMENT ON COLUMN guild_post.source_locale IS '원문 언어(LUT-892, 제목+본문의 문자 종류로 판정한 ko·ja·ar). NULL 이면 모름';

ALTER TABLE guild_post_comment ADD COLUMN IF NOT EXISTS source_locale VARCHAR(10);
COMMENT ON COLUMN guild_post_comment.source_locale IS '원문 언어(LUT-892, 댓글 내용의 문자 종류로 판정한 ko·ja·ar). NULL 이면 모름';
