-- LUT-1000 리허설용 최소 표 (guild_db). created_at 은 실제로는 NOT NULL 이지만 NULL 처리 확인용으로 열어 둔다.
CREATE TABLE guild (
    id            BIGINT PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    is_active     BOOLEAN NOT NULL,
    is_banned     BOOLEAN NOT NULL,
    current_level INTEGER NOT NULL,
    total_point   INTEGER NOT NULL,
    created_at    TIMESTAMP(6) NOT NULL
);
CREATE TABLE guild_member (
    id         BIGINT PRIMARY KEY,
    guild_id   BIGINT NOT NULL REFERENCES guild (id),
    user_id    VARCHAR(255) NOT NULL,
    status     VARCHAR(20) NOT NULL,
    joined_at  TIMESTAMP(6),
    left_at    TIMESTAMP(6),
    created_at TIMESTAMP(6)
);
CREATE TABLE guild_member_daily_point (
    id         BIGINT PRIMARY KEY,
    guild_id   BIGINT NOT NULL,
    user_id    VARCHAR(255) NOT NULL,
    point_date DATE NOT NULL,
    points     INTEGER NOT NULL
);
INSERT INTO guild (id, name, is_active, is_banned, current_level, total_point, created_at) VALUES
    (1, '새벽 러닝 크루',     TRUE,  FALSE, 3, 420,  '2026-08-01 00:00:00'),
    (2, 'Book Club, Seoul',  TRUE,  TRUE,  2, 77,   '2026-08-10 00:00:00'),
    (3, '파운더 길드',        TRUE,  FALSE, 1, 0,    '2026-12-09 03:00:00'),
    (4, '빈 길드',            TRUE,  FALSE, 1, 12,   '2026-09-01 00:00:00'),
    (5, '다음 주 길드',       TRUE,  FALSE, 1, 0,    '2026-12-13 15:00:00'),
    (6, 'He said "go"',      TRUE,  FALSE, 5, 1000, '2026-07-01 00:00:00'),
    (7, '막 만든 길드',       TRUE,  FALSE, 1, 3,    '2026-12-10 05:00:00'),
    (8, '경계 길드',          TRUE,  FALSE, 1, 0,    '2026-12-13 14:59:59.999999'),
    (9, '해체된 길드',        FALSE, FALSE, 2, 55,   '2026-08-20 00:00:00');
INSERT INTO guild_member (id, guild_id, user_id, status, joined_at, left_at, created_at) VALUES
    -- 길드 1
    (1,  1, 'u-excl',           'ACTIVE', '2026-08-01 00:00:00.5',      NULL,                  '2026-08-01 00:00:00.5'),
    (2,  1, 'u-old-a',          'ACTIVE', '2026-10-02 00:00:00',        NULL,                  '2026-10-02 00:00:00'),
    (3,  1, 'u-two',            'ACTIVE', '2026-09-20 00:00:00',        NULL,                  '2026-09-20 00:00:00'),
    (4,  1, 'u-new',            'ACTIVE', '2026-12-09 01:00:00',        NULL,                  '2026-12-09 01:00:00'),
    (5,  1, 'u-unlisted-first', 'ACTIVE', '2026-12-10 01:00:00',        NULL,                  '2026-12-10 01:00:00'),
    (6,  1, 'u-old-edge',       'ACTIVE', '2026-11-13 00:00:00',        NULL,                  '2026-11-13 00:00:00'),
    (7,  1, 'u-tie',            'ACTIVE', '2026-12-08 06:00:00',        NULL,                  '2026-12-08 06:00:00'),
    (8,  1, 'u-exact7',         'ACTIVE', '2026-12-15 01:00:00',        NULL,                  '2026-12-15 01:00:00'),
    (9,  1, 'u-rejoin',         'ACTIVE', '2026-12-08 09:00:00',        NULL,                  '2026-10-05 00:00:00'),
    (10, 1, 'u-boundary-join',  'ACTIVE', '2026-12-13 15:00:00',        NULL,                  '2026-12-13 15:00:00'),
    (37, 1, 'u-rejoin-after',   'ACTIVE', '2026-12-16 00:00:00',        NULL,                  '2026-10-07 00:00:00'),
    -- 길드 2 (정지)
    (11, 2, 'u-two',            'ACTIVE', '2026-09-25 00:00:00',        NULL,                  '2026-09-25 00:00:00'),
    (12, 2, 'u-test',           'ACTIVE', '2026-08-11 00:00:00',        NULL,                  '2026-08-11 00:00:00'),
    (13, 2, 'u-wd',             'LEFT',   '2026-08-12 00:00:00',        '2026-12-15 01:00:00', '2026-08-12 00:00:00'),
    (14, 2, 'u-attr-direct',    'ACTIVE', '2026-12-08 03:00:00',        NULL,                  '2026-12-08 03:00:00'),
    (15, 2, 'u-notold-edge',    'ACTIVE', '2026-11-14 00:00:00',        NULL,                  '2026-11-14 00:00:00'),
    (16, 2, 'u-tie',            'ACTIVE', '2026-12-08 06:00:00',        NULL,                  '2026-12-08 06:00:00'),
    (17, 2, 'u-just-under',     'ACTIVE', '2026-12-14 23:59:59.999999', NULL,                  '2026-12-14 23:59:59.999999'),
    (18, 2, 'u-pre-week',       'ACTIVE', '2026-12-07 00:00:00',        NULL,                  '2026-12-07 00:00:00'),
    (19, 2, 'u-test-signup',    'ACTIVE', '2026-12-09 01:00:00',        NULL,                  '2026-12-09 01:00:00'),
    (20, 2, 'u-boundary-join',  'ACTIVE', '2026-12-06 15:00:00',        NULL,                  '2026-12-06 15:00:00'),
    (21, 2, 'u-left',           'LEFT',   '2026-11-01 00:00:00',        '2026-12-13 15:00:00', '2026-11-01 00:00:00'),
    -- 길드 3 (그 주에 만든 길드)
    (22, 3, 'u-founder',        'ACTIVE', '2026-12-09 03:00:00.5',      NULL,                  '2026-12-09 03:00:00.5'),
    -- 길드 4 (길드원 0명)
    (23, 4, 'u-left',           'LEFT',   '2026-12-08 00:00:00',        '2026-12-10 00:00:00', '2026-12-08 00:00:00'),
    (24, 4, 'u-ghost',          'ACTIVE', '2026-10-01 00:00:00',        NULL,                  '2026-10-01 00:00:00'),
    (25, 4, 'u-nulljoin',       'LEFT',   '2026-09-10 00:00:00',        NULL,                  '2026-09-10 00:00:00'),
    -- 길드 6
    (26, 6, 'u-nulljoin',       'ACTIVE', NULL,                         NULL,                  '2026-10-10 00:00:00'),
    (27, 6, 'u-left-later',     'LEFT',   '2026-11-21 00:00:00',        '2026-12-13 17:00:00', '2026-11-21 00:00:00'),
    (28, 6, 'u-old-edge',       'ACTIVE', '2026-11-15 00:00:00',        NULL,                  NULL),
    -- 기준 주 경계의 안쪽·바깥쪽: 주 끝 직전에 든 사람 · 주 끝 직전에 떠난 사람 · 주 시작 직전에 든 사람
    (34, 6, 'u-week-last',      'ACTIVE', '2026-12-13 14:59:59.999999', NULL,                  '2026-12-13 14:59:59.999999'),
    (35, 6, 'u-new',            'LEFT',   '2026-11-05 00:00:00',        '2026-12-13 14:59:59.999999', '2026-11-05 00:00:00'),
    (36, 6, 'u-pre-week',       'ACTIVE', '2026-12-06 14:59:59.999999', NULL,                  '2026-12-06 14:59:59.999999'),
    -- 길드 7 (그 주에 만든 길드 — 만든 사람 판정 경계)
    (29, 7, 'u-founder2',       'ACTIVE', '2026-12-10 05:01:00',        NULL,                  '2026-12-10 05:01:00'),
    (30, 7, 'u-quick',          'ACTIVE', '2026-12-10 05:01:00.000001', NULL,                  '2026-12-10 05:01:00.000001'),
    -- 길드 9 (해체) · 길드 5 (기준 주 뒤에 만든 길드)
    (31, 9, 'u-unlisted-first', 'ACTIVE', '2026-12-09 01:00:00',        NULL,                  '2026-12-09 01:00:00'),
    (32, 9, 'u-old-a',          'ACTIVE', '2026-08-21 00:00:00',        NULL,                  '2026-08-21 00:00:00'),
    (33, 5, 'u-newguild5',      'ACTIVE', '2026-12-14 00:00:00',        NULL,                  '2026-12-14 00:00:00');
INSERT INTO guild_member_daily_point (id, guild_id, user_id, point_date, points) VALUES
    (1,  1, 'u-old-a',          '2026-12-07', 6),
    (2,  1, 'u-old-a',          '2026-12-13', 3),
    (3,  1, 'u-old-a',          '2026-12-06', 5),
    (4,  1, 'u-old-a',          '2026-12-14', 4),
    (5,  1, 'u-excl',           '2026-12-08', 6),
    (6,  1, 'u-two',            '2026-12-09', 2),
    (7,  2, 'u-two',            '2026-12-10', 1),
    (8,  2, 'u-test',           '2026-12-10', 4),
    (9,  4, 'u-left',           '2026-12-08', 2),
    (10, 4, 'u-ghost',          '2026-12-09', 6),
    (11, 9, 'u-unlisted-first', '2026-12-10', 3),
    (12, 7, 'u-quick',          '2026-12-11', 1);
