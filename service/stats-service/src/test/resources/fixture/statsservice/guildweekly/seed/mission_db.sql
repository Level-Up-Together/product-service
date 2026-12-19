-- LUT-1000 리허설용 최소 표 (mission_db). is_auto_completed 는 실제로는 NOT NULL 이지만 COALESCE 확인용으로 열어 둔다.
CREATE TABLE mission (
    id       BIGINT PRIMARY KEY,
    type     VARCHAR(20) NOT NULL,
    guild_id VARCHAR(255)
);
CREATE TABLE mission_participant (
    id         BIGINT PRIMARY KEY,
    mission_id BIGINT NOT NULL REFERENCES mission (id),
    user_id    VARCHAR(255) NOT NULL
);
CREATE TABLE mission_execution (
    id                BIGINT PRIMARY KEY,
    participant_id    BIGINT NOT NULL REFERENCES mission_participant (id),
    status            VARCHAR(20) NOT NULL,
    completed_at      TIMESTAMP(6),
    is_auto_completed BOOLEAN
);
CREATE TABLE daily_mission_instance (
    id                BIGINT PRIMARY KEY,
    participant_id    BIGINT NOT NULL REFERENCES mission_participant (id),
    status            VARCHAR(20) NOT NULL,
    completed_at      TIMESTAMP(6),
    is_auto_completed BOOLEAN
);
INSERT INTO mission (id, type, guild_id) VALUES
    (100, 'PERSONAL', NULL),
    (101, 'GUILD',    '1'),
    (102, 'GUILD',    '2'),
    (103, 'GUILD',    '4'),
    (104, 'GUILD',    '9'),
    (105, 'PERSONAL', '1'),
    (106, 'GUILD',    NULL),
    (107, 'GUILD',    ''),
    (108, 'GUILD',    '7'),
    (110, 'GUILD',    '6');
INSERT INTO mission_participant (id, mission_id, user_id) VALUES
    (1,  100, 'u-old-a'),
    (2,  100, 'u-two'),
    (3,  100, 'u-new'),
    (4,  100, 'u-excl'),
    (5,  100, 'u-ghost'),
    (6,  101, 'u-old-a'),
    (7,  101, 'u-two'),
    (8,  102, 'u-two'),
    (9,  102, 'u-test'),
    (10, 103, 'u-old-a'),
    (11, 103, 'u-left'),
    (12, 104, 'u-unlisted-first'),
    (13, 105, 'u-old-edge'),
    (14, 106, 'u-notold-edge'),
    (15, 107, 'u-notold-edge'),
    (16, 108, 'u-quick'),
    (17, 101, 'u-wd'),
    (18, 103, 'u-ghost'),
    (20, 102, 'u-attr-direct'),
    (21, 100, 'u-left-later'),
    (22, 110, 'u-nulljoin');
INSERT INTO mission_execution (id, participant_id, status, completed_at, is_auto_completed) VALUES
    -- u-old-a 개인 미션: 주 시작 경계(포함) · 주 끝 경계(제외) · 30일 시작 경계(포함) · 그 직전(제외)
    (1,  1,  'COMPLETED', '2026-12-06 15:00:00',        FALSE),
    (2,  1,  'COMPLETED', '2026-12-10 01:00:00',        TRUE),
    (3,  1,  'COMPLETED', '2026-12-13 15:00:00',        FALSE),
    (4,  1,  'COMPLETED', '2026-11-13 15:00:00',        FALSE),
    (5,  1,  'COMPLETED', '2026-11-13 14:59:59.999999', FALSE),
    (6,  1,  'COMPLETED', '2026-11-25 00:00:00',        NULL),
    (7,  1,  'PENDING',   NULL,                         FALSE),
    (8,  1,  'MISSED',    '2026-12-08 00:00:00',        FALSE),
    (30, 1,  'COMPLETED', '2026-12-06 14:59:59.999999', FALSE),
    (31, 1,  'COMPLETED', '2026-12-13 14:59:59.999999', TRUE),
    (9,  2,  'COMPLETED', '2026-11-30 00:00:00',        FALSE),
    -- 뺄 계정의 완료
    (10, 4,  'COMPLETED', '2026-12-07 00:00:00',        FALSE),
    (11, 4,  'COMPLETED', '2026-12-08 00:00:00',        FALSE),
    (12, 4,  'COMPLETED', '2026-12-09 00:00:00',        TRUE),
    (13, 5,  'COMPLETED', '2026-12-09 00:00:00',        FALSE),
    (14, 9,  'COMPLETED', '2026-12-08 00:00:00',        FALSE),
    (15, 17, 'COMPLETED', '2026-12-08 00:00:00',        FALSE),
    (16, 18, 'COMPLETED', '2026-12-08 00:00:00',        FALSE),
    -- 길드 미션
    (17, 6,  'COMPLETED', '2026-12-08 00:00:00',        FALSE),
    (18, 6,  'COMPLETED', '2026-12-09 00:00:00',        TRUE),
    (19, 7,  'COMPLETED', '2026-12-12 00:00:00',        FALSE),
    (20, 10, 'COMPLETED', '2026-12-09 00:00:00',        FALSE),
    (21, 11, 'COMPLETED', '2026-12-09 00:00:00',        TRUE),
    (22, 12, 'COMPLETED', '2026-12-10 00:00:00',        FALSE),
    (23, 13, 'COMPLETED', '2026-11-28 00:00:00',        FALSE),
    (24, 14, 'COMPLETED', '2026-12-08 00:00:00',        FALSE),
    (25, 15, 'COMPLETED', '2026-12-09 00:00:00',        FALSE),
    (26, 16, 'COMPLETED', '2026-12-11 00:00:00',        TRUE),
    (27, 20, 'COMPLETED', '2026-12-08 04:00:00',        FALSE),
    (28, 21, 'COMPLETED', '2026-11-22 00:00:00',        FALSE),
    (29, 22, 'COMPLETED', '2026-11-20 00:00:00',        FALSE);
INSERT INTO daily_mission_instance (id, participant_id, status, completed_at, is_auto_completed) VALUES
    (1, 3, 'COMPLETED', '2026-12-11 02:00:00', FALSE),
    (2, 6, 'COMPLETED', '2026-11-20 00:00:00', FALSE),
    (3, 7, 'COMPLETED', '2026-11-18 00:00:00', TRUE),
    (4, 8, 'COMPLETED', '2026-12-07 01:00:00', TRUE),
    (5, 8, 'MISSED',    NULL,                  FALSE),
    (6, 3, 'COMPLETED', '2026-12-13 15:00:00', NULL),
    (7, 3, 'MISSED',    '2026-12-09 00:00:00', FALSE);
