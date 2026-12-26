-- LUT-1025: 길드 경험치 지급 멱등 키 — 같은 지급이 두 번 반영되지 않게 한다 (미션 완료 Saga 1단계).
-- 완료 Saga 의 길드 경험치 지급 단계가 다시 실행되면 길드 경험치가 한 번 더 쌓였다(활동 포인트는 유저×일자 누적 차분이라 원래 멱등).
-- 이제 지급 단계는 키(GUILD_MISSION:E{수행 ID} · GUILD_MISSION:P{인스턴스 ID})로 지급하고, 같은 키의 지급은 아래 유니크 인덱스가
-- 한 번만 받는다. 지급을 되돌리면(완료 Saga 보상 · 완료한 수행 취소) 키를 "사용 끝" 값(키 뒤에 :R{행 ID})으로 바꾼다.
--
-- NULL 허용이다. 기존 행과 키 없는 지급은 NULL 로 남고, 롤링 배포 중 옛 서버도 NULL 로 쓴다. 부분 유니크 인덱스라 NULL 행은 인덱스에
-- 들어가지 않는다.
ALTER TABLE guild_experience_history
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(150);

COMMENT ON COLUMN guild_experience_history.idempotency_key IS '멱등 키 — 같은 지급을 한 번만 반영한다. 되돌리면 키 뒤에 :R{행 ID} 가 붙는다 (LUT-1025)';

CREATE UNIQUE INDEX IF NOT EXISTS uk_guild_exp_history_idempotency_key
    ON guild_experience_history (idempotency_key)
    WHERE idempotency_key IS NOT NULL;
