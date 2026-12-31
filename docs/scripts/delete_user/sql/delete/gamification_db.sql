-- gamification_db: 업적 + 칭호 + 경험치 + 출석 + MVP + 시즌 보상 + 상점/인벤토리 + 다이아 잔액·원장 + 스티펜드 + 아이템 푸시 로그 + 좋아요 주기 기록 + 아바타
-- ⚠ 결제 기록은 지우지 않는다 (LUT-691 결정 2026-11-02, 회계·환불 대응 근거):
--   user_subscription · subscription_payment_history · diamond_bundle_purchase 는 user_id 를 그대로 둔 채 보존한다.
--   (users 행이 사라져도 이 표들은 FK 가 없어 남는다. 스토어 키 유니크 제약은 유지되어 같은 스토어 구독을 다른 계정이
--    이어받는 규칙(LUT-507)도 그대로 동작한다.)
--   user_diamond(잔액)·diamond_history(재화 원장)는 지운다 — 구매 사실은 diamond_bundle_purchase 에 남는다.
--   선물 원장(LUT-887) shop_gift · shop_gift_funding 도 지우지 않는다 — 보낸 사람의 결제가 환불되면 이 표로 받는 사람의
--   아이템을 회수한다(보낸 사람·받는 사람 어느 쪽이 지워져도 상대방 쪽 기록이다). 선물 제한(shop_gift_restriction·_log)은 지운다.
--   아바타(몸이 있는 "내 아바타")는 구성·가진 부위·구매 기록을 모두 지운다 — 아바타 구매(avatar_purchase)는 다이아를 쓴
--   기록이지 실결제 기록이 아니다. 프로필 상점의 보유(user_item)·다이아 원장(diamond_history)을 지우는 것과 같은 쪽이고,
--   실결제 사실은 diamond_bundle_purchase 에 남는다. 아바타 구매 기록에 기대는 회수·환불 처리도 없다.
-- 사용법: psql -v ON_ERROR_STOP=1 -v uid=<USER-UUID> -f gamification_db.sql

\echo === gamification_db: deleting data for :'uid' ===

BEGIN;

DELETE FROM user_achievement          WHERE user_id = :'uid';
DELETE FROM user_title                WHERE user_id = :'uid';
DELETE FROM user_stats                WHERE user_id = :'uid';
DELETE FROM user_experience           WHERE user_id = :'uid';
DELETE FROM user_category_experience  WHERE user_id = :'uid';
DELETE FROM experience_history        WHERE user_id = :'uid';
DELETE FROM attendance_record         WHERE user_id = :'uid';
DELETE FROM season_reward_history     WHERE user_id = :'uid';
DELETE FROM daily_mvp_history         WHERE user_id = :'uid';
DELETE FROM daily_mvp_category_stats  WHERE user_id = :'uid';
-- LUT-691 추가 (상점·다이아·구독 부가 데이터)
DELETE FROM item_push_send_log        WHERE user_id = :'uid';
DELETE FROM item_grant                WHERE user_id = :'uid';
DELETE FROM user_item                 WHERE user_id = :'uid';
DELETE FROM diamond_history           WHERE user_id = :'uid';
DELETE FROM user_diamond              WHERE user_id = :'uid';
DELETE FROM subscription_stipend      WHERE user_id = :'uid';
-- LUT-887 추가 (선물 제한 — 선물 원장 shop_gift·shop_gift_funding 은 보존)
DELETE FROM shop_gift_restriction_log WHERE user_id = :'uid';
DELETE FROM shop_gift_restriction     WHERE user_id = :'uid';
-- LUT-890 추가 (좋아요 주기 기록 — 누른 사람 기준. 누른 대상의 주인이 지워져도 남의 기록이라 건드리지 않는다)
DELETE FROM like_given_log            WHERE user_id = :'uid';
DELETE FROM practice_shield_log       WHERE user_id = :'uid';
-- 아바타 — 순서를 지킨다: 입은 부위 → 아바타 행(입은 부위가 아바타 행을 가리킨다),
--   가진 부위 → 구매 기록(가진 부위의 purchase_id 가 구매 기록을 가리킨다)
DELETE FROM user_avatar_slot          WHERE user_id = :'uid';
DELETE FROM user_avatar               WHERE user_id = :'uid';
DELETE FROM user_avatar_part          WHERE user_id = :'uid';
DELETE FROM avatar_purchase           WHERE user_id = :'uid';
-- 보존: user_subscription / subscription_payment_history / diamond_bundle_purchase / shop_gift / shop_gift_funding (위 주석 참고)

COMMIT;

\echo === gamification_db: done ===
