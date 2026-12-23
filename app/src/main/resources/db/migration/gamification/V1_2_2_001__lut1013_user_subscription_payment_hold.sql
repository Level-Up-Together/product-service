-- LUT-1013: 결제 보류 표시 — 스토어가 결제 실패로 혜택을 멈춘 채 결제를 기다리는 상태(Google 계정 보류 / iOS 결제 재시도).
-- 예전엔 이 상태가 그냥 만료(EXPIRED)와 구분되지 않아, 결제가 거절된 사용자에게 "결제 수단을 확인해 주세요" 를 안내할 수 없었다.
-- 안내용 표시일 뿐 권한 판정·원장·KPI 에는 쓰지 않는다(권한은 지금처럼 expires_at·grace_period_expires_at 로 계산한다).
-- 새 컬럼은 FALSE 로 시작한다. 이미 보류 중인 행은 그 유저가 앱을 열 때 자가 치유(스토어 재조회)가 맞춘다 — 기동 시점 백필은 두지 않는다.
-- 상수 DEFAULT 의 ADD COLUMN 은 PostgreSQL 11+ 에서 메타데이터만 바꿔 잠금이 짧다. 롤링 배포 중 옛 코드의 INSERT 는 DEFAULT 로 채워진다.
ALTER TABLE user_subscription
    ADD COLUMN IF NOT EXISTS payment_hold BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN user_subscription.payment_hold IS '결제 보류 — 스토어가 결제 실패로 혜택을 멈추고 결제를 기다리는 중 (Google 계정 보류·iOS 결제 재시도, LUT-1013)';
