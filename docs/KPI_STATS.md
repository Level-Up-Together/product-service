# 지표 집계 레퍼런스 — statsservice (LUT-598/599/601/605/615/616/900)

IR 용 KPI(DAU/WAU/MAU·리텐션·매출·LTV·CAC 분모)를 모으고 적재하고 노출하는 `statsservice` 를 정리한다.
범위는 활동 신호 수집(`activity/`), 일별 스냅샷·코호트(`kpi/`), Micrometer 지표, 내부 API 다. 어드민 화면·CAC 계산은 admin-service(LUT-602/603) 담당이다.
Grafana Cloud 연동(Alloy, 대시보드, 알람)은 infra 레포 `docs/grafana-cloud.md` 를 본다. 코드 기준일은 2027-01-01(`main`, v1.2.2)이다.

## 0. 파이프라인

```
인증된 /api/** 요청 ─ UserActivityInterceptor ─@Async→ Redis SADD active:{KST날짜}[:device]   (TTL 40일)
                                                       └ LUT-900 ─→ Redis SADD active:lang:{KST날짜}:{언어} (+ 색인 active:lang:{KST날짜})
                                                                │ 00:20 KST UserActivityFlushScheduler (그제·어제)
                                                                ▼
                              stats_db.user_daily_activity · user_daily_language(LUT-900) ─→ /api/internal/kpi/languages
user_db · gamification_db · mission_db ─ *SourceReader(JDBC 읽기 전용) ─┐
                                                                ▼ 00:40 KST KpiSnapshotScheduler
                         daily_kpi_snapshot · cohort_retention · cohort_revenue  (+ fx_rate 수동)
                              │                                   │
              /api/internal/kpi/* → admin MvpKpiFeignClient    KpiMetricsExporter → lut_kpi_* → Alloy → Grafana
```

## 1. 저장소 — `stats_db`

- 9번째 DB 다. 트랜잭션 매니저는 `statsTransactionManager` 이고, 설정은 `StatsDataSourceConfig`(`statsDataSource` → `statsFlywayMigration` → `statsEntityManagerFactory`)에 있다.
- DB 자체는 수동으로 만든다(`CREATE DATABASE stats_db`). 테이블은 Flyway `app/src/main/resources/db/migration/stats/` 에 있다.
  - `V1_1_3_008`: `user_daily_activity`
  - `V1_1_3_012`: KPI 테이블
  - `V1_1_6_001`: `first_day_retention`(LUT-779)
  - `V1_2_0_001`: `user_daily_language`(LUT-900)
- prod 는 v1.1.3 때 SQL 레포로 수동 적용했다. 지금은 config-repository 기준 Flyway 가 켜져 있다(`baseline-version 1.1.3.12`).

| 테이블 | 키 | 내용 |
|---|---|---|
| `user_daily_activity` | uk `(user_id, activity_date)` | KST 날짜별 활동 1행. `device_types` 는 정렬된 쉼표 목록(최대 50자) |
| `user_daily_language` | uk `(user_id, activity_date, language)` | KST 날짜 × 요청 언어 1행(LUT-900, §3.10). 하루에 언어가 둘이면 2행 |
| `daily_kpi_snapshot` | PK `snapshot_date` | 하루치 KPI(§3.5) + `revenue_by_currency` JSON |
| `cohort_retention` | PK `(cohort_date, metric, source)` | `cohort_size`, `retained` |
| `cohort_revenue` | PK `(cohort_month 'YYYY-MM', month_n)` | `cohort_size`, `paying_users`, `cumulative_revenue_krw` |
| `fx_rate` | PK `(rate_month 'YYYY-MM', currency)` | `krw_per_unit`. **수동 입력**(자동 수집 없음) |

## 2. 활동 수집 — DAU 신호 (LUT-598, `statsservice/activity`)

### 2.1 인터셉터

- `UserActivityInterceptor.preHandle` 은 항상 `true` 를 반환한다. 모든 예외는 debug 로그로 삼킨다. **어떤 경우에도 요청을 막지 않는다.**
- `@Component` 가 아니라 **`StatsActivityConfig` 의 `@Bean`** 으로 등록한다.
  - `@WebMvcTest` 슬라이스는 `HandlerInterceptor` 컴포넌트를 전부 스캔한다. `@Component` 면 Redis·Recorder 빈이 없는 컨트롤러 테스트 수백 개가 함께 깨진다.
  - `@Configuration` 은 슬라이스에 올라오지 않는다. `WebMvcConfig` 는 `ObjectProvider<UserActivityInterceptor>` 로 받아서 빈이 있을 때만 등록한다.
- 경로
  - 포함: `/api/**`, `/jwt/reissue`, `/graphql`
  - 제외: `/api/internal/**`, `/api/test/**`, `/api/v1/webhooks/**`, `/api/v1/widget/**`(LUT-777 홈 화면 위젯 — 앱을 열지 않아도 30분마다 부른다)
- 인정하는 인증
  - `SecurityContext` principal 이 비어 있지 않은 **String(userId)** 인 경우만 센다.
  - 미인증, `AnonymousAuthenticationToken`, 다른 principal 타입은 무시한다.
- 기기 종류는 `io.pinkspider.global.web.DeviceTypeResolver.resolve(request, X-Device-Type)` 로 정한다.
  - 클라이언트 헤더가 우선이고, 없으면 UA 로 추정하며, 최종 폴백은 `web` 이다.
  - 값은 `web`/`ios`/`ipad`/`android` 넷 중 하나다.
- 언어(LUT-900)는 `ContentLocaleResolver.resolve(X-Content-Language, Accept-Language)` 로 정한다 — 사용자 글 번역 대상 언어(LUT-895)와 같은 규칙.
  - 유효한 `X-Content-Language`(웹·앱이 기기·브라우저 언어가 기본 언어 밖일 때만 붙인다)가 있으면 그 정규화 값: 주 언어 소문자(`es-MX`→`es`, `pt-BR`→`pt`), 중국어는 번체·간체 유지(`zh-TW`/`zh-CN`), 옛 코드 정리(`iw`→`he`). 형식이 틀렸거나 Google 지원 목록 밖이면 무효.
  - 없거나 무효면 화면 언어 = `Accept-Language` 를 `ko`·`en`·`ja`·`ar`·`zh` 로 줄인 값(`LocaleInterceptor` 와 같은 규칙, 모르면 `en`). 중국어 간체 화면(`zh`)은 번역 대상 코드 `zh-CN` 으로 기록한다(`ContentLocaleResolver.translationTarget`, LUT-918).

### 2.2 Redis (`UserActivityKeys`, `UserActivityRecorder`)

- `@Async` 로 `SADD active:{yyyy-MM-dd} userId` 와 `SADD active:{yyyy-MM-dd}:{deviceType} userId` 를 실행한다. 날짜는 **기록 시점 KST** 다.
- LUT-900: 이어서 `SADD active:lang:{yyyy-MM-dd}:{language} userId` 와 색인 `SADD active:lang:{yyyy-MM-dd} language` 를 실행한다. 색인은 flush 가 언어별 키를 `KEYS`/`SCAN` 없이 찾으려고 둔다. 언어 기록은 DAU 기록 다음이라 언어 쪽이 실패해도 DAU 는 남는다.
- 새 멤버가 들어갔을 때만 `EXPIRE` 40일을 건다.
- Redis 실패는 warn 로그만 남긴다. 그 구간의 DAU 는 빠진다(허용).
- flush 는 키를 지우지 않는다(TTL 로 자연 소멸). 그래서 **40일이 지난 날짜는 다시 flush 할 수 없다.**

### 2.3 적재 (`UserActivityFlushService`)

- `UserActivityFlushScheduler.flushRecentDays` 는 `0 20 0 * * *` Asia/Seoul 에 돈다.
  - ShedLock 이름은 `UserActivityFlushScheduler_flushRecentDays`(PT20M/PT1M)다.
  - **그제와 어제** 를 flush 한다(`DAYS_BACK=2`). 그래서 하루 누락은 자동으로 메워진다. 날짜별로 따로 try/catch 한다.
- `flush(date)` 순서
  1. 일별 집합을 `SMEMBERS` 한다.
  2. 기기 집합 4개를 유저별로 합친다.
  3. 기존 행은 `device_types` 만 병합하고, 없는 유저는 insert 한다. 멱등이다.
- LUT-900: 같은 날짜마다 `UserLanguageFlushService.flush(date)` 도 돈다 — 색인의 언어마다 `SMEMBERS active:lang:{날짜}:{언어}` → 없는 (유저, 언어) 만 `user_daily_language` 에 insert(멱등). **활동 적재와 트랜잭션·try/catch 가 따로**라 한쪽이 실패해도 다른 쪽은 남는다. 10자 넘는 언어 코드는 건너뛴다(정규화 값은 최대 5자).
- 수동 실행: `POST /api/internal/stats/activity/flush?date=YYYY-MM-DD` → `{date, flushed_rows, active_users, flushed_language_rows}`.
  - `flushed_rows` 는 이번에 넣거나 바꾼 행 수다.
  - `active_users` 는 적재된 그날 행 수다.
  - `flushed_language_rows` 는 이번에 새로 넣은 언어 행 수다(LUT-900).

### 2.4 설정 `app.stats.activity.*` (`UserActivityProperties`)

| 키 | 기본 | 의미 |
|---|---|---|
| `enabled` | `true` | false 면 인터셉터가 아무것도 기록하지 않는다(긴급 차단) |
| `excluded-user-ids` | 빈 집합 | **KPI 전 지표**에서 뺄 userId(팀원·운영자·QA·E2E 봇). 인터셉터(DAU 수집)와 모든 리더 SQL(`NOT IN (:excluded)`, `ExcludedUsers`) 양쪽에 적용(LUT-678). 운영은 2026-11-02 부터 20명(config-repository `product-service-prod.yml`, 명단은 Jira LUT-678) — 그 전엔 어디에도 없어 제외 0명 |

## 3. KPI 스냅샷 · 코호트 (LUT-601, `statsservice/kpi`)

### 3.1 실행 경로

- **스케줄러** `KpiSnapshotScheduler.buildDailySnapshot`
  - 주기는 `0 40 0 * * *` Asia/Seoul 이고, ShedLock 은 `KpiSnapshotScheduler_buildDailySnapshot`(PT30M/PT1M)다.
  - `KpiRebuildService.runDaily(today)` 를 호출한다.
    - **그제·어제** 스냅샷을 다시 만든다.
    - 코호트 리텐션은 cohort `[어제−31, 어제]` 를 대상으로, `lastComplete=어제` 로 계산한다.
    - 코호트 매출은 **13개월 전 ~ 당월 코호트**(month_12 점이 닫히는 달까지)를 매일 다시 계산한다(LUT-660). 예전엔 전월·당월만이라 오래된 코호트의 1·3·6·12개월 점이 수동 rebuild 없이는 비어 있었다.
  - 실패하면 `KPI 일별 스냅샷 실패` error 로그를 남기고 삼킨다.
- **소급** `POST /api/internal/kpi/rebuild?from&to` (`KpiRebuildService.rebuild`)
  - from>to 면 바꿔서 처리한다.
  - `to` 는 어제까지로 자른다.
  - 400일(`MAX_DAYS`)을 넘으면 **start 를 end−399 로 당긴다.** 즉 최근 400일만 처리한다.
  - 날짜별 스냅샷은 각자 트랜잭션이다. 그 다음 같은 범위의 코호트 리텐션과 범위 월의 코호트 매출을 다시 계산한다.
  - 응답은 정규화된 `{from, to, snapshot_days, retention_rows, revenue_rows}` 다.
  - 어드민 패스스루는 `POST /api/admin/kpi/rebuild`(`KPI_MANAGE`)다.
- 서버 기동 시 자동 실행은 없다(LUT-595 원칙). 모든 upsert 는 멱등이라 재실행해도 안전하다.

### 3.2 원천 리더 — Facade 가 아니라 JDBC 인 이유

- `KpiSourceConfig` 가 `userDataSource`·`gamificationDataSource`·`missionDataSource` 빈에 `NamedParameterJdbcTemplate` 를 붙여 `UserSourceReader`·`GamificationSourceReader`·`MissionSourceReader` 를 만든다. LUT-779 가 guild·feed·chat·tower, LUT-790 이 `metaDataSource`(`MetaSourceReader` — 미션 카테고리 이름)를 더했다.
- 이유
  - KPI 는 범위 집계(`COUNT DISTINCT`, `GROUP BY`, 기간 합)를 하는 **읽기 모델**이다. 유저 단건 조회 위주인 Facade 로는 N회 호출하거나 DTO 를 키워야 한다.
  - 다른 서비스의 Repository/Service 를 import 하지 않는다는 경계 규칙은 지킨다.
  - 테이블 스키마에 결합되는 것은 대가로 받아들인다. MSA 로 전환할 때는 `*SourceReader` 클래스(지금 8개)만 이벤트/API 로 바꾸면 된다.
- 원천 테이블의 컬럼 이름을 바꾸면 리더 SQL 도 함께 고친다. H2 통합 테스트는 없다(`TestDataSourceConfig` 의 H2 는 같은 빈 이름 주입용). **SQL 을 수정하면 dev DB 에서 먼저 실행해 본다.**

### 3.3 날짜 경계 (`KpiDates`)

- 모든 지표에서 "하루"는 KST 다. 원천 timestamp 는 UTC 로 저장되므로 `utcStart(D)=D 00:00 KST`, `utcEnd(D)=D+1 00:00 KST` 를 UTC 로 바꿔 `[from, to)` 로 조회한다. 예: 2026-10-23(KST) = `[10-22T15:00, 10-23T15:00)` UTC.
- 예외
  - `user_daily_activity.activity_date` 는 기록 시점의 KST 날짜다.
  - `attendance_record.attendance_date` 는 **유저 타임존 날짜**(`preferred_timezone`, 폴백 Asia/Seoul)다. 이 값을 그대로 비교한다. 해외 유저는 KST 경계와 어긋난다.

### 3.4 제외 규칙 (코드 기준)

| 지표 | `users.provider='test'` 제외 | `excluded-user-ids` 제외 (LUT-678) | 스토어 테스트 결제(`test_purchase`) 제외 |
|---|---|---|---|
| signups, withdrawals, active_users, 코호트 멤버(리텐션·매출 분모), 채널별 가입자 | O | **O** (`id NOT IN`) | — |
| dau/wau/mau/dau_*, REQUEST 리텐션의 활동 | **X** | O (인터셉터 + Java 필터) | — |
| attendance_dau, ATTENDANCE 리텐션, 미션, 미션 통계(LUT-790) | X | **O** (`user_id NOT IN`, 미션 생성은 `creator_id NOT IN`) | — |
| 구독, 결제 유저, 매출(일별) | X | **O** (`user_id NOT IN`) | **O** (LUT-666) |
| 코호트 매출 | X | O (모수에서 빠짐 — 매출 SQL 은 `user_id IN (:ids)` 기준) | **O** |
| 길드 주간 성과(§3.11) | O | O — SQL 이 아니라 계산(`GuildWeeklyCalculator`)에서 뺀다. **탈퇴한 사람·user_db 에 없는 ID 도 뺀다** | — |

- 테스트 로그인(`/api/test/**`) 호출 자체는 수집에서 빠진다. 하지만 그 토큰으로 이후 보낸 `/api/**` 요청은 DAU 에 들어간다. 그래서 봇·테스트 계정은 `excluded-user-ids` 에 등록해야 DAU 에서 빠진다.
- LUT-678 전에는 `excluded-user-ids` 가 DAU·REQUEST 리텐션에만 걸려 팀 계정이 가입·코호트·출석·미션·구독·매출에 그대로 들어갔다. 지금은 `ExcludedUsers`(`kpi/domain`) 가 모든 리더 SQL 에 `NOT IN (:excluded)` 로 들어간다 — 빈 목록은 `IN ()` 문법 오류를 피하려고 센티널 `__none__` 하나를 바인딩한다. 새 리더 쿼리를 추가하면 제외 조건을 붙이고 각 `*SourceReaderTest` 의 목록 가드에 넣을 것.
- 목록을 바꾸면 재기동 뒤 `POST /api/internal/kpi/rebuild` 로 소급한다. 단 인터셉터가 이미 버린 활동(DAU)은 목록에서 빼도 되살아나지 않는다.

### 3.5 `daily_kpi_snapshot` 지표 정의 (KST 날짜 D)

| 컬럼 | 정의 (원천) |
|---|---|
| `signups` / `withdrawals` | `users.created_at` / `withdrawn_at` ∈ D |
| `active_users` | D 끝 시점 기준으로 가입했고 탈퇴하지 않은 유저 수. 상태 무관(정지 포함) |
| `dau` / `wau` / `mau` | `user_daily_activity` 고유 유저 수. 각각 D / D−6..D / D−29..D |
| `dau_web` / `dau_ios` / `dau_android` | 그날 `device_types` 에 해당 기기가 있는 유저 수. `dau_ios` 는 ios+ipad 다. 여러 기기를 쓰면 중복되므로 합이 dau 이상일 수 있다. ⚠ **web 의 뜻**: 웹 브라우저로 요청한 유저다. 앱 웹뷰의 서버 렌더링 요청(Next 서버 → 백엔드)은 LUT-667 웹 배포 전까지 User-Agent 를 넘기지 않아 web 으로 잡혔다 — 운영 2026-10-28 ~ LUT-667 배포일의 `dau_web` 은 앱 사용자까지 포함한 부풀린 값이다(10-28: 14명 전원). 웹 `buildDeviceForwardHeaders` 가 수신 User-Agent·앱 기기 쿠키를 넘긴다. **그 뒤에도 부풀림이 이어졌다(LUT-707)**: RN 네이티브 호출(세션 복원마다 푸시 토큰 등록, 재발급, 구독 검증)이 `X-Device-Type` 없이 기본 UA(`okhttp`, `CFNetwork/Darwin`)로 와서 web 으로 폴백됐다 — 2026-10-28 ~ LUT-707 배포일(2026-11-02)까지의 `dau_web` 은 앱 사용자를 포함한 값(≈ dau)이다. 지금은 `DeviceTypeResolver` 가 이 UA 를 android/ios 로 판정한다 |
| `attendance_dau` | `attendance_record` 에서 `attendance_date = D` 인 고유 유저 수. 소급 계산 가능 |
| `mission_completions` / `mission_active_users` | `mission_execution` + `daily_mission_instance` 중 `status='COMPLETED'` 이고 `completed_at` ∈ D 인 건수 / 고유 유저 수(`mission_participant.user_id`) |
| `new_subscriptions` / `trial_starts` | 원장 `PURCHASE` 건수(체험 포함) / 그중 `trial=true` |
| `trial_conversions` | D 의 비체험 `RENEWAL` 중, 그 유저에게 이전 체험 `PURCHASE` 가 있고 이전 비체험 `RENEWAL` 은 없는 건(체험 뒤 첫 유료 갱신) |
| `active_subscriptions` | D 끝 기준 `user_subscription.expires_at` 또는 `grace_period_expires_at` 이 아직 안 지난 행 수 |
| `churned_subscriptions` | `expires_at` ∈ D 이고 유예도 D 안에 끝난 행 + D 의 `REFUND` 건수 |
| `paying_users` | 금액 > 0 인 결제를 한 고유 유저 수. 구독(비환불, `price_source` 있음) + 다이아(`PAID`). 테스트 결제 제외(아래) |
| `revenue_krw` | 아래 매출 규칙의 KRW 합(소수 2자리) |
| `revenue_by_currency` | 통화별 원본 합 JSON(통화 정렬) |

- ⚠ `active_subscriptions`·`churned_subscriptions` 는 **현재** `user_subscription` 행으로 계산한다(`started_at` 조건 없음, 유저당 1행 덮어쓰기). 오래된 날짜를 rebuild 하면 그 뒤에 생긴 구독이 섞이거나 갱신된 만료가 반영돼 **과거 값이 근사치**가 된다. 당일 계산값을 정본으로 본다.
- **스토어 테스트 결제 제외** (LUT-666): 위 표의 구독 지표(`new_subscriptions`~`churned_subscriptions`)·`paying_users`·매출·코호트 매출은 `test_purchase = FALSE` 인 행만 센다(`subscription_payment_history`·`user_subscription`·`diamond_bundle_purchase`). iOS Sandbox(TestFlight·샌드박스 계정)·Google 라이선스 테스터 결제가 여기에 해당한다. 판정 규칙은 `SUBSCRIPTION_IAP.md` §9. 새 결제 쿼리를 추가하면 `GamificationSourceReaderTest.paymentQueriesExcludeTestPurchases` 목록에도 넣는다. 2026-10-29 이전 운영 스냅샷의 매출(58,800원)·결제 유저는 전부 테스트 결제였다 — 핫픽스 배포·백필 뒤 rebuild 로 다시 계산한다.
- **매출 규칙**
  - 구독: `price_amount`·`price_currency`·`price_source` 가 모두 NOT NULL 인 행만 더한다. `STORE`/`LIST`/`TRIAL(0)` 이 모두 포함된다. `REFUND` 는 음수다(환불 행 금액은 스토어 금액 → 원 결제 행 → 최신 결제 행 → 정가 순, LUT-663. `SUBSCRIPTION_IAP.md` §9 참고).
  - 다이아: `status='PAID'` 이고 금액·통화가 있는 행만 더한다. LUT-887(2026-12-02)부터 스토어 환불 알림·운영자 수동 처리가 결제 건을 `REFUNDED` 로 바꾼다 — 그 건은 **결제한 날의 매출에서 빠진다**(환불일에 음수로 더하는 구독과 다르다). 스냅샷은 매일 어제·그제만 다시 만들므로 그보다 오래된 결제의 환불은 `kpi/rebuild` 로 소급해야 반영된다.
  - 통화 환산: KRW 는 그대로 더한다. 다른 통화는 그 달의 `fx_rate` 가 있을 때만 환산해 더한다. 없으면 `환율 없음 — revenue_krw 에서 제외` warn 로그를 남기고, 원본은 JSON 에만 남긴다.

### 3.6 코호트 리텐션 (`CohortRetentionService`)

- 코호트는 KST 가입일(`provider≠test`)이다. `cohort_size` 는 그날 가입자 수다.

| metric | 창 (가입일 + n일) | 방식 |
|---|---|---|
| `D1` `D3` `D7` `D14` `D30` | 정확히 n일째 하루 | classic |
| `W1` | 1~7일 | 창 안에 1회 이상 |
| `W2_4` | 8~30일 | 창 안에 1회 이상 |

- `RetentionSource`
  - `REQUEST` = `user_daily_activity`.
  - `ATTENDANCE` = `attendance_record`(전 기간 소급 가능).
  - 어드민은 두 선을 나눠 그린다.
- 창의 마지막 날이 `lastComplete`(보통 어제) 이내인 지표만 저장한다. REQUEST 는 창 시작이 활동 데이터 시작일(`min(activity_date)`, LUT-598 배포일) 이후일 때만 계산한다. 그 전 창을 0 으로 오염시키지 않기 위해서다.
- D0 는 없다.
  - LUT-597 전에는 가입 당일 출석이 규칙상 0 이었다.
  - 요청 기반 활동은 가입 호출 자체가 포함돼 의미가 없다.
- 응답의 `rate` 는 `retained ÷ cohort_size`(소수 4자리, 분모가 0 이면 null)이고, 조회 시점에 계산한다.

### 3.7 코호트 매출 · LTV (`CohortRevenueService`)

- 코호트는 KST 가입 월이고, `month_n ∈ {0,1,3,6,12}` 이다.
- cutoff 는 `(가입 월 + n + 1)` 월의 1일 00:00 KST 다. 즉 n개월 뒤 월말까지의 누적이다. cutoff 가 오늘보다 뒤면 그 점은 저장하지 않는다.
- 누적액은 **KRW 결제만** 더한다(`price_currency='KRW'`). 이 경로는 `fx_rate` 를 쓰지 않으므로 외화 결제는 빠진다. 구독은 `price_source` 가 있는 행만 더하고 환불은 음수다. 다이아는 `PAID` 만 더한다.
- `paying_users` 는 cutoff 전에 금액 > 0 결제를 한 코호트 유저 수다.
- 응답의 `ltv_krw` 는 `cumulative_revenue_krw ÷ cohort_size`(소수 2자리)다.
- 스케줄러가 매일 13개월 전 코호트까지 다시 계산한다(§3.1, LUT-660). 수동 rebuild 는 필요 없다.

### 3.7.1 가입 채널별 가입자 — CAC 분모 (LUT-599/602)

- `GET /api/internal/kpi/signups/by-channel?from_month&to_month` 는 스냅샷이 아니라 user_db 를 직접 집계한다.
  - 월 키는 `to_char(created_at + 9h, 'YYYY-MM')` 다.
  - 채널은 `COALESCE(signup_channel, 'unknown')` 이고, `provider≠test` + `excluded-user-ids` 제외(LUT-678 — CAC 분모에서 팀 계정이 빠진다)다.
  - 탈퇴자도 가입 시점 기준으로 포함한다.
- `signup_channel` 값은 가입 완료 때 `SignupChannelPolicy` 가 1회 정한다.
  - `invite`
  - `utm_source` 소문자(≤50자)
  - `store_ios`(ios·ipad)
  - `store_android`
  - `organic_web`
  - `unknown` = LUT-599 배포 전 가입자
- 입력은 클라이언트가 보내는 optional 필드다: `invite_code`, `utm_source/medium/campaign`. 기기는 `DeviceTypeResolver` 로 판정한다. 웹은 first-touch 쿠키 `{prefix}utm`(30일)에서 꺼낸다.

### 3.8 첫날 행동별 리텐션 (LUT-779, `statsservice/firstday`)

"혼자 써도 남는 앱인가, 함께해야 남는 앱인가" 를 숫자로 본다. 가입 첫날 행동으로 유저를 세 그룹으로 나누고 D1·D7·D30 과 판정을 낸다. 어드민 리텐션 화면(LUT-780)은 이 표만 읽는다.

- **표** `first_day_retention`(stats_db, Flyway `stats/V1_1_6_001`) — 유저 1행: `signup_at`(UTC)·`signup_date`(KST)·`platform`(IOS·ANDROID·WEB·UNKNOWN — `signup_device_type`, iPad 는 IOS, LUT-599 전 가입자는 UNKNOWN)·`first_day_completed`·`first_day_interacted`·`first_day_group`·`d1`·`d7`·`d30`(null = 아직 확정 전).
- **첫날** = 가입 시각부터 24시간 `[가입, 가입 + 24h)`(날짜가 아니라 시각). **첫날 완료** = 그 안에 미션 완료 1회 이상(`mission_execution`·`daily_mission_instance` COMPLETED).
- **상호작용**(그 안에 다른 사람과 주고받음): 친구 요청·수락(요청자·상대 모두, user_db) · 길드 가입(guild_db) · 피드 좋아요·댓글(준 쪽·받은 쪽, 자기 피드 제외, feed_db) · DM(대화 두 사람, chat_db) · 탑 채팅(전달된 것 SENT·MASKED)·받은 응원(`tower_mission_seat.cheer_count > 0`, 시각은 앉은 시각, tower_db). **탑 리액션은 DB 에 남지 않아 셀 수 없다.** 원천 리더는 `kpi/infrastructure/source/{User,Mission,Guild,Feed,Chat,Tower}SourceReader`(LUT-601 원칙: 다른 서비스 코드 import 없이 DataSource 에 SQL), 500명씩 IN 목록.
- **그룹**: NOT_COMPLETED(첫날 미완료, 상호작용 무관) · SOLO(완료·상호작용 없음) · SOCIAL(완료·상호작용 있음).
- **D1·D7·D30** = KST 가입일 + N 에 접속(`user_daily_activity`)했는가 — 기존 코호트 리텐션 classic 과 같은 정의. 그날이 닫혀야(≤ 어제) 채운다.
- **대상**: 접속 기록 시작일(`min(activity_date)`) 이후 가입자. 테스트 계정(provider=test)·제외 유저(LUT-678) 빼고, **탈퇴자는 포함**(분모에 남겨 "돌아오지 않음" — 빼면 리텐션이 부풀려진다).
- **집계** `FirstDayRetentionScheduler` 00:50 KST(활동 flush 00:20·KPI 00:40 뒤) → `FirstDayRetentionService.runDaily`: ① 가입 후 24시간이 지난 새 가입자 분류(이미 분류한 마지막 가입일 − 2일부터 읽고 있는 유저는 건너뜀) ② D1·D7·D30 이 빈 행만 채움. 멱등. 정의를 바꾸면 `POST .../first-day-retention/rebuild`(표 비우고 처음부터).
- **조회** `FirstDayRetentionQueryService`: 기간 = 최근 4·8·12주 가입일, 끝 = 오늘 − 2일(그날 가입자의 첫날이 모두 끝났다). 각 리텐션은 **확정된 유저만** 센다(D7 은 가입 후 7일 지난 유저만) — 확정 유저가 없으면 null(화면 "–", 0% 로 보이지 않게). `dN_users` = 판정 가능 인원. % 는 소수 한 자리.
- **판정**(D7, `RetentionVerdictPolicy` 상수): ① SOLO vs NOT_COMPLETED → 차이 ≥ +5%p·유의 `SOLO_RETAINS`, 아니면 `SOLO_WEAK` ② SOCIAL vs SOLO → ≥ +5%p·유의 `SOCIAL_BOOSTS`, ≤ −5%p·유의 `SOCIAL_HURTS`, 그 외 `SOCIAL_NO_DIFF`. 비교 그룹 중 하나라도 D7 판정 가능 인원 30명 미만이면 그 비교는 `NOT_ENOUGH_DATA`. 유의성 = 두 비율 z-검정(합동 비율) |z| ≥ 1.96, 표준오차 0 이면 유의하지 않음. 응답 `comparison` 으로 어느 비교인지 구분한다.

### 3.9 미션 통계 (LUT-790, `statsservice/missionstats`)

어드민 "미션관리 > 미션 통계"(LUT-791)가 읽는다. 스냅샷 없이 요청 때 mission_db 를 읽어 계산한다(건수가 적다 — 느려지면 그때 캐시). 기간은 KST `from`~`to`(양끝 포함, 최대 400일 — 넘으면 400 `100101`, 잘라서 다른 기간을 답하지 않는다), from>to 는 바꾼다.

| 숫자 | 정의 |
|---|---|
| 생성 | `mission.created_at` ∈ 기간, 만든 사람이 제외 유저가 아닌 미션. **미션북에서 가져온 미션**(`source=SYSTEM` + `base_mission_id` 있음)·**길드 미션** 포함, **어드민이 미션 표에 직접 만든 시스템 미션**(`source=SYSTEM` + `base_mission_id` 없음) 제외. 나중에 지운 미션도 생성으로 세고 `deleted` 로 따로 낸다. 고정/일반(`is_pinned`) |
| 완료 | KPI `mission_completions` 와 **같은 SQL**(`MissionSourceReader.COUNT_COMPLETIONS`) — `completed_at` ∈ 기간인 COMPLETED. 완료 총수·완료 유저 수는 이 쿼리로 읽어 KPI 화면 숫자와 맞춘다. 4시간 자동 종료(`is_auto_completed`)는 따로 |
| 예정 | 월간 리포트(LUT-566 `countScheduledInPeriod`)와 같은 정의 — 예정일(`execution_date`·`instance_date`) ∈ 기간인 일반 미션 수행 전 상태 + 고정 미션 1회차 전 상태 + 2회차 이상은 완료만 |
| 완료율 | **예정 중 완료 ÷ 예정**(예정일 기준). 분자·분모가 같은 수행이라 100% 를 넘지 않는다. 분모 0 이면 null |
| 사용자별 | 기간에 1번 이상 완료한 유저 — 완료 수(완료 조건은 KPI 와 같음)·타이머 분(시간 측정 미션의 시작~완료 분 버림 합, 월간 리포트 수행 시간과 같은 계산)·마지막 완료일(KST). 분포 1 / 2~4 / 5~9 / 10+ |

- **두 완료 수**: 요약의 `completions.total`·`daily[].completed` 는 완료 **시각** 기준, 완료율의 `completed`·`scheduled_completed` 는 **예정일** 기준이다. 자정을 넘겨 끝낸 수행 때문에 두 숫자는 조금 다를 수 있다.
- **종류** = 어드민 유저 미션 이력(QA-205)과 같은 분류: `type=GUILD` → GUILD, 아니고 `source=SYSTEM` → MISSION_BOOK, 그 외 PERSONAL. 분류별 표는 종류·수행 방식(TIMED·SIMPLE)은 0 이어도 항상 내고, 카테고리는 meta_db 의 **지금 이름**(`mission.category_name` 은 만들 때 이름이 굳어 있다), 카테고리 없음 = key null.
- **지운 미션의 기록도 센다**(LUT-789 — 과거 사실). 삭제 조건을 넣지 않는다(`MissionStatsSourceReadersTest` 가 막는다).
- **제외 규칙은 KPI 미션 지표와 같다**: `excluded-user-ids` 만 뺀다. `provider='test'` 는 user_db 지표에서만 빠지는 규칙(§3.4)이라 여기서도 빼지 않는다 — 빼면 KPI 미션 완료 수와 숫자가 어긋난다.
- **시작 대비 완료율은 없다**: 진행 중 취소(skip)가 `started_at` 을 지워 "시작했다가 그만둔 수행"을 DB 에서 셀 수 없다.
- **사용자별**: 완료 유저 전원을 한 번에 읽고 검색·정렬·페이지는 메모리에서 한다. 닉네임(user_db)·레벨(gamification_db)은 기본 그 페이지 유저만 읽고, 닉네임 검색·닉네임 정렬이면 닉네임을, 레벨 정렬이면 레벨을 전원 읽는다(500명씩). 검색은 닉네임 일부(대소문자 무시) 또는 유저 ID 전체. 공용 닉네임 검색 파사드는 200명에서 잘라 쓰지 않는다. 정렬 `completions`·`timer_minutes`·`last_completed_at`·`nickname`·`level`[`,asc|desc`], 값이 없는 유저는 맨 뒤, 같으면 완료 많은 순 → 최근 완료 순 → ID 순.

### 3.10 언어별 사용자 수 — 기본 언어 밖 언어 수요 (LUT-900, `statsservice/language`)

화면 언어(지금 ko·en·ja·ar·zh)를 더할지 정하려고 기기·브라우저 언어별 사용자를 센다(LUT-896 결정: 수요를 잰 뒤 더한다). LUT-918 부터 중국어(간체)가 화면 언어다 — 기록 값은 예전과 같은 `zh-CN` 이고 `ui_language` 가 true 로 바뀐다(번체 `zh-TW` 는 false). `users.preferred_locale` 은 화면 언어 5개 중 하나만 저장해서 쓸 수 없다. 어드민 KPI 화면이 읽는다.

- **원천** `user_daily_language`(§2.2·§2.3) — 인증된 요청의 언어(§2.1). 비로그인 방문(탑 방문객·랜딩)은 범위 밖(필요하면 GA4).
- **조회** `LanguageStatsService` — 스냅샷 없이 요청 때 집계한다. 기간은 KST `from`~`to`(양끝 포함, 최대 400일 — 넘으면 400 `100101`, 잘라서 다른 기간을 답하지 않는다), from>to 는 바꾼다.

| 필드 | 정의 |
|---|---|
| `total_users` | 기간 안 서로 다른 유저 수 |
| `languages[].users` | 기간 안 그 언어로 기록된 서로 다른 유저 수. **한 유저가 두 언어면 양쪽에 센다**(웹·앱 기기 언어가 다를 때) — 그래서 `share` 합이 1 을 넘을 수 있다 |
| `languages[].share` | users ÷ total_users (0~1, 소수 넷째 자리 반올림) |
| `languages[].avg_dau` | 기간 일평균 그 언어 유저 수 = 일별 유저 수 합 ÷ **기간 일수**(기록 시작 전 날짜도 0 으로 든다 — `data_since` 이후로 기간을 잡을 것). 소수 둘째 자리 반올림 |
| `languages[].ui_language` | 화면 언어 5개(ko·en·ja·ar·zh-CN) 중 하나인가 |
| `languages` 순서 | users 내림차순, 같으면 언어 코드 순 |
| `daily[]` | 기간의 **모든 날짜 × `languages` 의 모든 언어**(0 포함) — 날짜 오름차순, 언어는 `languages` 순서 |
| `data_since` | 언어 기록 첫 날짜(기간과 무관한 전체 최소값), 없으면 null — 그 전 날짜는 0 으로 나온다 |

- **제외 유저**: 인터셉터가 기록하지 않고(DAU 와 같음), 조회 때도 `NOT IN (:excluded)` 로 뺀다 — 목록에 나중에 더한 유저의 지난 기록도 빠진다(KPI 와 같은 규칙). 빈 목록은 센티널 `__none__`(`ExcludedUsers`).
- **헤더 없는 기본 언어 사용자도 센다**(분모): 기본 언어 밖 언어 비율 = 그 언어 users ÷ total_users.
- 쿼리는 JPQL(`UserDailyLanguageRepository`)이고 app `UserDailyLanguageQueryIntegrationTest`(H2)가 실제로 돌린다.

### 3.11 길드 주간 성과 (`statsservice/guildstats`)

어드민 길드 주간 성과 화면이 읽는다. 길드별 새 길드원·활동 길드원·재방문·길드 미션 완료·데려온 가입을 KST 한 주(월~일)로 센다. 스냅샷·캐시·표 없이 요청 때 DB 4곳(user_db·guild_db·mission_db·gamification_db)을 읽어 계산한다.

**운영 집계 스크립트와 같은 숫자다.** 이 숫자는 원래 SQL 레포 `queries/utils/psql/guild_weekly_report/`(LUT-961 — 화면이 없어 셸에서 돌리던 스크립트)만 낼 수 있었고, 이 API 는 그 스크립트를 그대로 옮긴 것이다. 값의 정의는 그 스크립트가 기준이고, 같은 DB·같은 주면 두 쪽의 숫자가 같아야 한다.

| 스크립트 | product-service |
|---|---|
| `01_user_db_users.sql` ~ `06_gamification_db_attendance.sql` (DB 마다 SELECT 하나) | 원천 리더의 `GUILD_WEEKLY_*` 상수 6개 — `UserSourceReader`(유저) · `GuildSourceReader`(길드·가입 행·포인트) · `MissionSourceReader`(완료) · `GamificationSourceReader`(출석). 바뀐 곳은 psql 변수 대신 바인딩 값(`CAST(:weekStart AS date)`)뿐 |
| `merge_guild_weekly.py` (여섯 결과를 유저 ID·길드 ID 로 합친다) | `GuildWeeklyCalculator` — 스프링·DB 에 기대지 않는 순수 계산 |
| 기준 주 계산·끝나지 않은 주 안내(`guild_weekly_report.sh`) | `GuildWeeklyPeriod` |

- **한쪽을 고치면 다른 쪽도 함께 고친다.** `GuildWeeklyGoldenTest` 가 같은 원천으로 스크립트가 만든 CSV 2개(`service/stats-service/src/test/resources/fixture/statsservice/guildweekly/`)와 응답의 모든 칸을 견준다.
- SQL 6개는 PostgreSQL 전용 문법(`AT TIME ZONE`·`FILTER`·`to_char`)이라 H2 로 돌릴 수 없다. SQL 을 고치면 그 견본 폴더의 `seed/` 로 로컬 PostgreSQL 을 띄워 원본 `.sql` 파일과 결과를 견준다(방법은 폴더의 README).
- 응답의 칸은 스크립트 CSV 2개의 칸(`week_start`·`ref_date` 는 맨 위로)에 `current_level` 을 더한 것이다.

**기준 주** — `week`(KST 날짜, 선택)가 든 주의 월요일 00:00 ~ 다음 월요일 00:00(KST). 기준일(`ref_date`) = 그 주 일요일. 날짜 칸이 아닌 시각 칸은 SQL 안에서 UTC 구간으로 바꿔 견준다(§3.3 과 같은 경계).

- `week` 가 없으면 **지난주**(오늘(KST)이 든 주의 바로 앞 주). 그 주의 월요일이 오늘 뒤면 400 `100101`(아직 시작하지 않은 주). 오늘이 든 주는 받는다.
- `week_complete` = 오늘(KST) > 기준일. false 면 끝나지 않은 주라 값이 계속 바뀐다.
- `attribution_final` = 오늘(KST) > 기준일 + 7일. 데려온 가입은 가입 뒤 7일이 지나야 굳으므로 그 전에는 다시 조회할 때 늘 수 있다. `attribution_final_date` = 기준일 + 8일(더 늘지 않는 첫 날).

**뺄 계정** — 모든 값의 분자·분모에서 뺀다(`total_point` 만 예외 — 저장된 누적 값 그대로다). SQL 에서 빼지 않고 계산 한 곳에서 뺀다. 뺀 수를 응답에 싣기 때문이다.

| 뺄 까닭 | 판정 | `excluded_accounts` |
|---|---|---|
| user_db 에 없는 ID | 완전 삭제됐거나 기준일 뒤에 가입 | (세지 않는다) |
| 제외 목록 | `app.stats.activity.excluded-user-ids` | `excluded_list` |
| 테스트 계정 | `users.provider = 'test'` | `test` |
| 탈퇴한 사람 | `withdrawn_at` 이 있거나 `status = 'WITHDRAWN'` — **조회 시점 기준** | `withdrawn` |

- 여러 까닭에 걸리는 계정은 표의 위쪽 까닭 하나로만 센다. `excluded_accounts` 는 기준일까지 가입한 유저 중 뺀 수이고, `total.eligible_users`(대상 유저) = 기준일까지 가입한 유저 − 뺀 수다.
- 조회 시점에 탈퇴한 사람을 빼는 것은 이 집계만의 규칙이다 — KPI 스냅샷·미션 통계(§3.4)는 탈퇴 여부로 빼지 않는다.

**길드별 값** (`guilds[]` — 활성 길드(`guild.is_active = TRUE`) 중 기준일 끝까지 만들어진 길드, 길드 번호 순. 정지된 길드는 `banned: true` 로 표에 남는다)

| 필드 | 정의 |
|---|---|
| `members` | 길드원 — 기준일 끝에 그 길드에 든 사람. `guild_member`: `joined_at` < 기준일 끝 AND (`status = 'ACTIVE'` 또는 `left_at` ≥ 기준일 끝) |
| `new_members` | 길드원 중 `joined_at` 이 그 주 안인 사람. 그 주에 들었다가 그 주에 떠난 사람은 빠진다 |
| `active_members` | 길드원 중 그 주에 미션을 1번 이상 완료한 사람(**개인 미션 포함**). 완료는 KPI `mission_completions` 와 같은 정의(일반 + 고정 미션의 COMPLETED, 완료 시각 기준) |
| `attended_7d`·`attended_30d` | 길드원 중 기준일까지 7일(= 그 주)·30일 안에 출석(`attendance_record.attendance_date`)한 사람. 출석 날짜는 유저 시간대 날짜를 그대로 KST 날짜와 견준다(§3.3) |
| `old_members`·`old_members_back_30d` | 가입한 지 31일이 넘은 길드원(`users.created_at` 의 KST 날짜 ≤ 기준일 − 31일)과, 그중 기준일까지 30일 안에 출석한 사람. 30일 창에 가입일이 들지 않아 새로 가입한 사람의 첫 방문이 빠진다 |
| `week_points` | 그 주(`point_date` 월~일) `guild_member_daily_point.points` 합 — 뺄 계정 제외, 길드원이 아닌 사람이 쌓은 몫 포함 |
| `total_point`·`current_level` | `guild.total_point`·`guild.current_level` — **조회 시점 값**(지난 주를 조회해도 지금 값) |
| `guild_mission_completions`·`guild_mission_users`·`guild_mission_auto_completions` | 그 주에 그 길드의 길드 미션(`mission.type = 'GUILD'`, `mission.guild_id`)을 완료한 수 · 완료한 사람 수 · 그중 4시간 자동 종료. 지금은 길드를 떠난 사람·길드원이 아닌 사람의 완료도 센다. 지운 미션의 기록도 센다 |
| `…_30d` | 같은 세 값을 기준일까지 30일(기준일 − 29 ~ 기준일)로 센 것 |
| `attributed_signups` | 데려온 가입 — 그 주에 가입한 사람 중, **가입 뒤 7일 안에 든 첫 길드**가 이 길드인 사람. 첫 길드 = `guild_member.created_at` 이 가장 이른 행(같으면 길드 번호가 작은 쪽). 정확히 7일이면 세지 않는다 |
| 비율(`*_rate`) | 0~1, 소수 넷째 자리. 분모는 `members`(31일+ 재방문만 `old_members`), 분모가 0 이면 null |

- 데려온 가입에서 세지 않는 사람: 그 길드를 직접 만든 사람(가입 행이 길드 생성 뒤 1분 안에 만들어졌다) · 첫 길드가 표에 없는 사람(해체된 길드, 기준 주 뒤에 만들어진 길드). 나중에 든 다른 길드로 넘기지 않는다.
- `guild_member` 는 (길드, 유저)당 한 행이고 다시 가입하면 `joined_at` 이 새 시각으로 바뀐다(`created_at` 은 그대로). 그래서 다시 가입한 사람은 그 주의 새 길드원으로 세어지고, 기준일 뒤에 떠났다가 다시 가입한 사람은 지난 주를 다시 조회할 때 길드원에서 빠진다(드문 경우). 첫 길드는 바뀌지 않는 `created_at` 으로 찾는다.

**전체 한 줄** (`total`) — 사람은 중복 없이 센다(두 길드에 든 사람은 한 명). `memberships` 만 가입 건수(길드별 길드원 수의 합)다.

- `guild_join_rate` = 길드원 ÷ 대상 유저. `weekly_active_guild_members` = 길드에 들어 있고 그 주에 미션을 완료한 사람.
- `guild_mission_guilds`(`_30d`) = 길드 미션 완료가 있는 길드 수. 표에 없는 길드(해체 등)의 길드 미션 완료·포인트는 전체에 넣지 않는다.
- `week_signups` = 그 주에 가입한 사람(뺄 계정 제외), `attributed_signups` = 길드별 값의 합.

**알아 둘 것**

- 지난 주를 다시 조회하면 값이 조금 달라질 수 있다. 탈퇴·길드 해체·길드 미션 수행 취소가 조회 시점 기준으로 반영되기 때문이다(해체된 길드는 해체 시각이 없어 표에서 통째로 빠진다).
- 비율의 반올림은 스크립트의 `"%.4f" % (part / whole)` 와 같다(`GuildWeeklyRates`) — 나눈 값(double)을 넷째 자리로 반올림하되 정확히 가운데인 값은 짝수 쪽으로 보낸다(1/32 = 0.03125 → 0.0312). 분수를 그대로 올림 반올림하면 넷째 자리가 스크립트와 1 어긋나는 값이 생긴다.
- `guild_name` 은 저장된 이름 그대로다(유저가 쓴 글). 스크립트는 CSV 에 쓸 때 수식으로 읽히는 첫 글자·제어 문자를 다듬지만 API 는 다듬지 않는다 — CSV 로 내보내는 화면이 다듬는다.
- 유저 전원과 길드 가입 행 전부를 읽으므로 유저 수에 비례해 느려진다. 느려지면 그때 스냅샷을 둔다.

### 3.12 아바타 통계 — KPI 스냅샷과 다른 점 (`gamificationservice/avatar`)

아바타의 판매 수·보유 유저 수·착용 수는 statsservice 가 아니라 **gamification 이 직접** 낸다(`GET /api/internal/avatar/stats/summary`·`/stats/parts`, 구매 이력 `/avatar/purchases` — `docs/INTERNAL_API.md` "아바타 통계·구매 이력"). 아바타 표가 gamification_db 안에 있고 작아서 원천 리더·스냅샷을 두지 않았다. KPI 와 견줄 때 알아 둘 것:

| | KPI (§3) | 아바타 통계 |
|---|---|---|
| 계산 시점 | 매일 00:40 KST 스냅샷(`daily_kpi_snapshot`) + 수동 rebuild | **요청 때 집계** — 스냅샷·rebuild 없음 |
| 날짜 경계 | KST(`KpiDates`) | KST — 같은 규칙을 gamification 에 따로 둔 것(`AvatarStatsPeriod`, 테스트가 `KpiDates` 와 견준다) |
| 날짜별 묶기 | 리더 SQL(PostgreSQL 전용 — H2 통합 테스트 없음) | UTC 구간만 쿼리에 넘기고 **자바에서 묶는다**(JPQL — H2 통합 테스트 있음) |
| 제외 유저 | `app.stats.activity.excluded-user-ids` — 리더 SQL 의 `NOT IN`, 목록을 바꾸면 rebuild 로 소급 | **같은 설정 키** — 목록을 바꾸면 재기동 뒤의 조회부터 지난 기간에도 그대로 반영된다(다시 계산할 것이 없다) |
| 테스트 계정(`provider='test'`) | user_db 기반 지표에서만 뺀다 | 따로 빼지 않는다(제외 목록에 넣는다) |
| 테스트 결제 | `test_purchase = TRUE` 인 결제 행을 매출에서 뺀다 | 아바타 구매에 쓴 **핑크 중 테스트 결제에서 온 몫**을 다이아 합계에서 뺀다(핑크가 들어온 순서로 출처를 계산). 구매 건수·구매 유저 수에는 그대로 센다 |
| 지난 날짜의 값 | 스냅샷에 남는다 | 판매·레벨 보상·아바타 생성은 기록의 시각으로 다시 센다. **보유 유저 수·지금 착용한 유저 수는 조회 시점의 값뿐**(지난 날짜의 착용 수는 남기지 않는다) |

"판매 다이아 합계"는 다이아(게임 재화) 수이지 매출(원)이 아니다 — 매출은 다이아 결제(`diamond_bundle_purchase`)를 세는 KPI `revenue_krw` 가 맞다.

**탈퇴·완전 삭제가 수에 미치는 영향** — 요청 때 집계라 지난 기간에도 그대로 나타난다. 탈퇴하면 아바타 구성만 지워져 "지금 착용한 유저 수"와 "아바타를 만든 유저 수"(전체·그 유저가 만든 날의 수)에서 빠지고, 가진 부위·구매 기록은 남아 **"보유 유저 수"·판매 수·다이아 합계·구매 이력에는 그대로 든다**. 완전 삭제 스크립트로 지우면 그 유저의 것이 모든 수에서 빠진다. KPI 스냅샷은 이미 적재된 날의 값이 바뀌지 않는다(다시 계산해야 바뀐다)는 점과 다르다.

## 4. 내부 API (`X-Internal-Api-Key`)

모든 날짜는 ISO `yyyy-MM-dd`, 월은 `yyyy-MM` 이다. 조회 API 는 from>to 면 바꿔서 처리한다. 응답은 전역 snake_case 다. 어드민은 `/api/internal/kpi/*` 를 admin-service `MvpKpiFeignClient` 로 `/api/admin/kpi/*`(`KPI_READ`, rebuild 는 `KPI_MANAGE`)에 그대로 패스스루한다. 미션 통계는 `MvpMissionStatsFeignClient` → `/api/admin/mission-stats/*`(`mission-stats:read`), 길드 주간 성과는 `MvpGuildStatsFeignClient` → `/api/admin/guild-stats/weekly`(`guild-stats:read`)다.

| 메서드 · 경로 | 파라미터 | 응답 |
|---|---|---|
| `POST /api/internal/stats/activity/flush` | `date` | `{date, flushed_rows, active_users, flushed_language_rows}` — 언어 집합도 함께 적재(LUT-900) |
| `POST /api/internal/kpi/rebuild` | `from`, `to` | `{from, to, snapshot_days, retention_rows, revenue_rows}` |
| `GET /api/internal/kpi/daily` | `from`, `to` | 스냅샷 행 목록(§3.5 컬럼 + `snapshot_date`) |
| `GET /api/internal/kpi/retention` | `cohort_from`, `cohort_to`, `source`(선택: `REQUEST`/`ATTENDANCE`) | `{cohort_date, metric, source, cohort_size, retained, rate}` 목록 |
| `GET /api/internal/kpi/revenue/cohorts` | `from_month`, `to_month` | `{cohort_month, month_n, cohort_size, paying_users, cumulative_revenue_krw, ltv_krw}` 목록 |
| `GET /api/internal/kpi/signups/by-channel` | `from_month`, `to_month` | `{month, channel, signups}` 목록 |
| `GET /api/internal/kpi/first-day-retention` (LUT-779) | `range`(`4w`·`8w`·`12w`, 기본 4w), `platform`(`ALL`·`IOS`·`ANDROID`·`WEB`, 기본 ALL) | `{range, platform, range_start, range_end, data_start_date, signups, first_day_completion_rate, groups[{group, users, d1, d1_users, d7, d7_users, d30, d30_users}], verdicts[{comparison, code, diff_pp, significant}]}` — §3.8 |
| `POST /api/internal/kpi/first-day-retention/rebuild` (LUT-779) | — | `{data_start_date, classified, retention_updated}` — 표를 비우고 처음부터 |
| `GET /api/internal/mission-stats/summary` (LUT-790) | `from`, `to` | `{from, to, created{total, deleted, pinned, regular}, completions{total, auto_completed, users, avg_per_user}, completion_rate{scheduled, completed, rate}, daily[{date, created, completed, scheduled, scheduled_completed, completion_rate}], by_type[], by_mode[], by_category[]}` — 분류 행 `{key, name, name_en, created, completed, scheduled, scheduled_completed, completion_rate}`, §3.9 |
| `GET /api/internal/kpi/languages` (LUT-900) | `from`, `to` | `{from, to, data_since, total_users, languages[{language, users, share, avg_dau, ui_language}], daily[{date, language, users}]}` — §3.10 |
| `GET /api/internal/mission-stats/users` (LUT-790) | `from`, `to`, `page`(0부터, 기본 0), `size`(1~100, 기본 20), `sort`(기본 `completions,desc`), `keyword` | `{from, to, keyword, sort, page, size, total_users, total_pages, distribution[{bucket, min, max, users}], users[{user_id, nickname, level, withdrawn, completions, timer_minutes, last_completed_date}]}` — §3.9 |
| `GET /api/internal/guild-stats/weekly` | `week`(선택 — 기준 주 안의 KST 날짜, 없으면 지난주) | `{week_start, ref_date, week_complete, attribution_final, attribution_final_date, excluded_accounts{excluded_list, test, withdrawn}, total{…25개}, guilds[{guild_id, guild_name, banned, current_level, members, …}]}` — 필드 전체와 정의는 §3.11 |

**파라미터 오류는 400** (LUT-616, `statsservice/api/exception/StatsRequestExceptionHandler`)

| 예외 | code | 메시지 키 (인자) |
|---|---|---|
| `MethodArgumentTypeMismatchException`: 날짜·월 형식 오류, enum 허용값 밖 | `100101` | `error.stats.param.invalid` (파라미터명, 기대 형식 `yyyy-MM-dd`/`yyyy-MM`/enum 목록) |
| `MissingServletRequestParameterException`: 필수 파라미터 누락 | `100102` | `error.stats.param.missing` (파라미터명) |
| `StatsInvalidParamException`: 문자열 파라미터 허용값 밖 (`range=5w` 등, LUT-779 · 미션 통계 기간 400일 초과·`page`·`size`·`sort`, LUT-790 · 언어별 사용자 수 기간 400일 초과, LUT-900 · 길드 주간 성과의 아직 시작하지 않은 주) | `100101` | `error.stats.param.invalid` (파라미터명, 허용값 목록) |

- 플랫폼 `RestExceptionHandler` 의 `@ExceptionHandler(Exception.class)` 가 Spring 기본 400 보다 먼저 잡아 500 `000500` 을 낸다. 그래서 `@RestControllerAdvice(basePackages = "...statsservice")` + `@Order(HIGHEST_PRECEDENCE)` 로 가로챈다. 다른 서비스 응답은 영향이 없다(LUT-577 미션 어드바이스와 같은 구조).
- `@WebMvcTest` 슬라이스에는 플랫폼 핸들러가 없으므로, 테스트만으로는 500 이 보이지 않는다.
- 그 외 예외(DB 오류 등)는 여전히 500 이다.

## 5. 지표 노출 (LUT-605/615)

### 5.1 `KpiMetricsExporter` — `lut_kpi_*` 게이지

- 최신 스냅샷 1행(`findTopByOrderBySnapshotDateDesc`)을 게이지로 노출한다.
  - 값: `dau`, `wau`, `mau`, `attendance_dau`, `signups`, `withdrawals`, `active_users`, `mission_completions`, `mission_active_users`, `paying_users`, `active_subscriptions`, `new_subscriptions`, `churned_subscriptions`, `revenue_krw`
  - 메타: `lut_kpi_snapshot_age_days`, `lut_kpi_snapshot_date_epoch_seconds`(최신 `snapshot_date` 의 KST 자정 epoch)
- 스크레이프마다 DB 를 치지 않도록 5분(`CACHE_TTL`) 캐시한다. 스냅샷이 없거나 조회에 실패하면 NaN 을 낸다(스크레이프는 깨지지 않는다).
- `@Scheduled` 가 아니라서 인스턴스마다 독립적으로 동작한다. ShedLock 은 필요 없다.
- `lut_kpi_snapshot_age_days` 는 `KST 오늘 − snapshot_date` 다.
  - 정상값은 **1** 이다.
  - 단, 00:00 ~ 00:40 KST(+캐시 5분)에는 어제 행이 아직 없으므로 **2 가 정상**이다.
  - 알람은 "2 이상이 1시간 넘게 지속" 처럼 이 창을 피해 건다.
- 노출 경로는 `/showmethemoney/prometheus` 다. `InternalApiKeyFilter` 가 `X-Internal-Api-Key` 헤더 또는 HTTP Basic 비밀번호(사용자명 무관)로 키를 요구한다. `/health` 만 공개다.

### 5.2 HTTP 지연 히스토그램 — SLO 버킷만 (LUT-615)

- `application.yml` 설정: `management.metrics.distribution.slo.[http.server.requests]=100ms,300ms,1s,3s`.
- 결과로 `http_server_requests_seconds_bucket` 에 `le` 0.1/0.3/1/3/+Inf 다섯 버킷만 생긴다. p95/p99 는 `histogram_quantile(0.95, sum by (le) (rate(...[5m])))` 로 **추정**한다. 경계 사이는 선형 보간이라 정밀도에 한계가 있다.
- 이유: Boot 기본값은 버킷이 꺼져 있어 p95 를 낼 수 없다. 반대로 `percentiles-histogram=true` 는 버킷 약 70개 × uri·status 조합이라 Grafana Cloud Free 활성 시리즈 한도(1만)를 넘긴다.
- 새 지표를 추가할 때는 **라벨 조합 수(시리즈 수)를 먼저 세어 본다.** 라벨 값은 고정 집합만 쓴다(예: `RtdnMetrics`).
- Alloy 설정, 대시보드(`lut-overview`), 알람은 infra 레포 `docs/grafana-cloud.md` 에 있다.

## 6. 운영 점검

`$BASE` 는 환경별 product-service 주소, `$KEY` 는 내부 API 키다(셸 변수로만 다룬다). 날짜는 KST 다.

1. **어제 활동이 적재됐는지**
   - Redis 의 `SCARD active:<D>` 와 stats_db 의 `SELECT count(*) FROM user_daily_activity WHERE activity_date = '<D>';` 를 비교한다. 같아야 한다(`excluded-user-ids` 유저는 인터셉터 단계에서 이미 빠져 Redis 에 없다).
   - 로그에 `활동 flush 완료: date=<D>, redis 활동 유저 N명, 신규·갱신 M건` 이 있는지 본다.
   - 언어(LUT-900): Redis `SMEMBERS active:lang:<D>`(그날 언어 목록)와 언어마다 `SCARD active:lang:<D>:<언어>` 를 `SELECT language, count(*) FROM user_daily_language WHERE activity_date = '<D>' GROUP BY language;` 와 비교한다. 로그 `언어 flush 완료: date=<D>, 언어 N개, 신규 M건`.
   - 빠졌으면 다음을 실행한다(Redis TTL 40일 이내만 가능 — 활동·언어를 함께 적재한다):
     ```bash
     curl -s -X POST -H "X-Internal-Api-Key: $KEY" "$BASE/api/internal/stats/activity/flush?date=<D>"
     ```
2. **어제 스냅샷이 만들어졌는지**
   - Grafana 에서 `lut_kpi_snapshot_age_days == 1` 인지 본다(01:00 KST 이후).
   - 로그에 `KPI 일별 스냅샷 완료` 가 있는지 본다. 실패했다면 `KPI 일별 스냅샷 실패: today=` 가 있다.
   - API 또는 SQL 로 직접 확인한다.
     ```bash
     curl -s -H "X-Internal-Api-Key: $KEY" "$BASE/api/internal/kpi/daily?from=<D>&to=<D>"
     ```
     ```sql
     SELECT snapshot_date, dau, wau, mau, attendance_dau, signups, revenue_krw
     FROM daily_kpi_snapshot ORDER BY snapshot_date DESC LIMIT 3;
     ```
3. **누락을 복구하는 순서**
   1. 활동 flush(1번)를 먼저 한다. 스냅샷의 DAU 가 `user_daily_activity` 를 읽기 때문이다.
   2. 그 다음 rebuild 한다.
      ```bash
      curl -s -X POST -H "X-Internal-Api-Key: $KEY" "$BASE/api/internal/kpi/rebuild?from=<D1>&to=<D2>"
      ```
   3. 응답의 `from`/`to` 가 요청과 다르면 정규화된 것이다(어제까지로 자르기·400일 상한).
4. **LTV 곡선 갱신**: 매일 00:40 스케줄러가 13개월 전 코호트까지 다시 계산한다(§3.1, LUT-660) — 수동 rebuild 는 필요 없다. 확인은 `SELECT cohort_month, month_n, cumulative_revenue_krw FROM cohort_revenue ORDER BY 1,2;` 로 한다.
5. **외화 매출**: 로그에 `환율 없음 — revenue_krw 에서 제외: month=…, currency=…` 가 보이면 `fx_rate(rate_month, currency, krw_per_unit)` 행을 넣고, 그 달 범위를 rebuild 한다.
6. **파라미터 오류**: 형식이 틀린 호출은 HTTP 400 + `100101`/`100102` 여야 한다. 500 이 나오면 어드바이스가 적용되는 패키지 범위를 점검한다.
