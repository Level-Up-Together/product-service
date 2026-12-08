\echo === stats_db: counting rows for :'uid' ===

SELECT 'user_daily_activity' tbl, COUNT(*) cnt FROM user_daily_activity WHERE user_id = :'uid';
SELECT 'user_daily_language' tbl, COUNT(*) cnt FROM user_daily_language WHERE user_id = :'uid';
SELECT 'first_day_retention' tbl, COUNT(*) cnt FROM first_day_retention WHERE user_id = :'uid';
