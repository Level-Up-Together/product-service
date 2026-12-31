-- LUT-1025: 경험치 지급 멱등 키 — 같은 지급이 두 번 반영되지 않게 한다 (미션 완료 Saga 1단계).
-- 완료 Saga 의 지급 단계는 실패하면 최대 2회 다시 실행된다. 지급은 커밋됐는데 그 뒤에 호출이 실패하면 재시도가 경험치를 한 번 더 줬다.
-- 이제 지급 단계는 키(MISSION_COMPLETE:E{수행 ID} · MISSION_COMPLETE:P{인스턴스 ID} · MILESTONE:{유저}:{날짜}:{3|5})로 지급하고,
-- 같은 키의 지급은 아래 유니크 인덱스가 한 번만 받는다. 지급을 되돌리면(완료 Saga 보상 · 완료한 수행 취소) 키를 "사용 끝" 값
-- (키 뒤에 :R{행 ID})으로 바꾼다 — 같은 수행은 다시 완료될 수 있어서, 되돌린 뒤에는 같은 키로 다시 지급돼야 한다.
--
-- 두 칸 모두 NULL 허용이다. 기존 행과 키 없는 지급(출석 · 업적 보상 등)은 NULL 로 남고, 롤링 배포 중 옛 서버도 NULL 로 쓴다.
-- 부분 유니크 인덱스라 NULL 행은 인덱스에 들어가지 않는다 — 기존 데이터 정리가 필요 없고, 만들 때 표를 한 번 훑기만 한다.
ALTER TABLE experience_history
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(150);

-- 그 지급에서 누적 마이너스 경험치(미션 취소로 생긴 빚)를 갚느라 덜 받은 양. 같은 키의 지급이 다시 불렸을 때 그때 결과를 돌려주고,
-- 되돌릴 때 갚은 양을 다시 마이너스로 돌려놓는 데 쓴다. 예전엔 Saga 의 메모리 값으로만 있었다.
ALTER TABLE experience_history
    ADD COLUMN IF NOT EXISTS exp_deducted INTEGER;

COMMENT ON COLUMN experience_history.idempotency_key IS '멱등 키 — 같은 지급을 한 번만 반영한다. 되돌리면 키 뒤에 :R{행 ID} 가 붙는다 (LUT-1025)';
COMMENT ON COLUMN experience_history.exp_deducted IS '이 지급에서 갚은 누적 마이너스 경험치 (LUT-1025)';

CREATE UNIQUE INDEX IF NOT EXISTS uk_exp_history_idempotency_key
    ON experience_history (idempotency_key)
    WHERE idempotency_key IS NOT NULL;
