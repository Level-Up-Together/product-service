# 사용자 데이터 일괄 삭제 스크립트

특정 사용자의 데이터를 10개 DB(product 9개 + `admin_db`)에서 일괄 삭제합니다. `meta_db` 는 유저 데이터가 없습니다. **결제 기록 3표(`user_subscription`·`subscription_payment_history`·`diamond_bundle_purchase`)는 지우지 않습니다**(LUT-691 결정 2026-11-02 — 회계·환불 대응 근거). 평상시 탈퇴는 `MyPageService.withdrawUser` 의 익명화(soft delete)이고, 이 스크립트는 완전 삭제가 꼭 필요할 때만 쓴다.

> ⚠️ **주의**: 모든 옵션은 destructive 작업입니다. dev에서 검증 후 prod에 적용하고, 실행 전 `--dry-run`으로 영향 범위를 반드시 확인하세요.

## 디렉토리 구조

```
docs/scripts/delete_user/
├── README.md
├── delete_user.sh                # 통합 실행 스크립트
└── sql/
    ├── delete/                   # 실제 삭제용 (BEGIN/COMMIT 포함)
    │   ├── user_db.sql
    │   ├── mission_db.sql
    │   ├── guild_db.sql
    │   ├── chat_db.sql
    │   ├── feed_db.sql
    │   ├── notification_db.sql
    │   ├── gamification_db.sql
    │   ├── stats_db.sql
    │   ├── tower_db.sql
    │   └── admin_db.sql
    └── count/                    # 사전 검증용 (영향 row 수 출력)
        ├── user_db.sql
        ├── mission_db.sql
        ├── ...
        ├── tower_db.sql
        └── admin_db.sql
```

## 영향 범위 (DB별 테이블)

| DB | 테이블 | 매칭 컬럼 |
|---|---|---|
| **user_db** | `users`, `friendship`, `user_term_agreements`, `user_blacklist`, `daily_mvp_exclusion`, `user_ui_preference` | `id`, `user_id` + **`friend_id`(양방향)** |
| **mission_db** | `mission`(→ participant·execution·instance·image 는 FK CASCADE), `mission_template`, `mission_participant`, `mission_comment`, `mission_idempotency_key`, `mission_state_history`(FK 없음 — 직접 삭제) | `creator_id`, `user_id`, `triggered_by` |
| **guild_db** | `guild_member`, `guild_member_daily_point`, `guild_invitation`, `guild_post`, `guild_post_comment`, `guild_join_request`(requester 행 삭제 · `processed_by` 는 NULL), `guild_experience_history`(`contributor_id` 를 NULL — 길드 이력은 보존), `guild_master_succession`(마스터 자동 승계 기록 — 앞선 마스터·새 마스터인 행) | `user_id`, `inviter_id/invitee_id`, `author_id`, `requester_id`, `previous_master_id/new_master_id`, (NULL) `processed_by`·`contributor_id` |
| **chat_db** | `guild_chat_participant`, `guild_chat_read_status`, `guild_chat_message`, `guild_direct_conversation`, `guild_direct_message` | `user_id`, `sender_id`, `user_id_1/2` |
| **feed_db** | `activity_feed`, `feed_comment`, `feed_like`, `feed_comment_like` | `user_id` |
| **notification_db** | `notification`, `notification_preference`, `device_token` · **보존**: 어드민 푸시 발송 이력 `admin_push_campaign`(LUT-508 — 일부 대상 발송이면 `target_user_ids` JSON 에 user_id 가 남는다) | `user_id` |
| **gamification_db** | `user_experience`, `user_stats`, `user_title`, `user_achievement`, `user_category_experience`, `experience_history`, `attendance_record`, `season_reward_history`, `daily_mvp_history`, `daily_mvp_category_stats`, `user_item`, `item_grant`, `item_push_send_log`, `user_diamond`, `diamond_history`, `subscription_stipend`, `shop_gift_restriction`, `shop_gift_restriction_log`(LUT-887), `like_given_log`(LUT-890 — 누른 사람 기준), `practice_shield_log`(LUT-924), 아바타 `user_avatar`·`user_avatar_slot`(구성)·`user_avatar_part`(가진 부위)·`avatar_purchase`(다이아로 산 기록) · **보존**: `user_subscription`, `subscription_payment_history`, `diamond_bundle_purchase`, 선물 원장 `shop_gift`·`shop_gift_funding`(LUT-887 — 결제 환불 때 받는 사람 아이템을 회수하는 근거, `sender_id`·`recipient_id`) | `user_id` |
| **stats_db** | `user_daily_activity`, `user_daily_language`(LUT-900), `first_day_retention`(LUT-779) (스냅샷 표는 집계라 유저 행 없음 — 과거 DAU 를 맞추려면 `kpi/rebuild`) | `user_id` |
| **tower_db** | `tower_occupant`(빈 `tower_instance` 는 닫음), `tower_user_state`, `tower_mission_seat`, `tower_floor_visit`, `tower_chat_log`, `tower_npc_entry`(→ 그 글에 달린 신고는 FK CASCADE) · **보존**: 신고 이력 `tower_visitor_report`, `tower_npc_entry_report` | `user_id`, (보존) `reporter_user_id`·`reporter_key = 'u:{uid}'` |
| **admin_db** | `customer_inquiry`, `featured_player`, (선택) `content_report` | `user_id`, `reporter_id`, `target_user_id` |
| meta_db | (해당 없음) | - |

2026-11-02(LUT-691) 전 엔티티 대조로 현행화했다(84개 엔티티·9개 DB). 2026-12-08 에 tower_db(LUT-629~)·stats_db(LUT-779·900) 빠진 표를 채웠다(엔티티 111개·10개 DB). 2026-12-31 에 gamification_db 의 아바타 4표를 더했다. 새 유저 표를 만들면 해당 DB 의 `count/`·`delete/` 두 파일에 같이 넣을 것. 남는 흔적: 다른 사용자 행에 복사된 닉네임·프로필 스냅샷(채팅·피드·미션 댓글·MVP 이력)은 그 행이 남는 한 유지되고, 피드·댓글의 `like_count`/`comment_count` 비정규화 값은 갱신되지 않는다. `meta_db.content_translation` 의 번역 캐시는 user_id 로 못 찾는다 — 이 스크립트가 원문 글을 지우면 그 번역문은 매일 04:30 KST 원문 없는 번역문 정리(LUT-947)가 지운다(탈퇴처럼 글이 남으면 번역문도 남는다).

### 정책 결정이 필요한 항목 (기본 미삭제)

| 항목 | 위치 | 기본 동작 |
|---|---|---|
| **길드 마스터인 길드** | `guild_db.guild.master_id` | 미삭제 — `delete/guild_db.sql`이 사전에 해당 길드 목록 출력 → 마스터 위임/통째 삭제/보존 중 수동 결정. 그대로 두면 출석 기록이 지워진 마스터라 길드 마스터 자동 승계 배치가 예고한 뒤 7일 뒤 활동한 길드원에게 넘긴다(넘겨받을 길드원이 없으면 그대로 남는다) |
| **신고 이력** | `admin_db.content_report` (reporter_id, target_user_id) · `tower_db.tower_visitor_report`(reporter_user_id) · `tower_db.tower_npc_entry_report`(reporter_key `u:{uid}`) | 미삭제 — 감사용 보존 권장. 필요 시 `delete/admin_db.sql`·`delete/tower_db.sql` 의 주석 해제. NPC 글 신고를 지워도 글의 `report_count` 는 그대로다 |
| **결제 기록** | `gamification_db.user_subscription`·`subscription_payment_history`·`diamond_bundle_purchase` | **미삭제(결정 완료, LUT-691 2026-11-02)** — 회계·환불·스토어 분쟁 대응 근거. `user_id` 는 그대로 남지만 users 행이 없어 사람을 특정할 수 없다. 스토어 키 유니크 제약도 유지돼 같은 스토어 구독을 다른 계정이 이어받는 규칙(LUT-507)이 그대로 동작한다. `user_diamond`·`diamond_history` 는 지운다(구매 사실은 `diamond_bundle_purchase` 에 남는다) |
| **아바타 보유·구매 기록** | `gamification_db.user_avatar_part`·`avatar_purchase` (+ 구성 `user_avatar`·`user_avatar_slot`) | **삭제** — 아바타 구매는 다이아를 쓴 기록이지 실결제 기록이 아니다. 프로필 상점의 보유(`user_item`)·다이아 원장(`diamond_history`)을 지우는 것과 같은 쪽에 뒀다(실결제 사실은 `diamond_bundle_purchase` 에 남는다. 아바타 구매 기록에 기대는 환불·회수 처리는 없다). 지우는 순서는 입은 부위 → 아바타 행, 가진 부위 → 구매 기록(외래 키). 지우면 어드민 아바타 통계(요청 때 집계)의 지난 기간 판매 수·구매 이력에서도 그 유저의 것이 빠진다. 참고: 평상시 **탈퇴**는 아바타 구성만 지우고 가진 부위·구매 기록은 남긴다 |

## 환경별 DB 위치

| 환경 | DB 종류 | 접속 방법 |
|---|---|---|
| **dev** | **온프레미스 PostgreSQL** | 사내망에서 직접 접근 (또는 VPN) |
| **prod** | AWS RDS PostgreSQL | EC2(`lut-ec2-1` 또는 `lut-ec2-2`) 안에서 / SSH 터널 / SSM |

스크립트의 환경변수 `DB_HOST` 한 개로 양쪽 모두 대응합니다 (`RDS_HOST`도 backward-compatible alias로 허용).

## 사용법

### 1. dev (온프레미스 DB)

사내망에서 직접 접근하거나 VPN 연결 후:

```bash
# 1) 사전 검증 (dry-run)
PGPASSWORD='<dev-password>' \
DB_HOST='<dev-db-host>' DB_USER='lut' \
  ./delete_user.sh abc-123-uuid --dry-run

# 2) 실제 삭제 (DELETE 프롬프트 확인)
PGPASSWORD='<dev-password>' DB_HOST='<dev-db-host>' \
  ./delete_user.sh abc-123-uuid

# 3) 자동화 — 프롬프트 스킵
PGPASSWORD='<dev-password>' DB_HOST='<dev-db-host>' \
  ./delete_user.sh abc-123-uuid --yes
```

dry-run 출력 예시:
```
=== user_db: counting rows for 'abc-123-uuid' ===
        tbl          | cnt
---------------------+-----
 users               |   1
 friendship          |   3
 user_blacklist      |   0
 user_term_agreements|   2
 daily_mvp_exclusion |   0
=== mission_db: counting rows for 'abc-123-uuid' ===
...
```

### 2. prod (AWS RDS)

RDS는 사설망에 있으므로 SSH 터널 또는 EC2 안에서 실행:

**옵션 A: SSH 터널 (로컬에서 실행)**
```bash
# 터널 백그라운드 실행 (포트 15432로 매핑)
ssh -f -N -L 15432:<PROD_RDS_ENDPOINT>:5432 -i ~/.ssh/<key>.pem ec2-user@43.200.33.125

# 스크립트 실행
PGPASSWORD='<prod-password>' DB_HOST='localhost' DB_PORT=15432 \
  ./delete_user.sh abc-123-uuid --dry-run

# 종료
pkill -f "ssh.*15432:.*:5432"
```

**옵션 B: SSM Session Manager (EC2 안에서 직접 실행)**
```bash
aws ssm start-session --target i-0687f947dc8cb021a --region ap-northeast-2

# EC2 안에서:
PGPASSWORD='...' DB_HOST='<prod-rds>' /opt/scripts/delete_user/delete_user.sh <uuid>
```

**옵션 C: SSM Send Command (자동화)**
```bash
# 사전: 스크립트를 EC2에 배포 (1회)
aws s3 cp docs/scripts/delete_user s3://lut-deploy-prod/scripts/delete_user --recursive
aws ssm send-command \
  --instance-ids i-0687f947dc8cb021a \
  --document-name AWS-RunShellScript \
  --parameters "commands=[\"sudo aws s3 sync s3://lut-deploy-prod/scripts/delete_user /opt/scripts/delete_user && sudo chmod +x /opt/scripts/delete_user/delete_user.sh\"]"

# 트리거
USER_ID='abc-123-uuid'
aws ssm send-command \
  --instance-ids i-0687f947dc8cb021a \
  --document-name AWS-RunShellScript \
  --comment "delete user $USER_ID" \
  --parameters "commands=[\"PGPASSWORD='<password>' DB_HOST='<prod-rds>' /opt/scripts/delete_user/delete_user.sh '$USER_ID' --yes\"]" \
  --query "Command.CommandId" --output text
```

### 3. 일부 DB만 처리

`DBS` 환경변수로 대상 DB 한정 (공백 구분):

```bash
DBS='feed_db notification_db' PGPASSWORD=... DB_HOST=... ./delete_user.sh <uuid>
```

## 안전 권고

1. **항상 `--dry-run` 먼저** — 영향 row 수 확인
2. **트랜잭션 자동 롤백** — 각 DB의 SQL은 `BEGIN; ... COMMIT;`으로 감싸져 있어 중간 실패 시 자동 롤백
3. **`ON_ERROR_STOP=1`** — `psql`이 한 SQL 실패 시 즉시 중단, 다음 DB로 넘어가지 않음
4. **dev에서 먼저 검증** — prod 적용 전 dev에서 1회 dry-run + 실제 삭제 후 정합성 확인
5. **백업** — 운영 환경(prod RDS)은 사전 `pg_dump` 권장
   ```bash
   pg_dump -h $DB_HOST -U $DB_USER -d user_db -t users -t friendship \
     -F custom -f backup_user_$(date +%Y%m%d).dump
   ```
6. **길드 마스터 처리** — `guild_db` SQL이 사전에 마스터 길드 목록을 출력하므로 그 결과를 보고 정책 결정
7. **Redis 캐시 정리** — DB 삭제 후 Redis 키도 함께 정리. Spring 캐시 키는 `캐시이름::키` 형식이다(`RedisConfig` 의 `defaultCacheConfig`, 접두어 설정 없음):
   ```bash
   USER_ID='abc-123-uuid'
   redis-cli --scan --pattern "userProfile::$USER_ID"       | xargs -r redis-cli del
   redis-cli --scan --pattern "userFriendIds::$USER_ID"     | xargs -r redis-cli del
   redis-cli --scan --pattern "userTitleInfo::$USER_ID"     | xargs -r redis-cli del
   redis-cli --scan --pattern "userExists::$USER_ID"        | xargs -r redis-cli del
   redis-cli --scan --pattern "userSessions:$USER_ID"       | xargs -r redis-cli del   # 캐시가 아니라 직접 쓰는 키(콜론 하나)
   # OAuth 세션 (session:* 는 hash, 직접 매칭 어려움 — TTL 만료 대기 또는 별도 정리)
   ```

## 사용 시나리오

| 시나리오 | 명령 |
|---|---|
| QA 테스트 계정 정리 (dev) | `--dry-run` → 결과 확인 → 실제 실행 |
| 완전 삭제 요청 (수동) | 평상시 탈퇴는 `MyPageService.withdrawUser` 의 익명화다. 행까지 지워야 할 때만 쓴다 |
| GDPR/개인정보 삭제 요청 | 백업 후 실제 삭제, 신고 이력은 보존 (`content_report` 미삭제 기본 동작) |
| 잘못 생성된 테스트 계정 | `--yes` 자동 모드로 일괄 처리 |

## SQL 직접 실행 (스크립트 없이)

`uid` 값은 따옴표 없이 넘긴다. SQL 파일의 `:'uid'` 가 값을 따옴표로 감싸므로, 값에 따옴표를 넣으면 이중 따옴표가 되어 아무 행도 맞지 않는다(`delete_user.sh` 의 `psql_run` 주석).

```bash
# 단일 DB만 검증 (dev 온프레미스 / prod RDS 동일)
PGPASSWORD=... psql -h <db-host> -U lut -d feed_db \
  -v ON_ERROR_STOP=1 -v uid='abc-123-uuid' \
  -f sql/count/feed_db.sql

# 단일 DB 삭제
PGPASSWORD=... psql -h <db-host> -U lut -d feed_db \
  -v ON_ERROR_STOP=1 -v uid='abc-123-uuid' \
  -f sql/delete/feed_db.sql
```

## 향후 개선 아이디어

- [x] ~~saga_db `saga_instance.payload` JSON에 user_id가 들어있을 가능성~~ — saga_db 는 dev·prod 모두 0행·미사용이라 2026-10-29 삭제(ADR-003·LUT-665)
- [ ] `content_report` 처리 정책 (마스킹 vs 삭제) 결정 후 옵션 추가
- [ ] Redis 키 정리를 스크립트에 통합 (`--cleanup-cache` 옵션)
- [ ] 삭제 이력을 audit log 테이블에 기록 (감사용)
