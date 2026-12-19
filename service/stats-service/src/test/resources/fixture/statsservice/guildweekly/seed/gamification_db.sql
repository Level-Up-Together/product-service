-- LUT-1000 리허설용 최소 표 (gamification_db).
CREATE TABLE attendance_record (
    id              BIGINT PRIMARY KEY,
    user_id         VARCHAR(255) NOT NULL,
    attendance_date DATE NOT NULL
);
INSERT INTO attendance_record (id, user_id, attendance_date) VALUES
    (1,  'u-old-a',       '2026-12-07'),
    (2,  'u-old-a',       '2026-12-10'),
    (3,  'u-old-a',       '2026-11-20'),
    (4,  'u-two',         '2026-12-13'),
    (5,  'u-two',         '2026-11-13'),
    (6,  'u-old-edge',    '2026-11-14'),
    (7,  'u-notold-edge', '2026-11-20'),
    (8,  'u-excl',        '2026-12-08'),
    (9,  'u-new',         '2026-12-14'),
    (10, 'u-left-later',  '2026-12-01'),
    (11, 'u-ghost',       '2026-12-09'),
    (12, 'u-rejoin',      '2026-12-06'),
    (13, 'u-tie',         '2026-12-08'),
    (14, 'u-quick',       '2026-12-11'),
    (15, 'u-founder',     '2026-12-09'),
    (16, 'u-attr-direct', '2026-12-07'),
    (17, 'u-left',        '2026-12-09'),
    (18, 'u-pre-week',    '2026-12-12');
