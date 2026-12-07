-- LUT-873: 닉네임 중복을 대소문자 구분 없이 막는다 (kiki 가 있으면 Kiki 로 가입할 수 없다).
-- 서비스 검사(existsByNicknameIgnoreCase)만으로는 동시에 들어온 가입·변경 두 건이 모두 통과할 수 있어 DB 가 마지막에 막는다.
--   * 탈퇴 유저는 닉네임이 모두 '탈퇴한 사용자' 라 제외한다.
--   * 이 파일을 적용하는 시점에 이미 있는 중복(운영의 kiki / Kiki)은 정리하지 않는다 — 같은 닉네임 중 먼저 가입한 유저만 인덱스에 두고,
--     나중에 가입한 유저는 인덱스에서 뺀다(그 유저 ID 를 조건에 넣는다). 중복이 없는 DB(dev)는 조건 없이 만들어진다.
DO $$
DECLARE
    excluded_ids text;
BEGIN
    SELECT string_agg(quote_literal(id), ', ' ORDER BY id)
      INTO excluded_ids
      FROM (SELECT id,
                   row_number() OVER (PARTITION BY lower(nickname) ORDER BY created_at, id) AS rn
              FROM users
             WHERE nickname IS NOT NULL
               AND status <> 'WITHDRAWN') ranked
     WHERE rn > 1;

    EXECUTE 'CREATE UNIQUE INDEX IF NOT EXISTS uk_users_nickname_lower ON users (lower(nickname))'
         || ' WHERE nickname IS NOT NULL AND status <> ''WITHDRAWN'''
         || CASE
                WHEN excluded_ids IS NULL THEN ''
                ELSE ' AND id NOT IN (' || excluded_ids || ')'
            END;
END $$;
