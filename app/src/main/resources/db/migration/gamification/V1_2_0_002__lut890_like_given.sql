-- LUT-890: 업적 "좋아요 주기" — 좋아요를 누른 서로 다른 게시물 수 + 서로 다른 댓글 수.
-- like_given_log 에 (유저, 종류, 대상) 기록이 처음 생길 때만 user_stats.total_likes_given 을 +1 한다.
-- 취소해도 기록을 지우지 않고 수도 줄이지 않는다. 게시물·댓글이 지워져도 그대로 둔다(대상 표와 FK 없음 — feed_db 는 다른 DB).
-- 기존 좋아요는 이 파일이 채우지 않는다 — 배포 뒤 POST /api/internal/feeds/given-likes/backfill 을 한 번 실행한다.

ALTER TABLE user_stats ADD COLUMN IF NOT EXISTS total_likes_given BIGINT NOT NULL DEFAULT 0;
COMMENT ON COLUMN user_stats.total_likes_given IS '좋아요를 누른 서로 다른 게시물·댓글 수 (LUT-890) — 취소해도 줄지 않는다. 원자적 UPDATE 로만 바꾼다';

CREATE TABLE IF NOT EXISTS like_given_log (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     VARCHAR(255) NOT NULL,
    target_type VARCHAR(20)  NOT NULL,
    target_id   BIGINT       NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uk_like_given_log UNIQUE (user_id, target_type, target_id)
);
COMMENT ON TABLE like_given_log IS '좋아요 주기 기록 — 유저가 좋아요를 누른 적 있는 대상, 대상당 1행 (LUT-890)';
COMMENT ON COLUMN like_given_log.user_id IS '좋아요를 누른 유저 ID';
COMMENT ON COLUMN like_given_log.target_type IS '대상 종류 — FEED(게시물) / COMMENT(댓글)';
COMMENT ON COLUMN like_given_log.target_id IS '게시물 ID(feed_db activity_feed.id) 또는 댓글 ID(feed_db feed_comment.id)';
COMMENT ON COLUMN like_given_log.created_at IS '처음 좋아요를 누른 시각(UTC) — 백필로 넣은 행은 백필 시각';
