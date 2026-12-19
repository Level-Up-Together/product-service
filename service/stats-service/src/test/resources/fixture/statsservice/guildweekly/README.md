# 길드 주간 성과 견본

`GuildWeeklyGoldenTest` 가 쓰는 견본이다. 운영 집계 스크립트(SQL 레포 `queries/utils/psql/guild_weekly_report/`)와
`GET /api/internal/guild-stats/weekly` 가 같은 원천에서 같은 숫자를 내는지 본다. 기준 주는 2026-12-07(월) ~ 2026-12-13(일)이다.

| 파일 | 무엇 | 만든 방법 |
|---|---|---|
| `seed/*.sql` | DB 4개(user·guild·mission·gamification)의 최소 표와 행 | 손으로 썼다. 쿼리가 읽는 칸만 있고 실제 스키마가 아니다 |
| `raw/*.csv` | 스크립트의 SQL 6개(`01`~`06_*.sql`) 결과 = `merge_guild_weekly.py` 의 입력 | 로컬 임시 PostgreSQL 에 `seed/` 를 넣고 원본 `.sql` 파일을 `psql --csv` 로 돌렸다 |
| `excluded.txt` | 제외 목록(한 줄에 ID 하나) | 손으로 썼다 |
| `expected/*.csv` | 스크립트가 만든 CSV 2개 = 정답 | `raw/` 에 `merge_guild_weekly.py --out-dir` 를 돌렸다 |

`expected/` 는 손으로 고치지 않는다. 규칙이 바뀌면 스크립트를 먼저 고치고 아래 순서로 다시 만든다.

## 다시 만들기

```bash
SQL=../level-up-together-sql/queries/utils/psql/guild_weekly_report
FIX=service/stats-service/src/test/resources/fixture/statsservice/guildweekly
PG=$(mktemp -d)   # 끝나면 지운다

initdb -D "$PG/data" -U fixture -A trust -E UTF8 --locale=C
printf "listen_addresses = '127.0.0.1'\nport = 54850\nunix_socket_directories = ''\n" >> "$PG/data/postgresql.conf"
pg_ctl -D "$PG/data" -l "$PG/pg.log" -w start
export PGHOST=127.0.0.1 PGPORT=54850 PGUSER=fixture
for db in user_db guild_db mission_db gamification_db; do
    psql -X -q -d postgres -c "CREATE DATABASE $db"
    psql -X -q -v ON_ERROR_STOP=1 -d "$db" -f "$FIX/seed/$db.sql"
done

run() { psql -X -q --csv -v ON_ERROR_STOP=1 -v week_start=2026-12-07 -d "$1" -f "$SQL/$2" > "$FIX/raw/$3.csv"; }
run user_db         01_user_db_users.sql              users
run guild_db        02_guild_db_guilds.sql            guilds
run guild_db        03_guild_db_members.sql           members
run guild_db        04_guild_db_points.sql            points
run mission_db      05_mission_db_completions.sql     completions
run gamification_db 06_gamification_db_attendance.sql attendance

python3 -I "$SQL/merge_guild_weekly.py" --env fixture --week-start 2026-12-07 \
    --raw-dir "$FIX/raw" --excluded "$FIX/excluded.txt" --out-dir "$FIX/expected"

pg_ctl -D "$PG/data" -m fast stop && rm -rf "$PG"
```

스크립트는 뺀 계정 수를 CSV 가 아니라 화면에 찍는다. 이 견본에서 찍힌 줄은 아래와 같고, 테스트는 이 세 값을 그대로 견준다.

```
- 대상 유저 23명 (기준일까지 가입, 뺄 계정 제외) — 뺀 계정: 제외 목록 2 · 테스트 계정 3 · 탈퇴 4
```

## 원천 리더의 SQL 을 고쳤을 때

리더의 `GUILD_WEEKLY_*` 상수는 PostgreSQL 전용 문법이라 H2 테스트가 없다. 위처럼 DB 를 띄운 뒤 상수의 SQL 글을 파일로 옮겨
`psql --csv -v weekStart="'2026-12-07'" -f <파일>` 로 돌린다(`:weekStart` 가 psql 변수로 바뀐다). 결과가 `raw/` 의 같은 이름
CSV 와 한 글자도 다르지 않아야 한다. 다른 주(`2026-11-30`·`2026-12-14` 등)도 원본 파일과 나란히 돌려 견준다.

## 견본에 든 경우

- **뺄 계정**: `u-excl`(제외 목록) · `u-excl-test`(제외 목록 + 테스트 계정 → 제외 목록으로 센다) · `u-test`·`u-test-signup`(테스트 계정) ·
  `u-test-wd`(테스트 계정 + 탈퇴 → 테스트 계정으로 센다) · `u-wd`·`u-wd-status`·`u-wd-at`·`u-wd-signup`(탈퇴) ·
  `u-ghost`(user_db 에 없는 ID) · `u-after`(기준 주 뒤에 가입) · `u-not-in-db`(제외 목록에만 있는 ID)
- **길드**: 2 = 정지 + 쉼표가 든 이름 · 3·7 = 그 주에 만든 길드 · 4 = 길드원 0명(길드원이 아닌 사람의 길드 미션·포인트는 있다) ·
  6 = 큰따옴표가 든 이름 · 8 = 가입 행이 없는 길드 · 5(기준 주 뒤에 만듦)·9(해체) = 표에 없는 길드
- **길드원**: `u-two`(두 길드) · `u-left`(그 주에 들었다가 떠남, 다른 길드는 기준일 끝 정각에 떠남) · `u-new`(그 주에 듦) ·
  `u-rejoin`(다시 가입 → 새 길드원) · `u-rejoin-after`(기준일 뒤에 다시 가입 → 길드원 아님) · `u-nulljoin`(`joined_at` 없음) ·
  `u-boundary-join`·`u-week-last`·`u-pre-week`(주 경계 정각과 그 직전)
- **31일+ 재방문 경계**: `u-old-edge`(가입일 = 기준일 − 31일 → 분모에 든다) · `u-notold-edge`(하루 뒤 → 안 든다)
- **데려온 가입**: `u-just-under`(7일에서 1마이크로초 모자람 → 센다) · `u-exact7`(정확히 7일 → 세지 않는다) ·
  `u-founder`·`u-founder2`(길드를 만든 사람) · `u-quick`(길드 생성 뒤 1분 1마이크로초 → 만든 사람 아님) ·
  `u-unlisted-first`·`u-newguild5`(첫 길드가 표에 없다) · `u-tie`(같은 시각에 두 길드 → 번호가 작은 쪽) · `u-week-first`(길드 없음)
- **미션 완료**: 주·30일 경계의 정각과 그 직전 · 4시간 자동 종료 · `is_auto_completed` NULL · 길드원이 아닌 사람(`u-old-a` → 길드 4)과
  떠난 사람(`u-left`)이 완료한 길드 미션 · 표에 없는 길드(9)의 길드 미션 · `type` 이 GUILD 가 아닌데 `guild_id` 가 있는 미션 ·
  `guild_id` 가 NULL·빈 글자인 길드 미션
