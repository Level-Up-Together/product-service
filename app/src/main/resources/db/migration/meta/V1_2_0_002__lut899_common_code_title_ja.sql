-- LUT-899: 공통 코드 일본어 제목 채우기.
--
-- code_title_ja 칸은 일본어 추가 때(SQL 레포 260507_backup/.../V006) 이미 만들어졌지만 값은 하나도 없었다(dev 0/45, 2026-12-03).
-- 그때 응답 DTO(platform CommonCodeDto)에 일본어가 빠져 일본어 사용자에게 한국어가 보였다 — DTO 는 같은 티켓에서 고친다.
-- 칸이 없는 환경도 있을 수 있어 IF NOT EXISTS 로 한 번 더 둔다(있으면 아무 일도 안 한다).
ALTER TABLE common_code ADD COLUMN IF NOT EXISTS code_title_ja VARCHAR(50);
COMMENT ON COLUMN common_code.code_title_ja IS '일본어 제목 (LUT-899)';

-- dev 의 45행 기준. id 와 code_name 이 둘 다 맞는 행만, 일본어가 비어 있을 때만 채운다(운영자가 넣은 값은 덮지 않는다).
-- 여기 없는 코드(운영에만 있는 코드)는 비어 남고 화면에는 한국어로 나온다.
-- 문구는 Claude 가 썼다 — 검수가 필요하면 새 마이그레이션 또는 SQL 레포 스크립트로 고친다(이 파일은 적용 뒤 고치지 않는다).
UPDATE common_code AS c
SET code_title_ja = v.title_ja
FROM (VALUES
    ('EX',   'EXECUTION_STATUS',         '実行状態'),
    ('EX01', 'PENDING',                  '待機中'),
    ('EX02', 'IN_PROGRESS',              '進行中'),
    ('EX03', 'COMPLETED',                '完了'),
    ('EX04', 'MISSED',                   '未実行'),
    ('FS',   'FRIENDSHIP_STATUS',        'フレンド状態'),
    ('FS01', 'PENDING',                  '承認待ち'),
    ('FS02', 'ACCEPTED',                 '承認済み'),
    ('FS03', 'REJECTED',                 '拒否済み'),
    ('FS04', 'BLOCKED',                  'ブロック中'),
    ('G',    'GUILD',                    'ギルド'),
    ('G001', 'GUILD_VISIBILITY_PUBLIC',  '公開'),
    ('G002', 'GUILD_VISIBILITY_PRIVATE', '非公開'),
    ('G003', 'GUILD_ROLE_MASTER',        'ギルドマスター'),
    ('G004', 'GUILD_ROLE_ADMIN',         '管理者'),
    ('G005', 'GUILD_ROLE_MEMBER',        'メンバー'),
    ('GR',   'GUILD_MEMBER_ROLE',        'ギルドメンバーの役割'),
    ('GR01', 'MASTER',                   'ギルドマスター'),
    ('GR02', 'SUB_MASTER',               'サブマスター'),
    ('GR03', 'MEMBER',                   'ギルドメンバー'),
    ('GS',   'GUILD_MEMBER_STATUS',      'ギルドメンバーの状態'),
    ('GS01', 'ACTIVE',                   'アクティブ'),
    ('GS02', 'LEFT',                     '脱退'),
    ('GS03', 'KICKED',                   '追放'),
    ('M',    'MEMBER',                   '会員'),
    ('M001', 'MEMBER_STATUS_ACTIVE',     'アクティブ'),
    ('M002', 'MEMBER_STATUS_INACTIVE',   '非アクティブ'),
    ('M003', 'MEMBER_STATUS_SUSPENDED',  '利用停止'),
    ('M004', 'MEMBER_STATUS_WITHDRAWN',  '退会'),
    ('MS',   'MISSION_STATUS',           'ミッション状態'),
    ('MS01', 'DRAFT',                    '作成中'),
    ('MS02', 'OPEN',                     '募集中'),
    ('MS03', 'IN_PROGRESS',              '進行中'),
    ('MS04', 'COMPLETED',                '完了'),
    ('MS05', 'CANCELLED',                'キャンセル済み'),
    ('N',    'NOTI',                     '通知'),
    ('N001', 'NOTI_TYPE_FRIEND',         'フレンド'),
    ('N002', 'NOTI_TYPE_GUILD',          'ギルド'),
    ('N003', 'NOTI_TYPE_MISSION',        'ミッション'),
    ('N004', 'NOTI_TYPE_SYSTEM',         'システム'),
    ('S',    'SYS',                      'システム'),
    ('S001', 'SYS_STATUS_ON',            '有効'),
    ('S002', 'SYS_STATUS_OFF',           '無効'),
    ('S003', 'SYS_MODE_NORMAL',          '通常'),
    ('S004', 'SYS_MODE_MAINTENANCE',     'メンテナンス')
) AS v(id, code_name, title_ja)
WHERE c.id = v.id
  AND c.code_name = v.code_name
  AND (c.code_title_ja IS NULL OR c.code_title_ja = '');
