-- LUT-904: 닉네임 옆 국기 — 피드 글·댓글 작성자의 공개 국가 스냅샷(닉네임·프로필 사진과 같은 방식).
-- 작성자가 국가를 고르고 "국기 표시"를 켠 경우에만 ISO 3166-1 alpha-2 코드, 아니면 NULL. 숨긴 사람의 국가는 저장하지 않는다.
-- 설정을 바꾸면 UserProfileChangedEvent → FeedProfileSnapshotEventListener 가 그 유저의 모든 글·댓글을 갱신한다.
-- 기존 글·댓글은 NULL 로 시작한다(배포 시점에 국가를 고른 유저가 없다 — 보정할 데이터 없음).
ALTER TABLE activity_feed ADD COLUMN IF NOT EXISTS user_country_code VARCHAR(2);
COMMENT ON COLUMN activity_feed.user_country_code IS '작성자 공개 국가 스냅샷 (LUT-904, 국기 표시를 켠 경우에만 ISO alpha-2, 아니면 NULL)';

ALTER TABLE feed_comment ADD COLUMN IF NOT EXISTS user_country_code VARCHAR(2);
COMMENT ON COLUMN feed_comment.user_country_code IS '작성자 공개 국가 스냅샷 (LUT-904, 국기 표시를 켠 경우에만 ISO alpha-2, 아니면 NULL)';
