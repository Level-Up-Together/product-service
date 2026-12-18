-- LUT-962: 길드별 추가 정원. 크루 하나를 길드 하나에 담으려면 레벨 정원(10 + (길드 레벨 - 1))으로는 모자라 어드민이 길드마다 더 얹는다.
-- 정원 = 레벨 정원 + 추가 정원. guild.max_members 는 지금처럼 "실제 정원"을 담고, 서버가 추가 정원을 바꿀 때와 길드 레벨을 다시 판정할 때 함께 다시 계산한다.
-- 기본값 0 이라 기존 길드의 정원은 그대로다(여기서 max_members 를 고치지 않는다).
-- 롤링 배포 중 옛 코드는 이 칸 없이 INSERT 한다 — NOT NULL DEFAULT 0 이라 그대로 들어간다.
ALTER TABLE guild
    ADD COLUMN IF NOT EXISTS extra_max_members INTEGER NOT NULL DEFAULT 0
        CONSTRAINT chk_guild_extra_max_members_non_negative CHECK (extra_max_members >= 0);
COMMENT ON COLUMN guild.extra_max_members IS '추가 정원 (LUT-962, 어드민이 길드마다 정한다. 0 이상 — 상한은 서버 설정 guild.extra-max-members.max)';
COMMENT ON COLUMN guild.max_members IS '최대 멤버 수 = 레벨 정원(10 + (길드 레벨 - 1)) + 추가 정원(extra_max_members)';
