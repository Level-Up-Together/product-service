# Feature-Specific Implementation Notes

도메인 기능별 구현 규칙 및 주의사항. 코드만 봐서는 알기 어려운 비즈니스 규칙과 의도를 정리.

## Pinned Mission (고정 미션) - Template-Instance 패턴

고정 미션(`isPinned=true`)은 `DailyMissionInstance` 엔티티를 사용:

- 매일 자동 생성 (스케줄러: `DailyMissionInstanceScheduler`, cron: `0 0 0 * * *` KST)
  - 대상(`findAllActivePinnedMissionParticipants`, LUT-566): **미션 status ∈ DRAFT/OPEN/IN_PROGRESS · is_pinned · 미삭제** 이고 참여자
    **ACCEPTED 또는 IN_PROGRESS**. 고정 미션 참여자는 완료해도 `IN_PROGRESS` 로 유지되므로(`UpdateParticipantProgressStep`) 두 상태가 곧
    활성 참여자다. 예전엔 ACCEPTED 만·미션 상태 미확인이라 ① 종료(COMPLETED)/취소된 고정 길드미션에 매일 MISSED 가 쌓이고(LUT-482 로 목록에선
    숨겨져 수행 불가) ② 첫 완료 뒤엔 미수행일 인스턴스가 생기지 않았다. 종료 미션의 잔존 MISSED 는 sql `V009`(1.1.1) 데이터 정리로 삭제.
  - 스케줄러 실패·당일 참여 대비 on-demand 생성 두 경로: ① 오늘 수행 목록 조회(`MissionExecutionQueryService.getTodayExecutions` →
    `ensurePinnedMissionExecutionsForToday`, 대상은 스케줄러와 같은 기준의 `findPinnedMissionParticipants(userId)`) ② 수행 시작
    (`DailyMissionInstanceService.startInstanceByMission`: 오늘 IN_PROGRESS 가 있으면 그대로 반환, PENDING 재사용, 없으면 max seq+1 로 생성).
    `DailyMissionInstanceScheduler.createOrGetTodayInstance` 는 남아 있지만 운영 코드 호출처가 없다.
  - 수행 시작·다음 인스턴스 생성 모두 `daily_execution_limit` 을 본다 — 완료 수는 같은 `baseMissionId`(미션북 템플릿) 합산(QA-120, 삭제 후 재추가
    우회 방지). 시작 시 초과면 `CustomException("050110", "error.mission.daily_limit_exceeded", {max})`.
- 미션 정보 스냅샷 저장 (미션 변경 시 과거 기록 보존)
- 다중 실행 지원 (시퀀스 번호로 일일 복수 완료 추적) — 완료 saga 의 `CreateNextPinnedInstanceStep` 이 같은 날 seq+1 PENDING 을 자동 생성
  (`daily_execution_limit` 도달 시 생략, insert 는 `DailyMissionInstanceCreator`(REQUIRES_NEW) + seq 충돌 시 최대 3회 재조회·재시도, LUT-539). 이 2회차는 자정에 MISSED 가 되므로 **월간 리포트 예정 수에서는 2회차 이상 미완료를 제외**한다
  (`countScheduledInPeriod`: seq 1 전 상태 + seq≥2 COMPLETED, LUT-566).

API 라우팅 — Strategy Pattern (`MissionExecutionStrategy` 인터페이스):

```java
// MissionExecutionStrategyResolver.resolve(missionId, userId) — 참여 미션의 isPinned 로 선택
// (MissionExecutionService / MissionExecutionQueryService 가 사용)
// PinnedMissionExecutionStrategy  → DailyMissionInstanceService 위임
// RegularMissionExecutionStrategy → MissionExecution 직접 처리
// 완료는 양쪽 모두 MissionCompletionSaga (Regular/Pinned 분기)
```

**Strategy 메서드** (9개): `startExecution`, `skipExecution`, `completeExecution`, `uploadExecutionImages`(다중, 기존+신규 합산 5장 초과 시 예외),
`deleteExecutionImageByUrl`, `shareExecutionToFeed`, `unshareExecutionFromFeed`, `updateExecutionNote`, `getExecutionByDate`.
후처리 메서드는 `instanceId`(고정 미션의 특정 회차 지정)를 받고, `instanceId` 없는 하위 호환 default 오버로드가 있다(QA-53 이후 단수 image 메서드 제거).

## Mission Execution Mode (수행 방식)

미션의 수행 방식을 결정하는 `MissionExecutionMode` enum:

```java
TIMED   // 시간 측정 (기본값) — 120분까지 분당 1 EXP, 초과 구간 5분당 1 (LUT-568, LUT-696 60→120), 4시간 초과 시 자동종료
SIMPLE  // 수행 여부 — 즉시 완료, 고정 +10 EXP (LUT-568: 5 → 10)
```

- `Mission.executionMode` 필드로 미션 생성 시 선택 (TIMED/SIMPLE)
- `MissionExecutionLifecycle.complete(boolean awardSimpleExp)`에서 SIMPLE 모드 분기 — `awardSimpleExp=false`면 EXP 0
- SIMPLE 모드는 최소 수행 시간 제한 없음, 자동완료 불필요
- **SIMPLE 일일 EXP 한도 (QA-130)**: 하루 `SIMPLE_DAILY_LIMIT(10)`회까지 EXP +10 지급, 초과 시에도 수행은 가능하지만 EXP=0 처리
  - 카운트는 일반(`MissionExecution`) + 고정(`DailyMissionInstance`) SIMPLE 완료 합산 (mission 단위가 아닌 **유저 단위**)
  - 한도 도달 여부는 `MissionExecutionService.isSimpleDailyLimitReached(userId, date)`로 조회
  - 실제 EXP 0 처리는 Saga 단계(`CompleteExecutionStep`/`CompletePinnedInstanceStep`)에서 카운트 체크 후 `lifecycle.complete(false)` 호출
  - 응답 DTO(`MissionExecutionResponse`/`DailyMissionInstanceResponse`)의 `daily_simple_exp_capped` 플래그로 프론트 안내

## Mission EXP 공식 (LUT-568) — `missionservice/domain/policy/MissionExpPolicy`

공식의 단일 출처. 출처(개인·길드·미션북) 무관, `execution_mode` 기준으로만 적용. 프론트는 서버 값을 **표시만** 한다(재구현 금지).

| 모드 | 공식 | 예 |
|---|---|---|
| 체크(SIMPLE) | 완료당 **10**, 하루 10회까지 | 체크 10개 = 100 |
| 타이머(TIMED) | **120분까지 분당 1, 초과 구간 5분당 1**(`timedExp`, LUT-696 — 예전 60분). 산정 상한 240분(자동 종료 시각). 완료 기본 EXP 없음(쪼개기 유인 방지: 10분×12 = 120분×1 = 120) | 33분 = 33, 90분 = 90, 240분 = 120+24 = **144** |
| 체크 일일 마일스톤 | 당일 체크 완료 **3개째 +20, 5개째 +20**(각 1회). TIMED 완료는 집계 제외, 한도 초과로 EXP 0 인 체크 완료도 횟수에 포함 | 체크 5개 = 50 + 40 = 90, 체크 10개 = 140 |

- 목표시간 도달: 미션북(`source=SYSTEM`) = `timedExp(target) + bonusExpOnFullCompletion`, 유저 생성(USER/GUILD) = `timedExp(target)` 캡.
  미달 = `timedExp(실제 분)`. 목표 없는 레거시 타이머는 `timedExp(min(실제, 240))`(LUT-696 — 예전 480). 240분 목표는 이제 240 이 아니라 144 다.
- **마일스톤 판정은 완료 Step** (`CompleteExecutionStep`/`CompletePinnedInstanceStep`)이 일일 한도와 **같은 카운트·같은 날짜 경계**
  (`executionDate`/`instanceDate`, 일반+고정 합산)로 "이번 완료 포함 누계 == 3 또는 5" 를 검사해 `context.markDailyMilestone` 로 기록하고,
  **`GrantDailyMilestoneBonusStep`**(필수 Step, `GrantUserExperience` 직후)이 `ExpSourceType.DAILY_MISSION_MILESTONE` /
  `sourceId=마일스톤 수` / 카테고리 `기타`(출석과 동일 — 일별 합계·MVP 집계 포함)로 별도 이력을 남긴다. 실패 시 완료 전체가 보상된다
  (누계가 3·5 를 지나면 다시 줄 기회가 없다). 동시 완료 레이스는 일일 한도와 같은 수준(락 없음)으로 수용한다.
- 응답: 완료 응답에 `milestone_bonus_exp`/`milestone_count`(미도달 시 필드 생략). 월간 캘린더(`/executions/monthly`)에
  `daily_rewards: { "yyyy-MM-dd": [ {type: ATTENDANCE|DAILY_MISSION_MILESTONE, exp, milestone?} ] }` — 경험치 이력(EVENT=출석,
  DAILY_MISSION_MILESTONE)을 (날짜·출처·sourceId) 순합으로 복원(환수된 건은 합 ≤ 0 이라 제외). `daily_exp` 는 유지(구버전 폴백).
  같은 응답의 `shielded_dates[]` = 그 달 연속 실천 방어권으로 덮인 날(유저 `preferred_timezone` 로컬 날짜, 조회 실패는 빈 목록, LUT-924),
  `daily_missions[날짜][].translation` = 내가 만들지 않은 미션의 이름 번역(제목만, LUT-914).
- 스케줄러 자동 종료(4시간 초과, 목표 없는 레거시) EXP 는 `autoCompleteExp(base-exp)` = `min(설정값, timedExp(240)=144)` — 설정 120 은
  그대로 120 이다(LUT-696 전엔 96 으로 클램프). "정상 완료의 절반" 패널티를 유지하려면 config `mission.execution.base-exp` 를 72 로 내릴 것(코드 변경 불필요).
- 길드 EXP 는 유저 EXP 와 같은 값(체크 10)이라 길드 포인트(`floor(min(일 EXP,60)/10)`)는 체크 6개로 상한 6점. 마일스톤 보너스는 길드 EXP 에 포함하지 않는다.
- 어드민 미션북 템플릿 `target_duration_minutes` 도 유저 생성과 동일하게 `@Max(240)`.

## 미션 완료 응답의 레벨업 정보 — `leveled_up` · `new_level`

웹이 "레벨이 오른 순간" 축하 화면을 띄우는 근거. 완료 응답(`MissionExecutionResponse`)에 싣는다.

| API | 필드 자리 |
|---|---|
| `PATCH /api/v1/missions/{missionId}/executions/{executionDate}/complete` | `value.leveled_up`, `value.new_level` |
| `POST /api/v1/missions/recommended/{recommendedId}/complete` | `value.execution.leveled_up`, `value.execution.new_level` |

- `leveled_up`(boolean) — 이번 요청에서 준 경험치 **전부**(미션 경험치 + 체크 일일 마일스톤 보너스)의 전후 레벨로 판정한다. 완료 응답에는 늘 있고(true·false),
  같은 DTO 를 쓰는 다른 응답(시작·조회·메모·오늘 목록 등)에는 없다. 클라이언트는 정확히 `true` 일 때만 레벨업으로 본다 — 필드가 없는 구 서버 응답은 레벨업 아님.
- `new_level`(number) — `leveled_up` 이 true 일 때만 있다. 한 번에 두 레벨 이상 올랐으면 최종 레벨.
- 일반 미션·고정 미션(일일 인스턴스) 모두 같다(고정 미션은 `DailyMissionInstanceResponse` 에 채운 값을 `fromDailyInstance` 가 옮긴다). 목표 시간 자동 종료(`autoEnded=true`)도 같은 완료다.
  웹의 완료 호출은 첫 번째 API 하나다 — 미션 탭 체크, 수행 화면, 탑 안 완료, 추천 미션 카드(시작 API 뒤 완료 API).
- **판정은 Saga 컨텍스트의 전후 레벨**(`MissionCompletionContext.isLeveledUp`): 지급 전 레벨은 `GrantUserExperienceStep` 이 지급 직전에 읽고, 지급 뒤 레벨은
  **지급 결과**(`GamificationQueryFacade.addExperienceOnce` 반환 값)의 레벨이다. `GrantDailyMilestoneBonusStep` 이 보너스 지급 결과로 한 번 더 고친다. 응답을 만들려고 경험치를 다시 조회하지 않는다.
  - 지급 뒤에 다시 조회하지 않는 이유: 지급 결과가 이미 레벨을 준다. 지급 뒤에 실패할 수 있는 호출을 이 Step 에 더하면 Step 이 실패로 끝나고 다시 실행된다.
  - 지급은 멱등 키로 한 번만 반영된다(아래 "미션 완료 지급의 멱등 키" 절). Step 이 다시 실행되면 지급은 건너뛰고 그 지급 직후의 레벨을 돌려받는다. 지급 전 레벨은 처음 읽은 값을 그대로 둔다(다시 읽으면 지급 뒤의 레벨이 나온다) — 그래서 다시 실행된 완료도 레벨업을 맞게 판정한다. 예전엔 지급은 커밋됐는데 그 뒤에 호출이 실패하면 재시도(최대 2회)가 경험치를 다시 줬다.
  - 지급 전 레벨을 읽지 못하거나 지급 결과에 레벨이 없으면 완료는 그대로 성공하고 `leveled_up: false` 다(판정 실패가 완료를 막지 않는다).
- 경우별 값:

  | 경우 | `leveled_up` | `new_level` |
  |---|---|---|
  | 이번 완료로 레벨이 오름 | true | 새 레벨 |
  | 두 레벨 이상 오름 | true | 최종 레벨 |
  | 미션 경험치로는 모자라고 마일스톤 보너스(3·5개째 +20)로 오름 | true | 새 레벨 |
  | 레벨 그대로 (체크 일일 한도로 경험치 0 인 완료 포함) | false | 없음 |
  | 누적 마이너스 경험치(`exp_debt`)를 갚느라 실제로 오른 양이 모자람 — 받을 금액(`exp_earned`)으로는 닿아도 | false | 없음 |
  | 추천 미션 원탭 완료의 멱등 재생(같은 `Idempotency-Key`) — 이번 요청에서 준 경험치가 없다 | false | 없음 |
  | 전후 레벨을 알 수 없음 | false | 없음 |

  이미 완료한 수행을 다시 완료하면 응답이 아니라 오류다(예전 그대로).
- 서버가 혼자 끝내는 완료(4시간 자동 종료 스케줄러·자정 자동 완료)는 응답이 없어 대상이 아니다. 레벨업 알림(`LEVEL_UP`)은 어느 경로든 지금처럼 나간다.
- 한계: 지급 전 레벨 읽기와 지급이 서로 다른 트랜잭션이라, 같은 유저의 완료 두 건이 거의 동시에 처리되면 둘 다 true 가 될 수 있다.
- 검증: app `MissionCompletionLevelUpIntegrationTest`(H2 — 실제 완료 Saga 로 일반·고정·마일스톤 보너스·누적 마이너스 경험치를 저장된 레벨과 대조).

## 레벨업 구독 권유 기록 — UI 환경설정의 `subscription_offer_*` 3개

웹은 구독하지 않은 유저가 레벨 2·10 에 닿으면 구독 화면으로 자동 이동하고, 20·30… 에서는 축하 화면에 버튼만 보인다("나중에" 를 2번 누르면 자동 이동을 끄고, 마지막 자동 이동 뒤 30일 안에는 버튼으로 낮춘다).
**그 판정은 전부 웹이 한다.** 서버는 판정에 쓰는 기록 3개를 계정에 저장하고 돌려주기만 한다 — 기기에만 두면 재설치·다른 기기에서 다시 권유한다.
레벨이 올랐다는 신호는 위 절의 완료 응답(`leveled_up`)이다.

`GET` · `PUT /api/v1/users/me/preferences`(`UserUiPreferenceService`, 표 `user_ui_preference`, Flyway user `V1_2_2_001`)

| 필드 | 타입 | 기본값 | 칸 |
|---|---|---|---|
| `subscription_offer_dismiss_count` | number | 0 | `INTEGER NOT NULL DEFAULT 0` |
| `subscription_offer_last_auto_at` | string 또는 null | null | `TIMESTAMP` (UTC) |
| `subscription_offer_shown_levels` | number[] | `[]` | `VARCHAR(2000)` — 쉼표 구분(`LongListConverter`), 비면 NULL |

- **응답에는 세 필드가 늘 있다**(GET·PUT 모두, 행이 없는 유저도). 시각이 null 이어도 키를 뺀 채로 내리지 않는다:
  `{"subscription_offer_dismiss_count":0,"subscription_offer_last_auto_at":null,"subscription_offer_shown_levels":[]}`.
  웹(`level-up-offer-state.ts`)은 세 필드 중 하나라도 있으면 이 값을 아는 서버로 보고, 하나도 없으면 구 서버로 보아 `PUT` 을 보내지 않고 기기 저장만 쓴다. 응답 DTO 에 NON_NULL 을 걸면 안 된다.
- `PUT` 은 다른 필드와 같은 부분 수정이다. 웹이 보내는 본문:

  | 때 | 본문 | 바뀌는 것 |
  |---|---|---|
  | 레벨 2 자동 이동 | `{"subscription_offer_shown_levels":[2],"subscription_offer_last_auto_at":"2026-12-18T01:23:45"}` | 목록·시각 (횟수 그대로) |
  | 레벨 20 버튼이 보임 | `{"subscription_offer_shown_levels":[2,10,20]}` | 목록만 |
  | "나중에" 첫 번째 | `{"subscription_offer_dismiss_count":1}` | 횟수만 |

  - null 이거나 보내지 않은 필드는 바꾸지 않는다. 그래서 시각은 지울 수 없다(지울 일이 없다).
  - 횟수·시각은 **보낸 값으로 바꾼다** — 서버가 더하거나 큰 쪽을 고르지 않는다. 목록은 **통째로** 바꾼다(빈 배열 = 비움).
    기기 값과 서버 값을 합치는 일(횟수는 큰 쪽 + 1, 레벨은 합집합)은 웹이 하고 그 결과를 보낸다.
- **범위 밖 값은 거절하지 않고 다듬는다.** 이 저장은 화면 흐름 뒤에서 조용히 돌기 때문에, 값 하나 때문에 저장 전체가 400 으로 끊기지 않게 한다.

  | 값 | 다듬는 규칙 |
  |---|---|
  | 횟수 | 음수 → 0, 9,999 초과 → 9,999 (웹은 2 이상인지만 본다) |
  | 레벨 목록 | null·0 이하·99,999 초과·중복을 빼고 오름차순. 300개를 넘으면 **높은 레벨 쪽 300개**를 남긴다 — 레벨은 올라가기만 하므로 낮은 레벨의 기록은 다시 쓰이지 않는다. 다섯 자리 × 300개 + 쉼표 = 1,799자라 칸(2000자) 안에 든다 |
  | 시각 | 초 아래를 버린다 |

  거절(400)은 형식 오류뿐이다 — 읽을 수 없는 시각(`+09:00` 같은 오프셋이 붙은 값 포함), 숫자가 아닌 횟수.
- **시각 형식**: `LocalDateTime` 으로 받는다 — UTC, 시간대 표시 없이 초까지(`2026-12-18T01:23:45`). 끝에 `Z` 가 붙어 있어도 받는다(서버가 내려 준 모양 그대로 되돌려 보내도 된다).
  응답은 이 프로젝트의 다른 시각 필드와 같이 `2026-12-18T01:23:45Z` 다(`LmObjectMapper` 가 모든 `LocalDateTime` 에 `Z` 를 붙인다). 미래 시각인지는 보지 않는다 — 보낸 값 그대로다.
- 탈퇴는 이 표를 건드리지 않는다(예전 그대로 행이 남는다). 완전 삭제 스크립트(`docs/scripts/delete_user`)는 `user_ui_preference` 를 유저 단위로 지우므로 새 칸도 함께 지워진다.
- 검증: app `UserUiPreferenceSubscriptionOfferIntegrationTest`(H2 — 요청마다 커밋하고 다시 읽어 칸 매핑·변환기·칸 길이·시각 왕복, 서버 ObjectMapper 로 본 응답 모양).

## User Level Curve (LUT-570) — `meta_db.user_level_config`

`required_exp(L)` = 레벨 L-1 → L 비용, `cumulative_exp(L)` = 레벨 L 도달 누적(= Σ required 2..L), 레벨 1 = 0/0.
레벨업 판정(`UserExperienceService.processLevelUp`)은 **현재 레벨 + 1 행**의 `required_exp` 와 `current_exp`(현재 레벨 안에서
쌓인 값)를 비교한다. 응답의 `next_level_required_exp` 도 같은 행을 봐야 한다 — LUT-570 전엔 현재 레벨 행을 읽어 2~11 레벨이
전부 500 인 균일 곡선에선 드러나지 않던 off-by-one 이 있었다. 테이블이 비면 기본 공식 `100 + (L-1)×50`, 최대 레벨이면 null.

아래 표 값은 DB 데이터(meta_db `user_level_config`, Flyway 에 없음)라 코드로 확인할 수 없다. 기본 공식은 `UserExperienceService` 에 있다.

| L | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11+ |
|---|---|---|---|---|---|---|---|---|---|---|
| required | 50 | 150 | 200 | 300 | 400 | 500 | 600 | 800 | 1000 | 1000 (12+ 는 `cum = 1000L − 6000`) |
| cumulative | 50 | 200 | 400 | 700 | 1100 | 1600 | 2200 | 3000 | 4000 | 5000 |

- 곡선을 바꿀 때 **테이블만 바꾸면 안 된다**: 판정이 증분식이라 옛 임계값 기준 `current_exp` 를 들고 간다. `total_exp` 로
  `current_level = max{L : cum(L) ≤ total}`, `current_exp = total − cum(level)` 을 재산정하는 SQL(상향만·멱등, sql 1.1.3 V002)이 동반돼야
  하고, 적용 후 Redis `userLevelConfigs::*`(all + 레벨별 키) 를 지운다. SQL 재산정은 LEVEL_UP 푸시·피드를 타지 않고, 레벨업 다이아는
  `last_rewarded_level` 이후분을 다음 자연 레벨업 때 받으며, 레벨 달성 업적은 상태 기반이라 다음 앱 접속 때 소급 완료된다.
- 상점 등급(`LevelRarityPolicy`: <3 COMMON, <10 UNCOMMON)·레벨 랭킹은 재산정 즉시 반영. 길드 레벨 테이블은 별개.

## Mission 생성 멱등성 (LUT-577) — `missionservice/application/MissionIdempotencyService`

`POST /api/v1/missions` 는 요청 헤더 `Idempotency-Key`(UUID, 클라이언트 생성)를 받는다. 네트워크가 나쁠 때 요청은 서버에 도착해 미션이 만들어졌는데
응답만 유실되면 클라이언트 가드(LUT-293 `isSubmittingRef`)는 재시도를 막지 못한다 — 서버가 같은 시도를 알아보는 키가 필요하다.

| 상황 | 동작 |
|---|---|
| 헤더 없음 | 기존처럼 매번 생성 (구버전 앱 호환, 필수 아님) |
| UUID 형식 아님 | **400** `050401` `error.mission.idempotency_key.invalid` |
| 처음 보는 키 | `mission_idempotency_key` 에 PROCESSING 선점 → 미션 생성 + COMPLETED(응답 JSON 보관)를 한 트랜잭션으로 → **200** (상태 코드는 기존 유지) |
| 같은 유저·같은 키·완료 | 새로 만들지 않고 **저장된 응답 그대로**(같은 `id`). 본문이 없으면 `mission_id` 로 재조회 |
| 같은 키·처리 중(동시 요청) | **409** `050402` `error.mission.idempotency_key.in_progress` — 같은 키로 재시도하면 완료 응답 |
| 같은 키·다른 유저 | 유니크가 `(user_id, idempotency_key)` 라 충돌 없음, 각각 생성 |
| 선점 후 5분 넘게 PROCESSING (JVM 중단 등) | stale 로 보고 행을 지운 뒤 새 요청으로 처리 |
| 24시간 경과 | `MissionIdempotencyKeyCleanupScheduler`(매시 15분 KST)가 삭제. 삭제 전에 같은 키가 와도 그 자리에서 새 요청으로 취급 |

- 트랜잭션 경계는 `MissionIdempotencyTxService` 가 가진다. 선점(claim)·해제(release)는 **REQUIRES_NEW** — 유니크 충돌이 호출자 영속성 컨텍스트를
  오염시키지 않고(LUT-538 패턴), 선점 행이 즉시 커밋돼 다른 인스턴스의 동시 요청도 충돌을 본다. 생성이 실패하면 호출자가 선점 행을 release 해
  같은 키 재시도가 다시 생성을 시도할 수 있다.
- 400/409 는 플랫폼 `CustomException`(항상 500) 대신 `MissionIdempotencyException` + 미션 로컬 어드바이스 `MissionIdempotencyExceptionHandler`
  (user-service `JwtExceptionHandler` 와 같은 구조)가 응답한다. 본문은 다른 에러와 같은 `ApiResult`(code + 현지화 message).
- 키는 trim + 소문자로 정규화해 저장한다. 다른 생성 API(길드·댓글)로의 확장은 별도 티켓.
- 웹은 `useIdempotencyKey` 훅(LUT-578, 개인·길드 미션 생성 페이지)으로 키를 발급·전송한다. 브라우저에서 보내려면 `SecurityConfig` CORS
  허용 헤더에 `Idempotency-Key` 가 있어야 한다(LUT-587 — 누락 시 preflight 에서 막혀 요청이 서버에 오지 않는다).

## 첫 미션 온보딩 추천 미션 (LUT-782) — `missionservice/application/RecommendedMission*`

가입 직후 미션 0개인 빈 화면 대신 **누르면 바로 시작되는 추천 미션**을 준다(웹 환영 모달·미션 탭 빈 화면 LUT-784, 어드민 관리 LUT-783).

- 표 `recommended_mission`(mission_db, Flyway `mission/V1_1_6_001`): 이름 ko(필수)·en·ja·zh·ar(zh 는 LUT-918) · 카테고리 ID(meta_db, FK 없음) · `execution_mode` TIMED·SIMPLE · 타이머 목표 분(1~240, 체크는 NULL — DB 제약) · 이모지 · 활성 · 순서.
  초기 6개(물 한 잔·5분 독서·10분 산책·책상 정리·5분 스트레칭·오늘 할 일 3개 — 카테고리 1 운동·5 독서·10 일상, dev·prod 같은 ID). 표가 비어 있을 때만 넣는다(`WHERE NOT EXISTS`). zh 칸은 mission `V1_2_0_002` 가 더했다.
- `GET /api/v1/missions/recommended`(로그인) — 켜진 것만 순서대로, 이름은 Accept-Language(비면 한국어).
- `POST /api/v1/missions/recommended/{id}/start`(로그인, `Idempotency-Key` 선택) — **한 트랜잭션**에서 내 미션 생성(일반·공개·`source=USER` — 미션북 다이아 없음, 이름 5개 언어 복사, 꺼진 카테고리는 빼고 생성, 생성 한도 20개 동일) + 오늘 수행 시작.
  진행 중인 미션이 있으면 기존 시작과 같은 오류이고 만든 미션도 롤백된다(생성 이벤트는 AFTER_COMMIT 이라 안 나감). 체크 미션도 시작만 — 완료는 기존 완료 API. 없거나 꺼진 추천 **404** `050501`. 응답 `{mission, execution}`(기존 미션 조회·시작 응답 모양).
  멱등 키는 미션 생성과 같은 표·규칙(`MissionIdempotencyService.runOnce`) — 재요청은 저장된 응답, 본문을 못 읽으면 미션만(실행 null).
- `POST /api/v1/missions/recommended/{id}/complete`(로그인, `Idempotency-Key` 선택, LUT-803) — **체크(SIMPLE) 추천 전용 원탭 완료**: 내 미션 생성 + 오늘 수행 시작 + 완료를 한 요청에서 한다.
  체크 미션은 "수행 중"을 거치지 않는다 — `/start` 는 미션을 만들며 수행을 시작해, 화면의 확인("다 했으면 눌러 주세요")이 떠 있는 동안 체크 미션이 수행 중으로 잡히고 타이머가 돌았다.
  화면은 **확인을 누른 뒤에** 이 API 를 한 번 부르고, "나중에 할게요"면 아무것도 부르지 않는다(미션이 생기지 않는다). 타이머(TIMED) 추천은 지금처럼 `/start`.
  - 순서: ① 생성 + 시작(한 트랜잭션, **먼저 커밋**) → ② 기존 완료 Saga. 한 트랜잭션으로 묶지 못한다 — Saga step 이 `REQUIRES_NEW` 라 커밋된 수행만 읽는다. ②가 실패하면 ①을 되돌린다(수행 취소 + 미션 삭제) → 수행 중인 미션이 남지 않는다.
    ①과 ② 사이(한 요청 안, 수십 ms)에는 수행 중이 잠깐 커밋돼 있고 시작·종료 이벤트도 기존 체크 미션(시작 API → 완료 API)과 똑같이 나간다.
  - 경험치·체크 일일 한도(`daily_simple_exp_capped`)·마일스톤 보너스는 기존 완료와 같은 Saga 가 판정한다. 피드는 만들지 않는다(공개범위 미지정 = PRIVATE). 완료 횟수 제한은 기존 완료 API 와 같은 한도(`missionCompletion`, 1분 10회)를 함께 센다.
  - 응답 `{mission, execution}` — `execution` 은 기존 완료 응답 모양(`exp_earned`·`daily_simple_exp_capped`·`leveled_up`·`new_level` 등 — 멱등 재생은 `leveled_up: false`). 타이머 추천이면 **400** `050503`, 없거나 꺼진 추천 404 `050501`, 진행 중인 미션이 있으면 기존 시작과 같은 오류.
  - 멱등 키는 시작과 같은 표·규칙. 완료가 Saga 라 키 완료를 같은 트랜잭션에 못 묶어 **완료가 끝난 뒤** 표시한다(`MissionIdempotencyTxService.complete`) — 표시가 실패해도 완료 결과는 돌려준다.
  - 코드: `RecommendedMissionCompleteService`(트랜잭션을 열지 않는다 — `RecommendedMissionService` 안에 두면 자기 호출이라 `start` 의 트랜잭션이 걸리지 않는다).
- 만든 미션에 `mission.recommended_mission_id` 를 남겨 어드민 성과(시작 수 = 만든 미션 수, 완료 = 그중 COMPLETED 수행이 있는 미션 수, 유저가 지운 미션 제외)를 낸다.
- 어드민 내부 API `/api/internal/recommended-missions`(목록·단건·작성·수정·삭제·활성 토글·`PUT /reorder` 전체 ID) — 입력 오류 **400** `050502`(타이머 목표 시간 없음·꺼지거나 없는 카테고리·순서 목록 불일치).
- 마이페이지 `user_info.has_completed_mission` = 누적 완료 수 > 0 — 웹이 첫 완료 축하를 한 번만 띄우고 분석 `is_first` 에 쓴다.

## Mission 생성 한도 (QA-130 · QA-138)

사용자별 **활성** PERSONAL 미션 최대 20개 (`Mission.MAX_PERSONAL_MISSIONS_PER_USER`, QA-138 에서 30 → 20 + 활성만 카운트):

- **길드 미션(GUILD)은 카운트 제외 / 무제한**
- 검증: `MissionService.validateMissionCreationLimit(userId, type)`(private) — `type != PERSONAL`이면 통과. `createMission` 과
  미션북 추가(`createMissionFromTemplate`) 양쪽에서 호출
- 카운트 쿼리: `MissionRepository.countActivePersonalByCreatorId(creatorId)` — `type=PERSONAL AND isDeleted=false` + **본인 참여 상태
  PENDING/ACCEPTED/IN_PROGRESS** 만(완료·이탈·실패 제외 → "나의 미션" 목록과 같은 정의)
- 초과 시: `CustomException("050104", "error.mission.creation_limit_exceeded")` (i18n ko/en/ja/ar/zh)
- 미션북에서 추가한 미션(`source=SYSTEM, type=PERSONAL, creatorId=본인`)도 카운트에 포함

## Feed Visibility at Execution (피드 공개범위)

피드 공개범위를 미션 생성이 아닌 **실행 완료 시** 선택:

- **완료만으로는 피드가 생성되지 않는다** (LUT-318). 피드 작성 여부는 완료 후 유저가 미션 상세 등록(기록 공유)에서
  공개범위를 직접 선택할 때 결정된다
- `MissionExecutionController.completeExecution()`의 `feedVisibility`(PUBLIC/FRIENDS/GUILD/PRIVATE)는
  "완료와 동시에 공유" 케이스용 선택 파라미터 — 웹 완료 버튼은 보내지 않으며, 미지정 시 PRIVATE 취급(공유 의사 없음 = 피드 미생성)
- `Users.preferredFeedVisibility` — **공개범위 기본 설정** (LUT-280): 마이페이지 설정 메뉴에서만 변경 (단일 소스).
  용도는 **미션 생성 폼·미션 상세 등록 폼의 프리필 값** 뿐 — 완료 시 자동 공유 의사가 아님 (LUT-318).
  완료 시 명시 선택해도 이 값을 덮어쓰지 않음 (기존 last-used 방식 폐기)
- `GET/PUT /api/v1/mypage/preferred-feed-visibility` — 공개범위 기본 설정 조회/수정.
  웹 미션 생성/피드 작성 폼이 이 값을 기본값으로 주입
- Saga의 `CreateFeedFromMissionStep`은 `context.getFeedVisibility()`를 직접 사용
- **피드 중복 생성 방지**: `shareExecutionToFeed()`에서 기존 피드가 있으면 업데이트, 없으면 생성
  (`FeedCommandService.updateFeedContentByExecutionId()`)
- **피드 응답의 미션 카테고리명** (LUT-560): `ActivityFeedResponse.mission_category_name` — 피드의 `category_id` 를 Accept-Language 기준
  표시명으로 풀어 내린다 (`FeedQueryService.enrichMissionCategoryNames`, 페이지 단위 distinct 1회 조회·메타 실패 시 생략). `category` 는
  활동 분류(MISSION/ACHIEVEMENT…)라 이름을 분리했다. 비미션 피드는 null. 웹 피드 상세는 이 값을 cyan 칩으로, `visibility` 를
  공개범위 태그(작성글 목록과 같은 `getFeedVisibilityLabel`)로 열람자 전원에게 노출한다.
- **볼 수 없는 피드는 403, 없는 피드는 404** (LUT-954): 공개범위 판정은 `FeedAccessChecker`(PUBLIC 은 누구나, PRIVATE 는 본인, FRIENDS 는 본인+친구,
  GUILD 는 본인+같은 길드원 — 비로그인은 PUBLIC 만)다. 판정에 걸리면 `FeedAccessDeniedException` → 403 `000720`, 피드가 없으면 `FeedNotFoundException` → 404 `000600`
  (`FeedExceptionHandler`). 예전엔 둘 다 500 이었다. 본문 `code`·`message` 는 그대로다. 상세는 CLAUDE.md "Exception Handling".

## Feed Search Type (홈피드 필터)

홈 피드 조회 시 필터별 뷰:

```java
FeedSearchType { ALL, FRIENDS, GUILD, MINE }
```

- `GET /api/v1/feeds/public?searchType=FRIENDS` — 피드 API에 searchType 파라미터
- `GET /api/v1/bff/home?feedSearchType=GUILD` — BFF에 feedSearchType 파라미터
- `FeedQueryService.getFilteredFeeds()` — searchType별 분기
  - FRIENDS: `findFriendsFeeds(friendIds)` (친구의 PUBLIC+FRIENDS 피드). 친구가 없으면 빈 페이지
  - GUILD: `findGuildOnlyFeedsByGuildIds(guildIds, excludedUserIds)` (내 길드들의 GUILD 공개 피드, 차단 유저 제외)
  - MINE: `findPublicFeedsByUserId()` (내 피드, PRIVATE 제외)
- **본인 피드 제외** (LUT-559): FRIENDS·GUILD 탭은 **다른 유저의 피드만** — FRIENDS 는 friendIds 에서 본인을 빼고, GUILD 는 본인을
  `excludedUserIds`(NOT IN) 에 넣어 WHERE 로 제외한다(count 쿼리에도 같이 걸려 `total_elements` 정합). 내 피드는 ALL·MINE 에서만 보인다.
  QA-168 때 "내가 친구공개로 올린 피드도 친구 탭에 보이게" 본인을 friendIds 에 넣었던 정책은 폐기됐다.
- **카테고리와의 조합**: `searchType`이 ALL 이 아니면 `categoryIds`는 **무시**된다 (`ActivityFeedController`·`BffHomeService` 모두
  searchType 분기가 우선). 탭 필터와 카테고리 필터는 동시에 적용되지 않는다.
- **카테고리 복수 선택** (LUT-548): `categoryIds`(쉼표 구분 또는 반복 파라미터, OR) → `FeedQueryService.getPublicFeedsByCategories`.
  `categoryIds` 가 있으면 구버전 단일 `categoryId` 는 무시(`ActivityFeedController.resolveCategoryIds`, 없을 때만 단일값 폴백). 선택 저장은
  `user_ui_preference.home_feed_category_ids`(CLAUDE.md "UI 환경설정").

## Mission Feed Sync (미션 기록 ↔ 피드 동기화)

미션 실행의 note/image 변경 시 연관된 ActivityFeed에 자동 동기화 (`MissionFeedEventListener`, AFTER_COMMIT + `@Async`, 실패는 로그만):

- `MissionFeedNoteChangedEvent` → `FeedCommandService.updateFeedDescriptionByExecutionId()`
- `MissionFeedImageChangedEvent`(현재 이미지 URL 전체 목록) → `FeedCommandService.updateFeedImagesByExecutionId()` (QA-53 다중 이미지)
- `MissionFeedUnsharedEvent` → `deleteFeedByExecutionId()` (공유 취소 = 피드 삭제). `MissionDeletedEvent`(미션 소프트 삭제)는 피드를 **유지**한다
- 일반(`RegularMissionExecutionStrategy`)·고정(`DailyMissionInstanceService`) 모두 공유 여부와 무관하게 항상 이벤트 발행 (Saga 생성 PRIVATE 피드도 동기화)

## Mission Template Propagation (템플릿 수정 전파)

어드민에서 `MissionTemplate`의 정책값을 수정하면 이미 복제된 Mission에도 전파 (QA-160):

- `MissionTemplateAdminService.updateTemplate()` → `MissionRepository.updateRewardFieldsByBaseMissionId()`
- `duration_minutes`, `target_duration_minutes`, `bonus_exp_on_full_completion` 일괄 업데이트 (`baseMissionId` 기반, 미삭제 미션만).
  `expPerCompletion` 은 템플릿 컬럼이 없어 대상 아님

## Mission Soft Delete (미션 소프트 삭제)

미션 삭제 시 물리적 삭제 대신 소프트 삭제 사용:

- `Mission.isDeleted` (boolean) + `Mission.deletedAt` (LocalDateTime) — `Mission.delete()`
- 목록 조회 시 `isDeleted=false` 필터링. 연결된 피드는 남는다(위 "Mission Feed Sync")
- **지운 미션의 수행 기록은 과거 사실이라 남긴다** (LUT-789): 주간·월간 캘린더, 월간 리포트(예정·완료 수·분포·EXP 합), 기록 시간 수정의 겹침 검사가
  모두 지운 미션의 기록을 포함한다 — 삭제는 "앞으로 안 한다" 이지 "한 적 없다" 가 아니다(EXP·레벨·통계·클리어 이력 QA-158 도 그대로).
  한 곳에만 삭제 조건을 넣으면 캘린더에 안 보이는 기록 때문에 시간 수정이 거절되는 식으로 어긋난다. `DeletedMissionHistoryQueryContractTest` 가
  해당 쿼리 10개(일반·고정 × 5)에 삭제 조건이 들어오면 실패한다 — 규칙을 바꾸려면 전부 함께 바꿀 것.

## 기록 시간 수정 — 날짜 키 (LUT-850)

`PATCH /api/v1/missions/{missionId}/executions/{executionDate}/time {started_at, completed_at}`(UTC `LocalDateTime` 전체)은 **기록 날짜**로 찾는다 —
일반 미션 `execution_date`, 고정 미션 `instance_date`(그날 가장 최근 완료 인스턴스). 반면 월간·주간 캘린더는 **완료 시각**(사용자 시간대) 날짜로 묶는다(LUT-240).
그래서 자정을 넘긴 기록(22:44 ~ 다음날 02:46)은 묶인 날짜와 기록 날짜가 다르다. 월간 캘린더 항목의 `execution_date` 가 경로에 넣을 날짜이고, 웹 시간표는
나뉜 두 블록 모두 이 값과 원래 시작·종료 전체로 시트를 연다(예전엔 블록 칸 날짜를 보내 다음날 블록이 "해당 날짜의 수행 기록을 찾을 수 없습니다" 였다).
시작·종료는 날짜가 다를 수 있다(시작 < 종료만 검사). 주간 캘린더(다른 사람 프로필)는 읽기 전용이라 이 값을 내리지 않는다.

## 완료한 미션 수행 취소 (LUT-860) — `missionservice/application/MissionExecutionCancel*`

실수로 완료한 미션을 지우는 기능. 미션 기록 화면(`/mission-record`)의 "미션 취소" 버튼이 부른다.

- **API**: `DELETE /api/v1/missions/{missionId}/executions/{executionDate}[?instanceId]` → `{mission_id, execution_date, exp_cancelled, milestone_exp_cancelled, exp_debt}`.
  고정 미션은 `instanceId`(없으면 그 날짜의 마지막 완료 인스턴스). 분당 10회 제한(`missionCancel`).
- **대상**: **오늘 완료한 수행만.** 완료 시각(UTC 저장)을 `X-Timezone` 헤더(없거나 잘못되면 Asia/Seoul)의 날짜로 바꿔 오늘인지 본다 — 자정을 넘겨 끝난 수행은 끝난 날이 기준이다.
  진행 중인 수행은 대상이 아니다(기존 `/skip`).

| 오류 | HTTP | 뜻 |
|---|---|---|
| `050701` `error.mission.cancel.not_found` | 404 | 참여 정보·수행 기록이 없음(남의 인스턴스 포함) |
| `050702` `error.mission.cancel.not_completed` | 400 | 완료한 수행이 아님(대기·진행 중·미실행) |
| `050703` `error.mission.cancel.not_today` | 400 | 오늘 완료한 수행이 아님 |

**처리 순서**

1. `MissionExecutionCancelTxService`(mission 트랜잭션): 수행을 대기(PENDING)로 되돌리고 사진 행을 지운 뒤 flush → 유저 경험치 취소(gamification, 따로 커밋) → 피드 삭제 이벤트(`MissionFeedUnsharedEvent`, 커밋 뒤 피드 쪽이 댓글·좋아요와 함께 지운다).
   경험치 호출이 실패하면 트랜잭션이 롤백돼 수행은 완료 상태로 남는다. flush 를 먼저 하는 이유: 완료 직후 비동기로 도는 Saga 뒤 단계(피드 생성 등)와 겹치면 여기서 충돌이 드러나, 경험치만 빠지고 수행은 완료로 남는 일을 막는다.
2. `MissionExecutionCancelService`(커밋 뒤, 단계마다 실패해도 다음으로 — error 로그): 일일 마일스톤 보너스 회수 → 길드 경험치·포인트 → 통계·스트릭 → 사진 파일 삭제.

**수행 상태**

- 일반 미션: 수행 행을 PENDING 으로(시작·완료 시각, 경험치, 메모, 사진, 공유·자동 종료·길드 경험치 표시 초기화). 참여(`mission_participant`)는 COMPLETED → IN_PROGRESS — "나의 미션"에 다시 보인다.
- 참여 진행도(`progress`)는 일반·고정 모두 완료 때와 같은 계산으로 다시 맞춘다(`UpdateParticipantProgressStep` — 남은 완료 수행·인스턴스가 하나라도 있으면 100, 없으면 0). 고정 미션도 완료하면 100 이 되므로(QA-194, 길드 미션 상세의 "완료" 표시) 하나뿐인 완료를 취소하면 0 으로 돌아간다. 활성 참여(수락·진행 중)만 맞추고 상태는 바꾸지 않는다.
- 고정 미션: 완료하면 다음 회차(PENDING) 인스턴스가 이미 생겨 있으므로, 같은 날 대기 인스턴스가 둘이 되지 않게 맞춘다.
  ① 손대지 않은 다음 회차가 있으면 그것을 지우고 취소한 회차를 PENDING 으로 ② 다음 회차를 이미 진행 중이면 취소한 회차를 지운다 ③ 하루 횟수를 다 채워 다음 회차가 없으면 취소한 회차를 PENDING 으로. 완료 횟수·누적 경험치(`completion_count`·`total_exp_earned`)도 되돌린다.

**경험치** (`UserExperienceService.cancelExperience`)

- 레벨은 내리지 않는다. 현재 레벨 안의 경험치(`current_exp`)에서 빼고, 모자라면 0 까지만 뺀 뒤 남는 양을 `user_experience.exp_debt`(누적 마이너스 경험치, Flyway gamification `V1_1_9_001`)에 쌓는다.
- 다음 미션 경험치(`MISSION_EXECUTION`)를 줄 때 `exp_debt` 를 먼저 갚고 남은 만큼만 더한다. 완료 응답의 `exp_deducted` 가 그 양이다(차감이 없으면 필드 없음). `exp_earned` 는 차감 전 금액 그대로다. 예) 누적 −10, 미션 100 → 90 을 받고 `exp_earned=100`, `exp_deducted=10`.
- 지급 내역: 취소는 전체 금액을 음수 행(`MISSION_CANCEL`)으로, 다음 미션은 원래 금액으로 남긴다 — 기간 합계가 "취소한 미션 0 + 새 미션 100"으로 바로 맞는다.
  기간 합계 쿼리(`ExperienceHistoryRepository` 의 랭킹·MVP·시즌·캘린더 일별)는 `expAmount > 0 OR sourceType IN (MISSION_CANCEL, DAILY_MISSION_MILESTONE)` 로 이 음수 행을 함께 더하고, 순합이 0 이하인 유저는 목록에서 뺀다(`HAVING`).
- 완료 Saga 가 실패해 지급을 되돌릴 때(`GrantUserExperienceStep.compensate` → `revertExperienceGrant`)는 갚았던 `exp_debt` 를 다시 돌려놓는다. 금액과 갚은 양은 지급 행(`experience_history.exp_amount`·`exp_deducted`)에서 읽는다.
- **취소는 그 지급의 멱등 키를 "사용 끝"으로 바꾼다**(유저 경험치·마일스톤 보너스·길드 경험치 모두). 취소한 수행은 대기로 돌아가 다시 완료할 수 있고, 그때 같은 키로 다시 지급돼야 한다. 키 없는 예전 지급과 자동 종료 지급은 키 처리만 건너뛴다(아래 "미션 완료 지급의 멱등 키" 절).
- **일일 마일스톤 보너스**: 체크(SIMPLE) 수행을 취소해 그날 완료 수가 3·5 밑으로 내려가면 그날 받은 그 보너스(+20)를 같이 되돌린다(`DAILY_MISSION_MILESTONE` 음수 행 — 캘린더 보상 행도 사라진다). 마일스톤은 "딱 그 개수가 된 순간" 지급하므로, 되돌리지 않으면 다시 완료할 때 또 받는다.
- 체크 미션 하루 한도(10회)는 완료 수를 그때그때 세므로 취소하면 저절로 돌아온다.

**길드 미션**: 길드 경험치를 빼고(`GUILD_MISSION_EXECUTION` 음수 행 — `guild_experience_history.source_type` 에 CHECK 제약이 있어 새 값을 만들지 않았다), 그 수행으로 쌓인 활동 포인트를 뺀다 —
유저×일자 누적(`guild_member_daily_point.daily_exp`)에서 경험치를 빼고 다시 계산한 포인트와의 차이만큼. LUT-483 "포인트는 단조 증가만"의 유일한 예외다. 길드 레벨은 내리지 않는다.
자동 종료된 수행은 길드 경험치를 실제로 받았을 때(`guild_exp_granted`)만 회수한다(Saga 로 완료한 수행은 받은 것으로 본다).
포인트가 현재 레벨 기준 밑으로 내려간 길드는 그 뒤 적립 때 `GuildExperienceService.processLevelUp` 이 레벨을 유지하고 레벨 안 포인트(`current_point`)를 0 으로 둔다(기준을 다시 넘으면 거기서부터 센다).
이 경우는 정상이라 debug 로그만 남긴다 — LUT-534 의 WARN("재판정 결과가 현재 레벨보다 낮아 유지")은 현재 레벨의 기준값을 읽지 못할 때(설정 캐시 스테일 신호)만 남는다.

**통계·스트릭**: 총 완료 수 −1(Saga 로 완료된 수행만 — 자동 종료(`is_auto_completed`)는 애초에 올리지 않았다). 연속 실천·활동 스트릭은 그날의 첫 실천·첫 활동이 값을 바꾸기 직전 상태를
`user_stats.practice_undo_state`·`streak_undo_state` 에 남겨 두었다가(방어권 사용 포함), 취소 뒤 그날(유저 로컬) 다른 미션 완료가 없으면 그 값으로 되돌린다. 그날 출석했으면 활동 스트릭은 그대로 둔다.
연속 실천을 되돌리면 그 실천 뒤로 덮였던 방어일 기록(`practice_shield_log`)도 지운다(LUT-924, 다시 덮이면 새로 남는다).

**되돌리지 않는 것**: 레벨, 레벨업 다이아·알림·피드, 업적·칭호, 미션북 다이아, 탑의 "오늘 완료" 흔적. 지운 피드에 달렸던 좋아요·댓글 수 통계도 그대로다.

**어드민 카테고리별 미션 수행 통계**(`findCategoryMissionStatsByPeriod`)는 취소 행을 건수(−1)와 경험치에서 빼고, 남은 건수가 없는 카테고리는 목록에서 뺀다.

**알려진 한계**

- "오늘" 판정은 클라이언트가 보낸 `X-Timezone` 을 믿는다 — 시간대를 바꿔 보내면 완료 뒤 24시간 안쪽까지는 취소할 수 있다(다른 시간대 기준 API 와 같은 수준).
- 완료 응답을 받자마자 취소하면, 완료 Saga 의 뒤 단계(통계)가 아직 돌기 전이라 총 완료 수가 1 어긋날 수 있다(수행 행 충돌은 flush 로 막지만 통계에는 그런 장치가 없다).
- 자동 종료(4시간) 때 유저 경험치 지급이 실패했던 수행(스케줄러가 예외를 삼키고 `exp_earned` 만 남긴 경우)을 취소하면 받지 못한 경험치만큼 빠진다. 길드 쪽은 `guild_exp_granted` 로 걸러진다.
- 캘린더 일별 합계(`sumDailyExpByUserIdAndPeriod`)는 PostgreSQL 전용 문법이라 H2 통합 테스트(`MissionCancelExpHistoryQueryIntegrationTest`)에 없다 — 로컬 PostgreSQL 16 에서 직접 실행해 확인했다(2026-11-26).

## 미션 완료 지급의 멱등 키 — `missionservice/saga/MissionGrantKeys`

미션 완료가 주는 지급 세 가지는 키로 한 번만 반영된다. 같은 키의 지급이 다시 오면 경험치를 올리지 않고 그때 결과를 돌려준다. 설계 결정은 `docs/adr/ADR-015`.

| 지급 | 키 | 지급 Step |
|---|---|---|
| 유저 경험치 | `MISSION_COMPLETE:E{수행 ID}` · `MISSION_COMPLETE:P{인스턴스 ID}` | `GrantUserExperienceStep` |
| 체크 일일 마일스톤 보너스 | `MILESTONE:{유저 ID}:{수행 날짜}:{3|5}` | `GrantDailyMilestoneBonusStep` |
| 길드 경험치 | `GUILD_MISSION:E{수행 ID}` · `GUILD_MISSION:P{인스턴스 ID}` | `GrantGuildExperienceStep` |

- 일반 미션의 수행 ID 와 고정 미션의 인스턴스 ID 는 서로 다른 표의 ID 라 겹칠 수 있다. 그래서 `E`·`P` 로 나눈다. 마일스톤 보너스의 날짜는 일일 한도와 같은 경계다(수행의 `execution_date`, 인스턴스의 `instance_date`).
- **저장**: `experience_history.idempotency_key`·`guild_experience_history.idempotency_key`(VARCHAR 150, NULL 을 뺀 부분 유니크 인덱스 — Flyway gamification·guild `V1_3_0_001`). 기존 행과 키 없는 지급은 NULL 이다. 키는 120자까지(`IdempotencyKeys.MAX_LENGTH`) — "사용 끝" 꼬리표가 붙을 자리를 남긴다.
- **지급** (`GamificationQueryFacade.addExperienceOnce`·`GuildQueryFacade.addGuildExperienceOnce`): 같은 키의 행이 있으면 지급하지 않는다. 유저 경험치는 그 행에 적힌 지급 직후 레벨과 갚은 누적 마이너스 경험치(`exp_deducted`)를 돌려준다. 레벨업 이벤트·활동 포인트도 다시 내지 않는다.
  같은 키의 지급이 동시에 두 번 오면 유니크 인덱스가 한쪽을 막고, 막힌 쪽 트랜잭션은 통째로 롤백된다(경험치도 오르지 않는다).
- **되돌리기는 키를 "사용 끝"으로 바꾼다**(키 뒤에 `:R{행 ID}`). 같은 수행은 다시 완료될 수 있기 때문이다 — 완료 취소는 수행을 대기로, Saga 보상은 이전 상태로 되돌린다. 키가 그대로 남으면 다시 완료해도 경험치가 나오지 않는다.
  - Saga 보상: `revertExperienceGrant`·`revertGuildExperienceGrant`. 키를 바꾸는 UPDATE 가 1행일 때만 뺀다(0행 = 이미 되돌림). 금액과 갚은 마이너스 경험치는 지급 행에서 읽는다.
  - 완료한 수행 취소: `cancelExperience(…, 지급 키)`·`cancelGuildMissionExperience(…, 지급 키)`. 같은 트랜잭션에서 키를 바꾼다. 키 없는 예전 지급·자동 종료 지급은 키 처리만 건너뛴다.
  - **지급을 되돌리는 새 경로를 만들면 키도 바꿀 것.**
- **지급 뒤에 처리가 끊긴 경우**: 일반 미션은 경험치가 지급되고 수행은 "진행 중"으로 남는다(수행 완료는 Saga 가 다 끝난 뒤에 커밋된다 — CLAUDE.md "Saga Pattern" 절). 사용자가 다시 완료하면 같은 키라 경험치는 한 번만 올라 있다. 고정 미션은 인스턴스가 완료로 남는다.
- 키 없는 `addExperience`·`addGuildExperience`(출석·업적 보상·자동 종료 등)는 그대로다.
- **응답 모양은 그대로다**: `ExperienceHistory` 엔티티가 내 경험치 이력 API(`GET /api/v1/users/experience/me/history`)의 응답으로 나가므로 새 칸 둘은 `@JsonIgnore` 다.
- 검증: app `MissionExpIdempotencyIntegrationTest`(H2 — 같은 키 두 번, 되돌린 뒤 다시 지급, 완료 → 취소 → 다시 완료, 지급 뒤 처리가 끊긴 경우). Flyway SQL 의 부분 유니크 인덱스는 로컬 PostgreSQL 로 확인했다(H2 는 엔티티 선언의 일반 유니크 인덱스를 쓴다. 두 DB 모두 NULL 은 여러 행에 있어도 된다).

## Timer Mission 목표시간 (LUT-551)

- 생성 폼의 TIMED 선택 시 `target_duration_minutes` 를 반드시 보낸다 — 10분 간격 10~240분, 기본 30분
  (백엔드 `MissionCreateRequest` `@Max(240)`; 미션북 템플릿의 목표시간은 어드민 DTO 가 별도 관리). 폼 기본 선택은 **체크(SIMPLE)**, 순서 체크→타이머.
  길드 미션 생성 폼(LUT-553)도 같은 `createMission` API·같은 컴포넌트로 동일 규칙을 따른다 — 길드 미션은 `source=USER` 라 보너스 없이 `timedExp(목표)` 캡, 길드 EXP 도 동일.
  - 목표 도달 시 수행 화면이 즉시 `complete?autoEnded=true` 로 완료하고(5분 주기 스케줄러보다 먼저), 서버는 스케줄러 자동 종료와 동일한
    `MissionAutoEndedEvent`(MISSION_AUTO_ENDED 푸시)를 발행한다. 화면을 닫은 뒤에는 스케줄러가 종료·발송한다. 유저 직접 완료(버튼)는 플래그 없음.
  - **EXP: 목표 달성 보너스(`bonusExpOnFullCompletion`)는 미션북(`source=SYSTEM`) 전용**. 유저 생성 미션(`source=USER`, 개인·길드)은 목표 도달 시 보너스 없이
    `timedExp(targetDurationMinutes)` 로 캡한다(`CompleteExecutionStep`/`CompletePinnedInstanceStep` — 30분 = 30, 240분 = 144, LUT-568·696 공식).
    미션북 다이아(`GrantMissionBookDiamondStep`)도 SYSTEM 게이트라 영향 없음.

## Mission Auto-Complete (미션 자동 종료)

`MissionAutoCompleteScheduler` (5분 간격 실행, 설정: `MissionExecutionProperties`):

- 목표 시간 도달 미션 (`findInProgressWithTargetDuration`, 경과 ≥ 목표): 일반은 `MissionExecutionService.completeExecution`, 고정은
  `DailyMissionInstanceService.completeInstance` — **정상 완료와 같은 Saga** 를 타 목표 시간 기준 EXP 지급, 이어서 `MissionAutoEndedEvent`
  (MISSION_AUTO_ENDED 푸시, LUT-510) 발행. 수행 화면이 먼저 `autoEnded=true` 로 완료하면 서버가 같은 이벤트를 낸다(LUT-551).
- 4시간(`maxExecutionMinutes=240`) 초과 미션 (목표 시간 없는 경우): 자동 완료 (`baseExp=120` 설정이지만 LUT-568 이후 `MissionExpPolicy.autoCompleteExp`
  = `min(baseExp, timedExp(240)=144)` 으로 클램프 — 방치가 정상 완료보다 유리해지지 않게. `isAutoCompleted=true`, QA-171)
- 경고 알림: 시작 후 180·230분(`warningMinutesAfterStart`) 시점에 `MissionAutoEndWarningEvent` 발행 → FIRST/FINAL 2단계 푸시 (dedup).
  **목표 시간이 있는 미션은 경고 대상에서 제외**(4시간 자동 종료 대상이 아니므로)

## Guild Mission Auto-Enrollment (길드 미션 자동 참가)

| 시점 | 대상 | 경로 |
|---|---|---|
| 길드 미션 **생성**(모집 단계 없이 바로 IN_PROGRESS) · 모집 시작(OPEN) | 생성자 제외 활성 길드원 전원(고정·일반 무관) + 알림 | `MissionService.createMission`·`openMission` → `enrollAndNotifyGuildMembers` |
| 길드 **가입** (`GuildJoinedEvent`, AFTER_COMMIT) | 그 길드의 **OPEN/IN_PROGRESS 고정(`is_pinned`) 미션만** (LUT-518). 일반 길드 미션은 가입 시 등록하지 않는다 | `GuildMissionEventListener.handleGuildMemberJoined` → `MissionRepository.findActivePinnedGuildMissions` |
| 길드 **탈퇴/추방/해체**·회원 탈퇴 정리 (`GuildMemberRemovedEvent`) | 그 길드 미션의 활성 참여 전부 `withdraw()` | `GuildMissionEventListener.handleGuildMemberRemoved` |

- 등록은 `MissionParticipantService.addGuildMemberAsParticipant()` — 이미 활성 참여면 건너뛰고, 탈퇴·실패 이력 행이 있으면 새 insert 대신
  `rejoin(ACCEPTED)` 로 재활성화한다(uk `(mission_id, user_id)` 라 재가입 시 insert 불가, LUT-518). 등록 후 실행 스케줄 생성.

### 나의 미션에서 삭제 · 길드 미션 '다시하기' (LUT-849 · 852)

- **삭제 = 내 참여 철회** `PATCH /api/v1/missions/{id}/withdraw` — 길드 미션 자체와 다른 길드원은 그대로다. 수행 중(타이머)이면 `050103` 으로 막는다.
  마스터·부마스터·만든 사람도 나의 미션에서는 이 API 를 쓴다 — `DELETE /api/v1/missions/{id}` 는 길드 관리자가 부르면 **미션 자체를 지운다**(QA-175).
  수정은 여전히 불가.
- 웹의 '다시하기' 버튼은 길드 미션 **상세 하단**에 있다(LUT-852 — 처음엔 길드 미션 탭의 카드마다 있었다). 보여 줄지는 아래 목록 API 의 `can_rejoin` 으로 정한다.
- **다시하기** `POST /api/v1/missions/{id}/rejoin` → `MissionParticipantService.rejoinGuildMission` → `addGuildMemberAsParticipant`: 같은 참여 행을
  되살리므로 지난 수행 기록·오늘 기록이 이어진다(실행 일정은 오늘 행이 있으면 건너뜀). 이미 나의 미션에 있으면 그대로. 받은 적 없는 길드 미션(가입 전에 만들어진
  일반 미션)도 같은 버튼으로 넣는다.
- **규칙 `GuildMissionRejoinPolicy`** — 목록의 `can_rejoin` 과 API 가 같이 쓴다: 열린(OPEN)·진행중(IN_PROGRESS)·미삭제 길드 미션 + 그 길드의 활동 멤버 +
  내 참여 없음·철회·실패. **완료한 일반 길드 미션(참여 COMPLETED, 1회성)은 다시 못 넣는다** — 넣으면 같은 미션으로 EXP 를 또 받는다(고정 미션은 완료해도
  IN_PROGRESS 라 나의 미션에 남는다). 거절은 `GuildMissionRejoinException`(지역 어드바이스): 400 `050601` 길드 미션 아님 · `050602` 없음·삭제·DRAFT·끝남 ·
  `050604` 이미 완료 / 403 `050603` 길드원 아님.
- **길드 미션 목록** `GET /api/v1/missions/guild/{guildId}` 에 요청자 기준 `in_my_missions`(참여 PENDING·ACCEPTED·IN_PROGRESS = 나의 미션 목록과 같은 상태)·
  `can_rejoin` 추가(다른 미션 응답에는 없음 — NON_NULL). 내 참여는 목록 한 번에(`findByUserIdAndMissionIdIn`), 길드원 여부는 한 번만 조회하고 실패하면
  `can_rejoin=false`.
- `GuildJoinedEvent` 발행 경로: 창설, 공개 길드 즉시 가입(`requestJoin`, OPEN 가입 방식), 가입 승인, 마스터 직접 추가
  (`POST /api/v1/guilds/{guildId}/members/{inviteeId}`), 초대 수락, 초대 링크 참여의 바로 가입(`GuildMemberService.addActiveMember` —
  공개 + 승인 가입 길드는 링크로 와도 가입 승인 때 나간다, 아래 "초대 링크").

## Guild Invitation (길드 초대) — `GuildInvitationService`

- 초대 상태: `PENDING`, `ACCEPTED`, `REJECTED`, `CANCELLED`, `EXPIRED`. 만료 7일(`GuildInvitation.DEFAULT_EXPIRATION_DAYS`) — 받은 목록은
  조회 시점에 만료분을 걸러내고, 수락 시 만료면 거부
- 발송·취소·길드별 대기 목록은 **마스터/부마스터**(`validateMasterOrSubMaster`). **공개·비공개 길드 모두** 초대 가능(LUT-519 — 예전엔 비공개 전용)
- 발송 거부: 대상 없음 · **양방향 차단 관계**(`isBlockedBetween`, LUT-519) · 이미 멤버 · 같은 길드 PENDING 초대 존재 · 정원 초과(400 `040104` — 수락 때도 같다, 아래 "Guild 창설 · 정원")
- **카테고리당 1길드 가입 제한은 폐지**(LUT-523) — 초대 발송·수락·가입 어디서도 카테고리 중복을 보지 않는다
- 수락 시 탈퇴 이력 멤버는 `rejoin()`, `GuildJoinedEvent`(→ 고정 미션 자동 참가) + 채팅방 가입 알림 발행
- 받은 초대 응답(`GuildInvitationResponse.fromReceived`)은 카드용 `guild_current_member_count`·`guild_current_level` 을 추가로 채운다(그 외 응답은 생략, LUT-519)
- 초대 알림(`GUILD_INVITE`) 의 action_url 은 kernel 패턴(`/guild-invitations/{id}`, 웹에 없는 경로)을 `NotificationService.ACTION_URL_OVERRIDES` 가
  `/guild`(받은 초대 섹션)로 교정한다(LUT-580 — 다음 platform 릴리스에서 kernel 정정 후 오버라이드 제거 예정)

```
POST   /api/v1/guilds/{guildId}/invitations         - 초대 발송 (마스터/부마스터)
GET    /api/v1/guilds/{guildId}/invitations         - 길드의 대기중 초대 목록 (마스터/부마스터)
GET    /api/v1/users/me/guild-invitations           - 내가 받은 대기중 초대 목록
POST   /api/v1/guild-invitations/{id}/accept        - 초대 수락
POST   /api/v1/guild-invitations/{id}/reject        - 초대 거절
DELETE /api/v1/guild-invitations/{id}               - 초대 취소 (마스터/부마스터)
```

### 초대 링크 (LUT-519) — `GuildInviteLinkService`

길드당 1개·불변 코드(`guild.invite_code`, `GuildInviteCodeGenerator`: 혼동 문자 0/O/1/I/L 제외 10자 `SecureRandom`, 충돌 시 최대 10회 재생성).

**링크로 참여했을 때 바로 가입되는지는 길드 종류에 따라 다르다** — 판정은 `Guild.inviteLinkRequiresApproval()`(공개 길드이고 승인 가입) 한 곳이고, 참여·미리보기·발급 응답이 모두 이 값을 쓴다.

| 길드 | 초대 링크로 참여 |
|---|---|
| 공개 + 자유 가입(`OPEN`) | 바로 가입 |
| 공개 + 승인 가입(`APPROVAL_REQUIRED`) | **가입시키지 않고 승인 대기 신청을 만든다** → 마스터·부길드마스터에게 가입 신청 알림 → 승인하면 가입 |
| 비공개(초대 전용 — `visibility = PRIVATE`) | 바로 가입 (가입 방식 값과 상관없이) |

예전에는 어떤 길드든 링크로 바로 가입됐다 — 승인 가입 길드도 링크만 있으면 마스터 승인을 건너뛸 수 있었다(LUT-1027).

| 엔드포인트 | 인증 | 동작 |
|---|---|---|
| `GET /api/v1/guilds/{guildId}/invite-link` | 길드원 | 코드 조회, 없으면 지연 발급. `invite_path` = `/guild/invite/{code}`. `requires_approval`(늘 싣는다) = 이 링크로 온 사람이 승인을 거치는가 — 웹이 초대하기를 누른 길드원에게 안내하는 데 쓴다 |
| `GET /api/v1/guild-invite-links/{code}` | **비로그인 허용** | 미리보기. 잘못된·비활성 길드 코드는 예외가 아니라 `valid=false`. 정원 초과면 `joinable=false`·`reason=FULL`(이미 멤버면 joinable — 승인 가입 길드도 같은 판정). `requires_approval`·`join_request_pending` 은 아래. 길드 이름·소개 번역은 `guild.translation`(읽는 사람 언어, 비로그인 포함 — 내가 마스터인 길드와 번역 실패는 원문) |
| `POST /api/v1/guild-invite-links/{code}/join` | 필요 | `GuildMemberService.joinByInviteLink` — 응답 `{guild_id, status, join_request_id?}`. 정원 초과 거부(400 `040104`) |

- **참여 응답 `status`**(늘 싣는다): `JOINED` = 바로 가입됐거나 이미 길드원 / `PENDING` = 승인 대기. `join_request_id` 는 `PENDING` 일 때만(그 가입 신청의 ID). `guild_id` 는 예전 그대로다.
- **미리보기의 두 값**(늘 싣는다): `requires_approval` = 이 링크로 참여하면 승인 대기가 되는가(길드 기준이라 누가 봐도 같다, 유효하지 않은 링크는 false) ·
  `join_request_pending` = 승인을 거치는 길드에서 로그인한 내가 대기 중인 가입 신청이 있는가(비로그인·길드원·유효하지 않은 링크는 false. 가입 방식을 바꿔 지금은 바로 가입되는 길드는 옛 대기 신청이 남아 있어도 false — 화면이 참여를 막지 않게).
- **다시 눌러도 같다(멱등)**: 이미 길드원이면 어떤 길드든 `JOINED` 이고 신청을 만들지 않는다. 승인 가입 길드에 이미 대기 중인 신청이 있으면 **새 신청도 알림도 만들지 않고** 그 신청으로 `PENDING` 을 돌려준다
  (가입 신청 API `POST /guilds/{guildId}/join-requests` 는 이때 오류를 낸다 — 그쪽은 그대로다).
- **승인 대기 신청은 가입 신청과 같은 것이다**: 같은 표(`guild_join_request`, 메시지만 없다)·같은 알림(`GuildJoinRequestedEvent`)·같은 코드(`GuildMemberService.createPendingJoinRequest`)이고,
  마스터는 기존 '가입 신청 관리'(`GET /guilds/{guildId}/join-requests` → 승인·거절)에서 처리한다. 길드 상세의 `is_pending_join_request` 도 함께 true 가 된다.
  예전에 탈퇴·추방된 사람도 승인 가입 길드에서는 다시 승인 대기이고(승인할 때 `rejoin()`), 예전에 거절된 신청이 있어도 새 신청을 만든다.
- **정원**: 바로 가입·승인 대기 두 길 모두 정원이 차 있으면 400 `040104`(새 신청을 만들지 않는다). 이미 낸 대기 신청은 정원이 찬 뒤에도 그대로 `PENDING` 으로 돌려준다 — 정원은 승인할 때 다시 본다.
- 바로 가입(`GuildMemberService.addActiveMember`): 탈퇴 이력은 `rejoin()`, `GuildJoinedEvent`(→ 업적·고정 미션 자동 참가) + 채팅방 가입 알림.
- ⚠ `guild_join_request` 에는 (길드, 신청자) 유니크 제약이 없다 — 같은 사람의 요청 두 개가 동시에 오면 대기 신청이 두 줄 생길 수 있다(가입 신청 API 도 같다).
  그래서 대기 신청을 다시 돌려줄 때는 한 건을 기대하는 조회가 아니라 가장 먼저 만든 것을 읽는다(`findFirstByGuildIdAndRequesterIdAndStatusOrderByIdAsc`).
- 실제 DB 흐름(참여 → 대기 신청 1행 → 다시 참여해도 1행 → 승인 → 길드원, 거절 뒤 재신청, 탈퇴·추방 이력)은 app `GuildInviteLinkApprovalFlowIntegrationTest`(H2).

초대 링크로 들어온 신규 가입은 가입 완료 요청의 `invite_code` 로 유입 채널 `invite` 가 기록된다(LUT-599, 아래 "Signup Token Flow").

## Guild 창설 · 정원

- 창설 조건(`GuildService.createGuild`): 유저 레벨 ≥ `GUILD_CREATION_MIN_LEVEL`(2), **1인 1길드 마스터**(이미 다른 길드 마스터면 거부), 활성 카테고리, 활성 길드명 중복 불가.
  레벨이 2 미만 → 2 이상이 되는 순간 `GuildCreationEligibleEvent` 로 창설 가능 알림 — 문구의 레벨은 실제 도달 레벨 `{0}`(LUT-626, 예전엔 옛 요구 레벨 20 리터럴)
- 비공개 길드 창설은 홈 활동 피드(`GUILD_CREATED`)를 만들지 않는다 — `GuildCreatedEvent.isPublic` 을 `FeedProjectionEventListener` 가 보고 스킵(LUT-517, 길드명 노출 방지)
- **최대 정원 = 레벨 정원 + 추가 정원**. 레벨 정원 = 10 + (길드 레벨 − 1)(`Guild.maxMembersForLevel`, LUT-526), 추가 정원 = 어드민이 길드마다 정하는 `guild.extra_max_members`(기본 0, 0 ~ 500).
  창설 시 10, 이후 `GuildExperienceService.processLevelUp` 이 레벨 재판정 때마다, 어드민이 추가 정원을 바꿀 때마다 `guild.max_members` 를 공식값으로 갱신한다(`Guild.recalculateMaxMembers`) — 길드 레벨이 올라도 추가 정원은 유지된다.
  가입·초대·초대 링크의 정원 검사와 사용자 응답 `max_members` 는 이 `max_members` 를 읽는다. 요청 DTO·어드민 `guild_level_config.max_members` 값은 정원에 쓰이지 않는다. 레벨 재판정은 강등하지 않는다(LUT-534, CLAUDE.md "Redis Caching").
  추가 정원 설정(어드민 내부 API·거절 코드)은 CLAUDE.md "길드 정원" 절과 `docs/INTERNAL_API.md` guild-service 절
- **정원이 차 있으면 400 `040104`**(`error.guild.full`, `value` 없음 — `GuildCapacityException.guildFull()` → `GuildExceptionHandler`). `message` 는 요청 언어(`Accept-Language`: ko·en·ja·ar·zh, 없거나 그 밖이면 en) 문구이고 웹은 그대로 전역 오류 모달에 띄운다.
  내는 곳 여섯: 가입 신청 `POST /guilds/{guildId}/join-requests` · 가입 승인 `POST /guilds/join-requests/{requestId}/approve` · 멤버 직접 초대 `POST /guilds/{guildId}/members/{inviteeId}` · 초대 발송 `POST /guilds/{guildId}/invitations` · 초대 수락 `POST /guild-invitations/{id}/accept` · 초대 링크 참여 `POST /guild-invite-links/{code}/join`(바로 가입·승인 대기 신청 두 길 모두).
  예전엔 같은 400 이지만 `code` 가 `000710` 이고 문구가 언어와 상관없이 한국어였다(LUT-1005). 길드 가입·초대의 다른 거절(이미 멤버·비공개 길드·대기 중인 초대 등)은 지금도 400 `000710` + 한국어 고정 문구다.

## Guild 마스터 자동 승계 — `GuildMasterSuccessionService`

마스터가 오래 접속하지 않거나 회원 탈퇴하면 활동하는 길드원에게 마스터를 넘긴다. 상세(판정 시각·방어 장치·설정)는 CLAUDE.md "길드 마스터 자동 승계" 절.

| 경우 | 언제 | 동작 |
|---|---|---|
| 3개월 미출석 | 매일 10:00 KST 배치 | 마스터에게 예고 알림 → 7일 뒤에도 출석이 없으면 승계(앞선 마스터는 일반 길드원). 그사이 출석하면 취소. 넘겨받을 길드원이 없으면 예고하지 않는다 |
| 마스터 회원 탈퇴 | 탈퇴 처리 직후 | 예고 없이 바로 승계. 활동으로 고를 길드원이 없으면 부길드마스터 → 먼저 가입한 순. 길드원이 마스터뿐이면 길드 해체. 단체채팅에 '길드를 떠났습니다' 메시지는 남기지 않는다(회원 탈퇴로 빠지는 일반 길드원도 같다) |

- **승계 대상자**(두 경우 공용, `GuildMasterSuccessorSelector`): 최근 3개월의 **그 길드 길드 미션 참여 횟수** → 같으면 **그 참여로 얻은 경험치** → 먼저 가입한 순.
  지금의 마스터, 정지·탈퇴 계정, 최근 3개월에 한 번도 출석하지 않은 길드원은 후보가 아니다. 다른 길드의 마스터여도 넘겨받는다(1인 1길드 마스터는 창설 때만 본다).
- **알림**: 예고 `GUILD_MASTER_CHANGE_NOTICE`(마스터) · 새 마스터 `GUILD_MASTER_ASSIGNED` · 나머지 길드원 `GUILD_MASTER_CHANGED`. 모두 길드 상세(`/guild/{id}`)로 이동, 길드 알림 토글을 따른다.
- **기록**: `guild_master_succession` — 예고(`NOTICED`)·승계(`TRANSFERRED`)·예고 거둠(`CANCELED`)과 까닭(`INACTIVE`/`WITHDRAWAL`), 새 마스터를 고른 근거.
- 사용자가 직접 하는 마스터 위임(`POST /api/v1/guilds/{id}/transfer-master`)은 알림·기록을 남기지 않는다.

## Browse-First (비로그인 열람) — QA-110/QA-111

비로그인 상태에서도 홈/피드/길드의 GET 요청을 허용 (작성/수정/삭제는 인증 필요). `SecurityConfig`에서 `HttpMethod.GET`만 `permitAll`로 화이트리스트.
예외: 탑(방문객)·NPC 쪽지·채팅 묶음 번역·고객 문의 접수는 POST·DELETE 도 비로그인 허용이다(LUT-630·633·701·705·738·760·894 — 아래 두 번째 목록).

```
/api/v1/bff/home, /api/v1/bff/home/mvp (LUT-252), /api/v1/bff/guild/list, /api/v1/bff/guild/{guildId}
/api/v1/feeds/public, /api/v1/feeds/{feedId}, /api/v1/feeds/{feedId}/comments
/api/v1/feeds/search, /api/v1/feeds/category/**, /api/v1/feeds/user/{targetUserId} (LUT-334, PUBLIC 만)
/api/v1/guilds/public, /api/v1/guilds/ranking (LUT-483), /api/v1/guilds/search, /api/v1/guilds/{guildId}
/api/v1/guilds/{guildId}/posts, /api/v1/guilds/{guildId}/posts/**, /api/v1/guilds/{guildId}/members (QA-172/179)
/api/v1/guild-invite-links/{code} (LUT-519), /api/v1/mission-categories (QA-172)
/api/v1/mypage/profile/{userId}, /api/v1/missions/executions/weekly/{userId} (LUT-320), /api/v1/mypage/nickname/check
/api/v1/notices, /api/v1/notices/{id} (QA-117)
/api/v1/rankings, /rankings/{missions,streaks,achievements,realtime}, /rankings/level, /rankings/level/** (LUT-297)
/api/v1/shop-items (LUT-350), /api/v1/diamond-bundles (LUT-356)
/api/v1/bff/season/current, /api/v1/bff/season/{seasonId} (LUT-804)
/api/v1/tower/floors, /tower/floors/*/instances, /tower/instances/*/presence, /tower/instances/*/mission-translations,
/tower/instances/*/chat, /tower/chat/reactions, /tower/queue/*, /tower/npcs/*/entries/random (LUT-629·631·633·701·738·760)
/api/v1/support/inquiries/types (비로그인 문의 접수 폼)
/api/v1/avatars/{userId} (남의 아바타 — 그릴 것만), /api/v1/avatar/catalog (아바타 상점 목록 — 구경만)
```

GET 이 아닌 비로그인 허용(방문객이 쓰는 탑·NPC 쪽지·채팅 묶음 번역, 고객 문의 접수):

```
POST   /api/v1/tower/floors/*/enter, /tower/leave (LUT-630)
POST   /api/v1/tower/instances/*/chat, /tower/instances/*/reactions (LUT-633), /tower/instances/*/move-in (LUT-738)
POST   /api/v1/tower/npcs/*/entries, /tower/npcs/entries/*/reports (LUT-760)
DELETE /api/v1/tower/queue/* (LUT-701)
POST   /api/v1/translations (LUT-894 — 탑 채팅 방문객)
POST   /api/v1/support/inquiries (고객 문의 접수 — 비로그인은 email 필수·IP/망/이메일/전체 횟수 제한, 내 문의 목록·상세 GET 은 로그인 전용)
```

- `GET /api/v1/guilds/my` 는 `{guildId}` permitAll 보다 **먼저** `authenticated()` 로 선언돼 있다(QA-201 — 리터럴 `my` 가 `{guildId}` 에 매칭돼 인증을 우회하던 문제).
- 비로그인 허용은 필터(`permitAll`) + 컨트롤러 `@CurrentUser(required = false)`(userId `null`) 두 짝이 모두 있어야 한다. 경로를 추가하면
  `SecurityConfigPublicEndpointTest`(LUT-350) 목록에도 등록할 것 — 컨트롤러 슬라이스 테스트는 시큐리티가 꺼져 있어 누락을 못 잡는다.
- 친구/좋아요/내 활동 등은 비로그인에서 빈 결과 또는 404 반환.

## 내 아바타 — `gamificationservice/avatar` (`UserAvatarService`)

몸이 있는 캐릭터다. 프로필 꾸미기 아이템(`shop_item`·`user_item`)과 표가 다르다. 부위(`avatar_part`)와 색 목록(`avatar_palette`)은 어드민이 등록하고(`docs/INTERNAL_API.md` "아바타 아이템"·"아바타 색 목록"), 유저는 성별·피부색·입을 부위를 골라 저장한다.
입을 수 있는 것은 기본 제공 부위(모든 유저가 가진 것으로 본다)와 보유 행(`user_avatar_part`)이 있는 부위다. 다이아로 사는 길(낱개·묶음)은 아래 "아바타 상점", 레벨이 되면 받는 길은 그 아래 "아바타 레벨 보상"이다. 로그인한 사람이 내 아바타를 열면 읽기 전에 빠진 레벨 보상이 채워진다.

| API | 인증 | 하는 일 |
|---|---|---|
| `GET /api/v1/avatar/me` | 로그인 | 내 아바타 — 저장한 구성·그릴 그림 + 꾸미기 화면이 쓰는 것(입을 수 있는 부위·성별별 기본 구성·고를 수 있는 색) |
| `PUT /api/v1/avatar/me` | 로그인 | 통째로 저장. 응답은 조회와 같은 모양(저장 뒤 상태) |
| `GET /api/v1/avatars/{userId}` | **비로그인 허용** | 남의 아바타 — 그릴 것만 |

**응답은 키를 늘 모두 싣는다**(값이 null·빈 배열이어도). 캐시에 담지 않는다.

### 한눈에 — 유저 흐름과 어드민 흐름

**유저**

| 단계 | 하는 일 | API | 서버가 정하는 것 |
|---|---|---|---|
| 만들기 | 성별·피부색을 고르고 기본 부위로 첫 아바타를 저장한다 | `GET /api/v1/avatar/me` → `PUT /api/v1/avatar/me` | 입구를 열지(`available` — 남·녀의 몸·상의·하의 기본 부위가 판매 중인가). 상의·하의는 꼭 입는다. 저장할 때마다 `version` +1 |
| 갈아입기 | 가진 부위로 바꿔 입고 다시 저장한다(통째로 저장) | `PUT /api/v1/avatar/me` | 가진 부위인가(기본 제공 부위는 모두가 가진 것) · 그 슬롯용인가 · 그 성별의 그림이 있는가 — 아래 "저장 규칙" |
| 상점 | 판매 중인 부위·묶음을 입혀 보고 다이아로 산다 | `GET /api/v1/avatar/catalog` → `POST …/parts/{id}/purchase`·`POST …/bundles/{id}/purchase` | 가졌는가·잠겼는가(레벨)·살 수 있는가, 블루 먼저·모자란 만큼 핑크, 묶음은 이미 가진 부위의 값을 뺀다 — "아바타 상점" |
| 레벨 보상 | 레벨이 오르면 그 레벨의 부위를 무료로 받는다(알림 한 건) | (서버가 스스로 준다) | 판매 중인 레벨 획득 부위 중 획득 레벨 ≤ 내 레벨이고 안 가진 것 전부 — "아바타 레벨 보상" |
| 보기 | 남의 프로필에서 그 사람의 아바타를 본다 | `GET /api/v1/avatars/{userId}`(비로그인 허용) | 아바타가 없는 유저·내가 차단한 유저·탈퇴한 유저는 `configured: false` |

- 입을 수 있는 부위는 셋이다: **기본 제공**(모두가 가진 것) · **레벨 획득**(그 레벨이 되면 받는다) · **다이아 구매**(낱개·묶음). 부위마다 얻는 방법은 하나다.
- 그림은 서버가 겹칠 순서대로 정리해 내려 준다(`render.front`·`render.side`) — 화면은 그 순서대로 같은 크기의 캔버스에 포갠다.
- 프로필 꾸미기 아이템(날개·테두리 — `shop_item`·`user_item`)과는 다른 기능이고 표도 따로다.

**어드민** (내부 API 는 `docs/INTERNAL_API.md` "아바타 아이템"부터)

| 순서 | 하는 일 | 내부 API | 알아 둘 것 |
|---|---|---|---|
| ① 아이템 | 부위와 그림(성별·방향·겹치는 자리마다 한 장)을 올리고 판매 중으로 바꾼다 | `/api/internal/avatar/parts`(+ `/images`) | 얻는 방법(기본 제공·레벨 획득·다이아 구매)을 정한다. **남·녀의 몸·상의·하의 기본 부위가 판매 중이어야 유저에게 아바타 입구가 열린다** |
| ② 색 목록 | 고를 수 있는 피부색을 순서대로 등록한다 | `/api/internal/avatar/palettes` | 쓰는 유저가 있는 색은 지울 수 없다 |
| ③ 묶음 | 부위 여러 개를 한 벌로 묶어 판다 | `/api/internal/avatar/bundles` | 다이아 구매 부위만, 슬롯마다 하나. 든 부위의 판매가 끝나면 그 묶음도 상점에서 빠진다 |
| ④ 레벨 보상 채우기 | 레벨 획득 부위를 판매 중으로 바꾼 뒤 한 번 부른다 | `POST /api/internal/avatar/level-rewards/backfill` | 이미 그 레벨을 넘은 유저에게 준다(알림 없음) |
| ⑤ 통계 | 판매 수·보유 유저 수·지금 착용한 유저 수, 구매 이력을 본다 | `/api/internal/avatar/stats`·`/api/internal/avatar/purchases` | 요청 때 집계, 한국 시간 날짜, 통계 제외 유저는 뺀다 |

운영에 처음 낼 때의 순서와 배포 뒤 할 일은 아래 "아바타 운영 배포".

### 내 아바타 응답

```json
{
  "available": true,
  "configured": true,
  "gender": "FEMALE",
  "skin_color": {"id": 3, "color": "#e8b796"},
  "version": 4,
  "slots": [{"slot": "TOP", "part_id": 12}, {"slot": "BOTTOM", "part_id": 14}],
  "render": {
    "front": [
      {"part_id": 1, "slot": "BODY", "layer_position": "BODY", "z_order": 30, "image_url": "https://…/avatar/part/….png", "tint": "SKIN"},
      {"part_id": 14, "slot": "BOTTOM", "layer_position": "BOTTOM", "z_order": 70, "image_url": "https://…", "tint": null},
      {"part_id": 12, "slot": "TOP", "layer_position": "TOP", "z_order": 90, "image_url": "https://…", "tint": null},
      {"part_id": 2, "slot": "HAIR", "layer_position": "HAIR_FRONT", "z_order": 160, "image_url": "https://…", "tint": null}
    ],
    "side": [ … ]
  },
  "canvas": {"width": 391, "height": 300},
  "parts": [
    {"id": 12, "slot": "TOP", "name": "흰 티셔츠", "acquire_type": "DEFAULT", "sale_status": "ON_SALE", "sort_order": 0,
     "layers": [{"gender": "FEMALE", "direction": "FRONT", "layer_position": "TOP", "z_order": 90, "image_url": "https://…", "tint": null}]}
  ],
  "defaults": {
    "MALE": [{"slot": "BODY", "part_id": 1}, {"slot": "HAIR", "part_id": 2}, {"slot": "TOP", "part_id": 12}, {"slot": "BOTTOM", "part_id": 14}],
    "FEMALE": [ … ]
  },
  "palettes": {"SKIN": [{"id": 1, "color": "#f6d7c3"}, {"id": 3, "color": "#e8b796"}]}
}
```

| 필드 | 뜻 |
|---|---|
| `available` | **새로 만들 수 있는가** — 남·녀 각각의 기본 구성에 몸·상의·하의가 모두 있다. 어드민이 기본 부위를 등록하기 전에는 false 이고 웹이 아바타 입구를 보여 주지 않는다. 이미 만든 아바타의 표시·저장과는 상관없다(false 여도 `configured`·`slots`·`render` 는 저장된 상태 그대로) |
| `configured` | 저장한 적이 있는가. false 면 `gender`·`skin_color`·`render` 는 null, `version` 0, `slots` `[]` |
| `skin_color` | 입힐 피부색 `{id, color}` — 고른 색. **만든 아바타가 색을 고르지 않았거나 그 색이 색 목록에서 빠졌으면 색 목록의 첫 색으로 채워서 준다**(응답에서만 — 저장된 값은 그대로이고 색 목록의 "쓰는 유저 수"에 세지 않는다). 색 목록이 비었거나 아바타를 만들지 않았으면 null(색을 입히지 않고 그린다) |
| `version` | 저장할 때마다 1 오른다 — 화면이 그림을 다시 그릴지 가르는 값 |
| `slots` | 저장한 구성 그대로(슬롯 순서). 채워서 그린 몸·머리카락은 여기 없다 |
| `render.front`·`side` | 그릴 그림 — **받은 순서대로 포갠다**(`z_order` 오름차순, 같으면 `part_id`). `side` 는 왼쪽을 보는 옆모습(오른쪽은 화면이 뒤집는다) |
| `render[].tint` | `"SKIN"` 이면 피부색을 **곱하기(multiply)** 로 입히는 그림(흰색 = 피부색 그대로, 회색 = 그만큼 어둡게, 투명한 곳은 그대로), 아니면 null |
| `render[].image_url` | 캔버스 전체 크기의 투명 배경 PNG — 그대로 포갠다. **주소는 바뀌지 않는다**(같은 주소 = 같은 그림, 그림을 바꾸면 새 주소) |
| `render[].content_bounds` | 그 그림에서 보이는 픽셀이 있는 범위 `{left, top, right, bottom}`(캔버스 좌표, 양끝 포함) — 목록 칸에 그 부위만 잘라 크게 보여 주는 데 쓴다. **null 일 수 있다**(재지 못한 그림 — 캔버스 전체로 본다). 키는 늘 있다. `parts[].layers[]` 와 상점 목록의 그림에도 같은 값이 붙는다 |
| `canvas` | 캔버스 크기(기본 391x300, `avatar.part.canvas-*`) |
| `parts` | 내가 입을 수 있는 부위 전부 = 기본 제공 부위(판매 중·판매 끝) + 내가 가진 부위. 부위 → `sort_order` → `id` 순. `name` 은 `Accept-Language` 의 이름(없으면 한국어). `layers` 는 화면이 입어 보는 모습을 직접 포갤 때 쓴다 |
| `defaults` | 성별별 기본 구성 — 슬롯마다 기본 제공 + 판매 중 부위 중 `sort_order` 가 가장 작은 것(그 성별의 정면·옆모습 그림이 있는 것만). 기본 부위가 없는 슬롯은 빠진다. 키 `MALE`·`FEMALE` 은 늘 있다 |
| `palettes` | 고를 수 있는 색 — 지금은 `SKIN` 키 하나(순서대로, 비어 있을 수 있다) |

### 저장 규칙

요청 `{"gender": "FEMALE", "skin_color_id": 3, "slots": [{"slot": "TOP", "part_id": 12}, {"slot": "BOTTOM", "part_id": 14}]}`.

- **통째로 저장한다** — 부분 저장이 없고 보낸 것이 전부다(예전에 입은 부위는 지워진다). 하나라도 걸리면 전체를 거절하고 아무것도 바꾸지 않는다.
- `TOP`·`BOTTOM` 은 꼭 있어야 한다. `BODY`·`HAIR` 는 보내면 다른 슬롯처럼 검사해 저장하고, 보내지 않으면 저장하지 않고 그릴 때 채운다. `SHOES`·`HAT` 은 선택. 그 밖의 슬롯은 아직 쓰지 않는다.
- `skin_color_id` 는 `palettes.SKIN` 의 `id` 또는 null(색 목록이 있어도 null 로 저장할 수 있다 — 그때 응답의 `skin_color` 는 색 목록의 첫 색이다).
- 입을 수 있는 부위 = 기본 제공 부위(판매 중·판매 끝) + 내가 가진 부위. 판매가 끝났어도 입을 수 있고, 준비 중인 부위는 없는 부위다.
- 고른 성별의 그림(정면·옆모습 둘 다, 그 성별 그림 또는 공용)이 없는 부위는 입을 수 없다. **성별을 바꿀 때 서버는 입은 부위를 고쳐 주지 않는다** — 웹이 새 성별의 그림이 있는 부위는 그대로 두고, 없는 부위만 새 성별의 `defaults` 로 바꿔(그 슬롯의 기본 부위가 없으면 빼고) 보낸다.
- 저장은 `available` 을 보지 않는다(보낸 구성만 검사한다).
- 같은 유저의 저장이 겹쳐도 오류 없이 차례로 반영되고 나중 것이 남는다.

**채워서 그리는 몸·머리카락**(저장하지 않은 경우): 그 성별 그림이 있는 기본 제공 부위 중 판매 중을 먼저, 없으면 판매 끝난 것에서 `sort_order` 가 가장 작은 것. 채울 부위가 없으면 그 슬롯만 빼고 그린다.

**거절**(본문 `{code, message, value}`, `message` 는 `Accept-Language` 의 문장 — ko·en·ja·ar·zh):

| HTTP | code | message 키 | 언제 · `value` |
|---|---|---|---|
| 400 | `121102` | `error.avatar.request.invalid` | 요청 형식 — `slots` 없음·32개 초과, 항목의 `slot`·`part_id` 없음, 모르는 `slot` 값, JSON 아님 · `{field}` |
| 400 | `121141` | `error.avatar.me.gender_invalid` | `gender` 가 없거나 `MALE`·`FEMALE` 이 아님 · `{gender}` |
| 400 | `121142` | `error.avatar.me.skin_color_not_found` | `skin_color_id` 가 피부색 목록에 없음(없는 색·다른 종류의 색) · `{skin_color_id}` |
| 400 | `121143` | `error.avatar.me.slot_duplicate` | 같은 슬롯이 두 번 · `{slot}` |
| 400 | `121144` | `error.avatar.me.slot_not_open` | 아직 쓰지 않는 슬롯 · `{slot}` |
| 400 | `121145` | `error.avatar.me.required_slot_missing` | `TOP`·`BOTTOM` 을 비움 · `{missing_slots[]}` |
| 404 | `121146` | `error.avatar.me.part_not_found` | 없는 부위·준비 중인 부위 · `{slot, part_id}` |
| 400 | `121147` | `error.avatar.me.part_slot_mismatch` | 부위가 그 슬롯용이 아님 · `{slot, part_id, part_slot}` |
| 403 | `121148` | `error.avatar.me.part_not_owned` | 가지지 않은 부위 · `{slot, part_id}` |
| 400 | `121149` | `error.avatar.me.part_gender_unavailable` | 그 성별의 그림(정면·옆모습)이 없는 부위 · `{slot, part_id, gender}` |

검사 순서는 표의 순서와 같되 피부색(`121142`)이 맨 뒤다. `121140` 은 쓰지 않는다. 로그인하지 않은 조회·저장은 401.

### 남의 아바타

`GET /api/v1/avatars/{userId}` → `{configured, gender, skin_color, version, render, canvas}` — 그릴 것만 준다(가진 부위·색 목록 없음). 필드의 뜻은 내 아바타와 같다.

만든 아바타가 색을 고르지 않았으면 `skin_color` 는 색 목록의 첫 색이다(내 아바타와 같은 규칙).

아바타가 없는 경우는 모두 **200 + `configured: false`**(`gender`·`skin_color`·`render` null, `version` 0, `canvas` 는 그대로)다:

- 아바타를 만들지 않은 유저, 없는 유저
- **로그인한 내가 차단한 유저** — 내가 차단한 경우만이다(차단당한 쪽과 비로그인에는 그대로 보인다). 차단 목록을 읽지 못하면 아바타를 주지 않는다.
- **탈퇴한 유저** — 탈퇴 때 아바타 구성을 지운다(아래 "아바타 — 탈퇴·완전 삭제").

저장된 아바타가 있으면 `available`(기본 구성이 준비됐는가)과 상관없이 그려 준다.

## 아바타 상점 — `gamificationservice/avatar` (`AvatarShopService`·`AvatarCatalogReader`·`AvatarPurchaseService`)

다이아로 아바타 부위를 한 개씩, 또는 묶음(한 벌)으로 산다. 구매 규칙은 프로필 상점과 같다 — **블루 다이아를 먼저 쓰고 모자란 만큼 핑크 다이아를 쓴다.** 선물 대상이 아니고 산 것은 되돌릴 수 없다.

부위마다 얻는 방법은 하나다: 기본 제공(`DEFAULT` — 모든 유저가 가진 것) · 레벨 획득(`LEVEL` — 살 수 없다. 그 레벨이 되면 받는다 — 아래 "아바타 레벨 보상") · 다이아 구매(`PURCHASE` — "필요한 레벨"이 있으면 그 레벨 전에는 잠긴다. 입어 보기는 되고 구매는 안 된다).

| API | 인증 | 하는 일 |
|---|---|---|
| `GET /api/v1/avatar/catalog?slot=` | **비로그인 허용** | 상점 목록 — 판매 중인 부위 전부 + 내가 가진 부위, 입혀 보기용 성별별 기본 구성 |
| `POST /api/v1/avatar/parts/{partId}/purchase` | 로그인 | 부위 구매. 본문 없음, 헤더 `Idempotency-Key` 선택 |
| `POST /api/v1/avatar/bundles/{bundleId}/purchase` | 로그인 | 묶음(한 벌) 구매. 본문 없음, 헤더 `Idempotency-Key` 선택 |

잔액은 여기 없다 — `GET /api/v1/diamonds/me`(`blue_balance`·`pink_balance`·`balance`)를 쓴다. 산 부위는 바로 입을 수 있다(`PUT /api/v1/avatar/me`).

### 목록 응답

```json
{
  "canvas": {"width": 391, "height": 300},
  "defaults": {"MALE": [{"slot": "BODY", "part_id": 1}], "FEMALE": [{"slot": "BODY", "part_id": 2}]},
  "parts": [
    {"id": 31, "slot": "TOP", "name": "초록 후드", "description": "…", "acquire_type": "PURCHASE", "sale_status": "ON_SALE", "sort_order": 3,
     "price": 30, "required_level": 5, "acquire_level": null,
     "owned": false, "locked": true, "purchasable": false,
     "layers": [{"gender": "UNISEX", "direction": "FRONT", "layer_position": "TOP", "z_order": 90, "image_url": "https://…", "tint": null,
                 "content_bounds": {"left": 120, "top": 96, "right": 270, "bottom": 190}}]}
  ],
  "bundles": [
    {"id": 4, "name": "봄 나들이 한 벌", "description": "…", "price": 80, "my_price": 50,
     "parts": [{"part_id": 31, "price": 30, "owned": true}, {"part_id": 44, "price": 40, "owned": false}],
     "owned_all": false, "locked": false, "purchasable": true}
  ],
  "palettes": {"SKIN": [{"id": 1, "color": "#f6d7c3"}]}
}
```

- `slot`(선택): 그 슬롯의 부위만. 없으면 전체. 모르는 값은 400 `121102`. `defaults` 는 `slot` 과 상관없이 전체다.
- `parts`: **판매 중인 부위 전부**(기본 제공·레벨 획득·다이아 구매) + **내가 가진 부위**(판매가 끝났어도 — 기본 제공 부위는 모두가 가진 것이라 판매가 끝나도 실린다). 준비 중은 없다. 순서는 슬롯 → `sort_order` → `id`. 키는 늘 모두 있다.
  - `name`·`description`: `Accept-Language` 의 값(없으면 한국어, 설명이 없으면 null).
  - `price`·`required_level`: `PURCHASE` 만, 그 밖은 null(`required_level` null = 제한 없음). `acquire_level`: `LEVEL` 만.
  - `owned`: 기본 제공 부위는 늘 true. 비로그인은 기본 제공만 true.
  - `locked`: `PURCHASE` 이고 내 레벨 < `required_level`. 비로그인은 레벨 1 로 판정한다.
  - `purchasable`: 로그인했고 · `PURCHASE` · 판매 중 · 가지지 않음 · 잠기지 않음. 다이아가 모자란지는 넣지 않는다(화면이 잔액과 견준다).
- `bundles`: **판매 중인 묶음 중 든 부위가 모두 판매 중인 것만**(든 부위 하나라도 판매가 끝났으면 그 묶음은 빠진다). `slot` 과 상관없이 늘 전체, 순서는 `sort_order` → `id`.
  - `price` = 묶음 가격. `my_price` = 내가 낼 값 — 묶음 가격에서 **이미 가진 부위의 낱개 가격**을 뺀 값(0 아래로는 안 내려간다). 비로그인은 `price` 와 같다.
  - `parts[]` = 묶음에 든 부위 `{part_id, price(낱개 가격), owned}`(부위 순서). 그림은 위 `parts` 에서 `part_id` 로 찾는다 — **묶음에 든 부위는 `slot` 필터와 상관없이 `parts` 에 실린다**.
  - `owned_all`: 모두 가졌다. `locked`: 든 부위 중 하나라도 내 레벨이 모자라다. `purchasable`: 로그인했고 · `owned_all` 아님 · `locked` 아님.
- `palettes`: 고를 수 있는 색 — 내 아바타 응답과 같은 모양·같은 순서(`SKIN` 키 하나, 비어 있을 수 있다). 비로그인·아바타를 만들지 않은 사람의 입혀 보기는 **첫 색**으로 몸을 물들인다(목록이 비면 그대로 그린다).
- 캐시하지 않는다 — 어드민에서 바꾼 값이 다음 조회부터 나온다.

### 구매

성공 응답 `{"part_id": 31, "paid_price": 30, "blue_spent": 10, "pink_spent": 20, "balance": {"blue": 0, "pink": 15, "total": 15}}`.

- 확인은 모두 **차감 전**이고, 통과하면 한 트랜잭션으로 구매 기록(`avatar_purchase`)·다이아 차감·원장(`diamond_history` 타입 `AVATAR_SHOP`, `source_id` = 구매 기록 ID, 핑크에서 나간 양은 `pink_amount` 음수)·보유 행(`user_avatar_part`)을 남긴다.
- **`Idempotency-Key`**(영숫자·하이픈 8~64자, 선물하기와 같은 규칙): 같은 유저·같은 키의 재요청은 차감 없이 저장된 구매의 값과 **지금** 잔액으로 응답한다. 다른 부위를 살 때 쓴 키를 다시 쓰면 400 `121150`.
- 키 없이 두 번 누르면 두 번째는 "이미 보유" 409 로 끝난다(동시에 와도 한 번만 결제된다).
- 구매 알림 `AVATAR_PART_PURCHASED` 가 온다 — 누르면 프로필의 '내 아바타' 탭(`/profile/{userId}?tab=avatar`).

**거절**(4xx, 본문 `{code, message, value}` — `message` 는 `Accept-Language` 의 문장). **웹은 코드 번호가 아니라 `value` 의 키로 화면을 가른다**: `shortage` = 잔액 부족(충전으로 안내), `required_level` = 레벨 잠금, `owned` = 이미 보유(목록을 다시 읽는다), `in_progress` = 처리 중.

| HTTP | code | message 키 | 언제 · `value` |
|---|---|---|---|
| 400 | `121150` | `error.avatar.shop.key_invalid` | `Idempotency-Key` 형식 오류 · 다른 것을 살 때 쓴 키 |
| 409 | `121151` | `error.avatar.shop.in_progress` | 같은 키의 요청이 처리 중 · `{in_progress: true}` |
| 404 | `121152` | `error.avatar.shop.part_not_found` | 없는 부위·준비 중인 부위 |
| 400 | `121153` | `error.avatar.shop.not_on_sale` | 판매가 끝난 부위 |
| 400 | `121154` | `error.avatar.shop.not_purchasable` | 다이아로 사는 종류가 아님(기본 제공·레벨 획득) |
| 409 | `121155` | `error.avatar.shop.already_owned` | 이미 가지고 있다 · `{owned: true}` |
| 403 | `121156` | `error.avatar.shop.level_locked` | 내 레벨이 필요한 레벨보다 낮다 · `{required_level, level}` (문구에 필요한 레벨) |
| 400 | `121157` | `error.avatar.shop.insufficient_diamonds` | 블루 + 핑크가 가격보다 적다 · `{shortage, price, balance}` (문구에 모자란 개수) |
| 400 | `121102` | `error.avatar.request.invalid` | 부위 ID 가 숫자가 아님 · 모르는 `slot` 값 |

먼저 걸리는 사유가 나간다(표의 `121150` → `121152` → `121153` → `121154` → `121155` → `121156` → `121157` 순). 로그인하지 않은 구매는 401.

### 묶음 구매

성공 응답 `{"bundle_id": 4, "granted_part_ids": [44], "paid_price": 50, "blue_spent": 10, "pink_spent": 40, "balance": {"blue": 0, "pink": 15, "total": 15}}`.

- **낼 값**은 목록의 `my_price` 와 같은 규칙으로 **그 순간 다시 계산**한다(묶음 가격 − 이미 가진 부위의 낱개 가격, 0 이상). **0 이면 잔액과 상관없이 지급한다**(원장에는 0 인 행이 남는다).
- **아직 안 가진 부위만 받는다** — `granted_part_ids` 가 이번에 새로 받은 부위다(ID 가 작은 것부터). 보유 행은 `acquire_source = BUNDLE` 이고 낸 값은 구매 기록(`avatar_purchase.bundle_id`·`price`)에 있다.
- 같은 `Idempotency-Key` 의 재요청은 차감 없이 그때 받은 부위와 **지금** 잔액으로 응답한다. 낱개 구매에 쓴 키를 묶음에 다시 쓰면(또는 반대) 400 `121150`.
- 묶음과 그 안의 낱개를 동시에 사도 한 부위를 두 번 사지 않는다 — 낱개가 먼저면 묶음은 그 부위를 뺀 값으로 나머지만 사고, 묶음이 먼저면 낱개는 "이미 보유" 409 다.
- 구매 알림 `AVATAR_PART_PURCHASED` 가 묶음 이름으로 한 번 온다.

거절은 낱개 구매와 같은 모양이다(모두 차감 전):

| HTTP | code | message 키 | 언제 · `value` |
|---|---|---|---|
| 400 | `121150` | `error.avatar.shop.key_invalid` | `Idempotency-Key` 형식 오류 · 다른 것을 살 때 쓴 키 |
| 409 | `121151` | `error.avatar.shop.in_progress` | 같은 키의 요청이 처리 중(다른 구매와 세 번 겹친 경우 포함) · `{in_progress: true}` |
| 404 | `121170` | `error.avatar.shop.bundle_not_found` | 없는 묶음·준비 중인 묶음 |
| 400 | `121171` | `error.avatar.shop.bundle_not_on_sale` | 판매가 끝난 묶음 · 든 부위 중 판매 중이 아닌 것이 있다 |
| 409 | `121172` | `error.avatar.shop.bundle_all_owned` | 든 부위를 모두 가졌다 · `{owned: true}` |
| 403 | `121156` | `error.avatar.shop.level_locked` | 든 부위 중 내 레벨이 모자란 것이 있다 · `{required_level(그중 가장 높은 것), level}` |
| 400 | `121157` | `error.avatar.shop.insufficient_diamonds` | 블루 + 핑크가 낼 값보다 적다 · `{shortage, price(= 내가 낼 값), balance}` |

검사 순서는 표의 순서와 같다(같은 키의 저장된 구매 확인은 키 형식 다음).

## 아바타 레벨 보상 — `gamificationservice/avatar` (`AvatarLevelRewardTxService`·`AvatarLevelRewardService`·`AvatarLevelRewardBackfillService`)

레벨을 올리며 얻은 부위로 아바타를 꾸민다. 어드민이 부위에 얻는 방법 "레벨 획득"(`acquire_type = LEVEL`)과 획득 레벨(`acquire_level`)을 적고 판매 중으로 바꾸면, 그 레벨이 된 유저는 그 부위를 무료로 받는다. 레벨은 내려가지 않으므로 준 부위를 거두는 길은 없다.

### 지급 규칙 (한 곳 — `AvatarLevelRewardTxService.grantMissing`)

**판매 중인 레벨 획득 부위 중 획득 레벨이 그 유저의 레벨 이하이고 아직 안 가진 것을 모두 준다.**

- 준비 중·판매 끝 부위는 주지 않는다(이미 받은 부위는 판매가 끝나도 그대로 가진다).
- 몇 번 실행해도 결과가 같다 — 보유 행(`user_avatar_part`, `acquire_source = LEVEL`, 낸 값 없음)을 "없으면" 넣고, 실제로 새로 들어간 부위만 받은 것으로 센다.
- 상점 목록에서 레벨 획득 부위는 받기 전에는 `owned: false` 와 `acquire_level` 로 보이고(살 수 없다 — `purchasable: false`), 받은 뒤에는 `owned: true` 다.

### 세 경로

| 경로 | 언제 | 알림 |
|---|---|---|
| 레벨업 때 | 경험치가 올라 레벨이 오른 직후(그 요청의 응답이 나가기 전) — 한 번에 여러 레벨이 올라도 새 레벨 이하의 빠진 부위를 모두 | **한 건** |
| 읽을 때 채우기 | 로그인한 사람이 `GET /api/v1/avatar/me`·`GET /api/v1/avatar/catalog` 를 부를 때, 읽기 전에 | 없음 |
| 이미 넘은 유저 채우기 | 운영자가 내부 API `POST /api/internal/avatar/level-rewards/backfill` 을 부를 때 | 없음 |

- **읽을 때 채우기**는 레벨업 처리를 놓쳤거나 어드민이 레벨 획득 부위를 나중에 판매 중으로 바꾼 경우를 메운다 — 이미 레벨 5 인 사람에게 "레벨 3 에 받아요"가 보이지 않는다. 빠진 것이 없으면 조회 한 번이 더해질 뿐이고, 채우기가 실패해도 조회는 응답한다. 비로그인 요청은 아무것도 채우지 않는다.
- **이미 넘은 유저 채우기**는 판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 이상인 유저를 유저 ID 순으로 500명씩 끝까지 훑는다. 탈퇴·정지 유저는 건너뛴다. 응답·실행 방법은 `docs/INTERNAL_API.md` "아바타 레벨 보상".

### 알림

한 번의 레벨업에서 새로 받은 부위가 있으면 `AVATAR_PART_GRANTED` 알림이 **한 건** 온다(ITEM 카테고리 — 끌 수 없다, 방해금지 시간에는 푸시만 빠진다). 누르면 내 프로필의 '내 아바타' 탭(`/profile/{userId}?tab=avatar`).

- 부위 하나: `'초록 후드' 아이템을 받았어요. 지금 입어 보세요!`
- 여러 개: `'초록 후드' 외 2개 아이템을 받았어요. 지금 입어 보세요!` — 이름이 나오는 대표 부위는 받은 것 중 획득 레벨이 가장 높은 부위다.
- 이름은 받는 사람 언어로 등록된 이름(없으면 한국어 이름), 문장은 5개 언어(ko·en·ja·ar·zh).
- 레벨업 알림(`LEVEL_UP`)과는 따로 온다.

### 배포 뒤 할 일

(운영에 처음 낼 때의 전체 순서는 아래 "아바타 운영 배포".)

**레벨 획득 부위를 판매 중으로 바꾼 뒤, 운영자가 `POST /api/internal/avatar/level-rewards/backfill` 을 한 번 부른다.** 이미 그 레벨을 넘은 유저에게 부위가 들어간다(알림 없음). 부르지 않아도 유저가 내 아바타·상점 목록을 열 때 자기 것은 채워진다 — 이 API 는 열지 않은 유저까지 미리 채워 둔다. 레벨 획득 부위를 나중에 더 판매 중으로 바꿨을 때 다시 불러도 된다(이미 준 것은 다시 주지 않는다).

## 아바타 — 탈퇴·완전 삭제 (`UserAvatarRemover`·`AvatarUserWithdrawnListener`)

| | 아바타 구성(`user_avatar`·`user_avatar_slot`) | 가진 부위(`user_avatar_part`) | 구매 기록(`avatar_purchase`) | 다이아 원장(`diamond_history`) |
|---|---|---|---|---|
| **회원 탈퇴**(본인 탈퇴·어드민 즉시 탈퇴) | **지운다** | 남긴다 | 남긴다 | 남긴다 |
| **완전 삭제 스크립트**(`docs/scripts/delete_user`) | 지운다 | 지운다 | 지운다 | 지운다 |

**탈퇴하면** 그 유저의 아바타 구성이 탈퇴 직후(탈퇴 응답이 나가기 전) 지워진다.

- 그 유저의 프로필에서 아바타가 보이지 않는다 — `GET /api/v1/avatars/{userId}` 가 `configured: false`.
- 어드민 색 목록의 "쓰는 유저 수"에서 빠진다(탈퇴한 유저만 쓰던 색은 지울 수 있게 된다).
- 어드민 통계의 "지금 착용한 유저 수"와 "아바타를 만든 유저 수"에서 빠진다.
- **가진 부위와 구매 기록은 남는다** — 다이아를 쓴 근거다. 그래서 통계의 **"보유 유저 수"·판매 수·구매 이력에는 탈퇴한 유저가 그대로 든다**(착용률의 분모에도 남는다).
- 지우다 실패해도 탈퇴는 그대로 끝난다(서버 error 로그). 그 구성은 완전 삭제 스크립트가 지운다.
- 재가입은 새 계정(새 유저 ID)이라 예전 계정의 부위가 따라오지 않는다.

**완전 삭제 스크립트**는 아바타 4표를 모두 지운다. 아바타 구매는 다이아를 쓴 기록이지 실결제 기록이 아니라서, 프로필 상점의 보유·다이아 원장을 지우는 것과 같은 쪽에 뒀다(실결제 사실은 `diamond_bundle_purchase` 에 남는다 — 그 표는 보존이다). 방침·실행 방법은 `docs/scripts/delete_user/README.md`.

## 아바타 운영 배포 — 순서와 배포 뒤 할 일

앱 심사가 없다(화면은 웹이고 앱은 웹뷰다). 서버와 웹만 낸다.

### 1. 배포 순서

| 순서 | 무엇 | 알아 둘 것 |
|---|---|---|
| ① | **DB** — 따로 할 일 없음 | 아바타 표는 Flyway(`db/migration/gamification/V1_3_0_002`~`006`)가 product 서버가 뜰 때 만든다. 수동 SQL 은 없다 |
| ② | **platform** | 알림 종류 `AVATAR_PART_PURCHASED`·`AVATAR_PART_GRANTED` 와 이벤트가 들어 있다 — product 보다 먼저 |
| ③ | **product** | 이 문서의 API 전부 |
| ④ | **admin-service** | product 내부 API(`/api/internal/avatar/**`)를 어드민 화면에 전달한다 — product 뒤에 |
| ⑤ | **어드민 웹** | 아바타 아이템·색 목록·묶음·통계·구매 이력 화면 |
| ⑥ | **웹** | 내 아바타·상점 화면 |

### 2. 운영에 내도 화면은 바로 바뀌지 않는다

**남·녀 각각의 몸·상의·하의 기본 부위(기본 제공)를 판매 중으로 등록하기 전에는 사용자 화면이 바뀌지 않는다** — `GET /api/v1/avatar/me` 의 `available` 이 false 라 웹이 아바타 입구를 보여 주지 않는다. 그래서 코드를 먼저 내고, 준비가 끝났을 때 어드민에서 열 수 있다.

### 3. 어드민에서 할 일 (입구를 열기 전)

1. **피부색 등록** — 색 목록(`SKIN`)에 고를 수 있는 색을 순서대로 넣는다. 첫 색이 기본 피부색이다.
2. **부위 등록** — 그림을 올리고 판매 중으로 바꾼다.
   - 기본 제공 부위: 남·녀의 몸·상의·하의(이것이 모두 판매 중이 되는 순간 입구가 열린다 — **마지막에 바꾼다**).
   - 레벨 획득 부위(획득 레벨을 적는다), 다이아 구매 부위(가격·필요하면 구매 가능 레벨), 묶음.
   - dev 에서 다듬은 것을 그대로 옮기려면 SQL 레포의 운영 초기 데이터 스크립트를 쓴다(그림 파일을 운영 저장소로 복사하는 일 포함 — 이 레포가 아니라 `level-up-together-sql` 의 `queries/developing/1.3.0/avatar_seed/` 에 있다. 운영에 적용한 뒤에는 `done/migration/1.3.0/` 으로 옮겨진다).
3. **레벨 보상 채우기** — 레벨 획득 부위를 판매 중으로 바꾼 뒤 `POST /api/internal/avatar/level-rewards/backfill` 을 **한 번** 부른다(이미 그 레벨을 넘은 유저에게 준다, 알림 없음). 운영은 서버에 들어가 `https://localhost:8443` + `X-Internal-Api-Key` 로 부른다(`docs/INTERNAL_API.md` "인증"). 응답의 `granted_users`·`granted_parts` 로 결과를 본다. 다시 불러도 된다.
4. 기본 제공 부위를 판매 중으로 바꿔 입구를 연다.

### 4. 운영 설정(config)에 새로 넣을 키 — 없음

코드가 읽는 설정은 모두 기본값이 있거나 이미 있는 값을 따른다.

| 설정 | 어디서 오나 |
|---|---|
| `avatar.part.canvas-width`·`canvas-height`(391×300)·`image.max-bytes`(2MB) | 이 레포 `application.yml` 의 기본값 |
| 그림 저장 — 운영 | S3 저장소가 다른 이미지와 **같은 설정**(`app.upload.s3.bucket`·`cdn-base-url`)을 쓴다. 키는 `avatar/part/{uuid}.png`. 버킷 쓰기 권한과 CDN 은 경로를 가리지 않는다(인프라 코드 기준) |
| 그림 저장 — dev·local | `app.upload.avatar-image.path`·`url-prefix` 는 `application.yml` 기본값, `public-base-url` 은 탑 이미지의 값(`app.upload.tower-image.public-base-url`)을 따른다 |
| 통계 제외 유저 `app.stats.activity.excluded-user-ids` | KPI 가 쓰는 기존 값 그대로 |

### 5. 낸 뒤 확인

- 어드민 아바타 아이템 화면에서 그림 한 장을 올려 본다(운영 저장소 쓰기와 CDN 주소).
- 입구를 연 뒤 웹에서 아바타를 만들고 저장한다 → 어드민 통계의 "아바타를 만든 유저 수"가 오른다.
- 레벨 획득 부위가 있으면 채우기 응답의 수와 통계의 레벨 보상 수를 견준다.

## 닉네임 옆 국기 (LUT-904) — 사용자가 고른 국가, 켠 사람만

국적 칸이 없던 자리에 **사용자가 직접 고른 국가**를 둔다(로그인 IP 국가 `users.last_login_country_code` 는 접속 위치라 쓰지 않는다).
**국가를 고르고 "국기 표시"를 켠 사람만** 1단계 화면(프로필·피드 글·댓글·랭킹·길드원·탑 이름표)의 닉네임 옆에 국기가 보인다. 2단계(채팅·DM·친구 목록·게시판 등)는 LUT-905 — 알림 목록은 대상 아님.

- **저장**: `users.country_code`(ISO 3166-1 alpha-2 대문자, NULL = 안 고름) · `users.show_country_flag`(기본 false). DB CHECK 두 개(대문자 두 글자 · 국가 없이 표시 금지). 탈퇴 익명화 때 지운다.
- **설정 API** `PUT /api/v1/mypage/country {country_code, show_country_flag}` → `{country_code, show_country_flag}`(내 값).
  국가는 공백을 지우고 대문자로 받는다(`kr` = `KR`), `Locale.getISOCountries()` 에 없으면 **400 `030201`**. null·빈 값이면 국가를 지우고 표시도 끈다.
  국가 없이 `show_country_flag: true` 면 **400 `030202`**. `show_country_flag` 가 빠지면 false. 400 은 `CountrySettingExceptionHandler`(마이페이지 패키지 한정 `HIGHEST_PRECEDENCE`) — 플랫폼은 `CustomException` 을 500 으로 바꾼다.
- **내 값** `GET /api/v1/mypage` 의 `user_info.country_code`·`show_country_flag` — 표시를 꺼도 고른 국가는 그대로 내려간다(설정 화면용).
- **공개 값 `country_code`** = 표시를 켠 경우에만 코드, 아니면 null(`Users.getPublicCountryCode()` — 공개 응답·스냅샷은 반드시 이 값). 붙은 곳:

| 화면 | 엔드포인트 | 출처 |
|---|---|---|
| 프로필 | `GET /api/v1/mypage/profile/{userId}` (본인 조회도 같은 규칙) | `users` 직접 |
| 피드 글 작성자 | `GET /api/v1/feeds/{public,timeline,search,user/{id},guild/{id},category/{c}}`, `GET /api/v1/feeds/{feedId}`, `PUT /api/v1/feeds/{feedId}/visibility`, BFF `/api/v1/bff/home`(`feeds`)·`/bff/guild/list`(`guild_activity_feeds`) 의 피드 항목 (`ActivityFeedResponse`) | `activity_feed.user_country_code` 스냅샷 |
| 피드 댓글·대댓글 작성자 | `GET /api/v1/feeds/{feedId}/comments`(`replies[]` 포함), `POST`·`PUT .../comments` | `feed_comment.user_country_code` 스냅샷 |
| 랭킹 | `/api/v1/rankings/level`·`/level/category/{c}`·`/level/weekly`·`/level/monthly`·`/realtime`·`/friends`·`/my/level`·`/my/level/category/{c}`·`/my/level/weekly`·`/my/level/monthly` (`LevelRankingResponse`) | 프로필(`UserProfileInfo.countryCode`) |
| 길드원 | `GET /api/v1/guilds/{id}/members`, BFF `/api/v1/bff/guild/{id}`(`members`), 부마스터 승격·해제·직접 초대 응답 (`GuildMemberResponse`) | 프로필 |
| 탑 이름표 | `GET /api/v1/tower/instances/{id}/presence`(`occupants[]`), `/topic/tower/instances/{id}` 의 `ENTER` (`TowerPresenceView`, NON_NULL 이라 없으면 빠진다) | Redis presence(`TowerPresence.countryCode`) |

- **반영 경로**: 설정 저장 → 프로필 캐시 evict(지금 + 커밋 뒤 한 번 더) → `UserProfileChangedEvent(countryCode = 공개 값)` →
  ① `FeedProfileSnapshotEventListener`(AFTER_COMMIT + `@Async`, `fallbackExecution`)가 그 유저의 모든 글·댓글 스냅샷을 닉네임·사진과 함께 덮는다(수 초 안) —
  닉네임 변경·사진 변경·레벨업 재발행도 지금 공개 국가를 실으므로 어느 경로든 스냅샷이 맞춰진다. 새 글·댓글은 만들 때 프로필(직접 작성)이나 `UserQueryFacade.getPublicCountryCode`(시스템 피드·미션 공유 피드)로 찍는다.
  ② `TowerAvatarChangeListener.onProfileChanged` 가 탑에 있으면 presence 를 다시 채워 `ENTER` — 방에 있는 동안에도 끄면 바로 사라진다.
  ③ 프로필·랭킹·길드원은 조회 때 읽는다(`userProfile` 캐시 5분, 저장 때 evict).
- **캐시**: `userProfile`(Redis, 5분)의 `UserProfileInfo` 에 `countryCode` 가 더해졌다. 배포 시점엔 모두 국가가 없어(null) 옛 캐시 JSON 의 빈 값이 곧 맞는 값이라 키 버전은 올리지 않는다(LUT-534 문제 없음). 바꿀 때는 evict(+커밋 뒤 evict).
  참고: 이 캐시는 record 를 `NON_FINAL` 기본 타입 정보로 되살리지 못해 실제로는 매번 원본 조회로 떨어진다(LUT-904 조사 때 확인, 기존 동작).
- **구앱·구웹 호환**: 응답 필드는 추가만. `country_code` 를 모르는 클라이언트는 무시한다.

### 2단계 (LUT-905) — 채팅·DM·친구·검색·게시판·댓글·초대·시즌·탑 채팅

**필드 이름 규칙**: 그 객체의 닉네임 필드 이름에서 `nickname` 을 `country_code` 로 바꾼다(`sender_nickname` → `sender_country_code`), 닉네임 필드가
`author_name` 처럼 `nickname` 이 아니면 같은 접두사 + `country_code`(`author_country_code`). 값은 1단계와 같은 공개 값(켠 사람만, 아니면 null).

| 화면 | 엔드포인트 / 토픽 | 객체 → 필드 | 출처 |
|---|---|---|---|
| 길드 채팅 | `GET /api/v1/guilds/{id}/chat`·`/new`·`/after/{id}`·`/before/{id}`·`/search`·`/with-unread`, `POST .../chat`, WS `/topic/guild/{id}/chat` | `ChatMessageResponse.sender_country_code` (시스템 메시지 null) | 조회 때 묶음 |
| 길드 채팅 참여자 | `GET .../chat/participants`, `POST .../chat/join` | `ChatParticipantResponse.user_country_code` | 조회 때 묶음 |
| DM 메시지 | `GET /api/v1/guilds/{id}/dm/messages/{otherUserId}`·`/conversations/{cid}/messages`·`.../before/{beforeId}`, `POST .../dm/send/{rid}`, WS `/user/queue/dm` | `DirectMessageResponse.sender_country_code` | 조회 때 묶음 |
| DM 대화방(상대) | `GET .../dm/conversations`, `POST .../dm/conversations/{otherUserId}` | `DirectConversationResponse.other_user_country_code` | 프로필 |
| 친구·차단 목록 | `GET /api/v1/friends`·`/all`·`/blocked` | `FriendResponse.friend_country_code` | `users` 행 |
| 받은 친구 요청 | `GET /api/v1/friends/requests/received` | `FriendRequestResponse.requester_country_code` (보낸 요청·요청 응답은 닉네임처럼 null) | `users` 행 |
| 통합 검색 | `GET /api/v1/bff/search` | `users[].country_code`, `feeds[].user_country_code` | `users` 행 / 피드 스냅샷 |
| 길드 게시판 | `GET /api/v1/guilds/{id}/posts`·`/type/{t}`·`/notices`·`/search`·`/{postId}`, 작성·수정·고정, BFF `/bff/guild/{id}`(`posts.content[]`)·`/bff/guild/list`(`guild_notices[]`) | `GuildPostListResponse`·`GuildPostResponse.author_country_code` | 조회 때 묶음 |
| 길드 게시판 댓글 | `GET .../posts/{postId}/comments`(`replies[]` 포함), 작성·수정 | `GuildPostCommentResponse.author_country_code` | 조회 때 묶음 |
| 미션 댓글 | `GET /api/v1/missions/{id}/comments`, `POST` | `MissionCommentResponse.user_country_code` | 조회 때 묶음 / 작성은 프로필 |
| 길드 가입 신청 | `GET /api/v1/guilds/{id}/join-requests` | `GuildJoinRequestResponse.requester_country_code` | 프로필 |
| 길드 초대 | `GET /api/v1/users/me/guild-invitations`·`/guilds/{id}/invitations`, `POST .../invitations`·`/guild-invitations/{id}/accept` | `GuildInvitationResponse.inviter_country_code`·`invitee_country_code` | 프로필 / 조회 때 묶음 |
| 받은 선물 | `GET /api/v1/shop/gifts/received/unopened` | `ShopGiftReceivedResponse.sender_country_code` | 프로필 |
| 홈 MVP | `GET /api/v1/home/today-players`, BFF `/bff/home/mvp`(`rankings[]`) | `TodayPlayerResponse.country_code` | `users` 행 (캐시 `todayPlayers*`) |
| 시즌 MVP·시즌 랭킹 | `GET /api/v1/home/season`(`season_mvp_players[]`), BFF `/bff/home/mvp`(`season_mvp_players[]`)·`/bff/season/current`·`/{seasonId}`(`player_rankings[]`) | `SeasonMvpPlayerResponse`·`SeasonMvpPlayerDto.country_code` | 프로필 (캐시 `seasonMvpData`) |
| 탑 채팅 | `POST`·`GET /api/v1/tower/instances/{id}/chat`, `/topic/tower/instances/{id}` 의 `CHAT`(`chat`) | `TowerChatMessage.country_code` (방문객 null) | 보낼 때 presence, 이력은 조회 때 묶음 |
| 탑 NPC 쪽지 | `GET /api/v1/tower/npcs/{npcId}/entries/random`, `POST .../entries` | `TowerNpcEntryView.author_country_code` (방문객·시드 null) | 조회 때 묶음 |

- **조회 때 묶음** = 응답을 만든 뒤 작성자 ID 를 모아 `UserQueryFacade.getPublicCountryCodes`(platform kernel, product 구현은 `users` PK IN 한 번 — 500개씩)로 읽는다(`global/country/PublicCountryCodes`).
  큰 표(채팅·DM·게시판·댓글)에 스냅샷 컬럼·백필을 두지 않고, 설정을 바꾸면 **다음 조회부터 바로** 반영된다(스냅샷 동기화 지연·실패로 숨긴 국가가 남지 않는다). 국기는 꾸밈 데이터라 조회가 실패하면 warn 로그만 남기고 국기 없이 내려간다.
- **탑 채팅 이력**은 Redis 에 보낼 때 값이 남지만 `history` 가 지금 공개 국가로 다시 채운다(끄면 지난 메시지에서도 빠진다). `CHAT` 브로드캐스트는 presence 의 공개 국가(LUT-904 가 설정 변경 때 다시 채운다).
- **캐시**: `todayPlayers`·`todayPlayersByCategory`(2분)·`seasonMvpData`(10분)는 `UserProfileChangedEvent`(국기 설정도 낸다) 때 `HomeCacheEvictListener.handleProfileChanged` 가 비운다(`fallbackExecution` — 레벨업 재발행 경로).
- **넣지 않은 곳**: 알림 목록(보낸 사람 필드가 없고 닉네임은 문장 안), 레벨 외 랭킹 `RankingResponse`(닉네임이 늘 null), 보낸 친구 요청(닉네임 없음), 관리자·내부 API, 일별 MVP 기록(어드민 전용).

## Signup Token Flow (QA-108) — 회원가입 흐름

OAuth 콜백 시점에 `Users` row를 곧바로 INSERT하지 않고 **임시 signup token**으로 Redis 세션을 만든다. 닉네임/약관 동의가 모두 완료된 시점에 비로소 INSERT → 중도 이탈 시 잔여 row가 남지 않는다.

- `SignupTokenService` (TTL 30분, Redis)
  - `signup:{provider}:{emailHash}` → `SignupSessionData` JSON
  - `signup-token:{token}` → `{provider}:{emailHash}` 인덱스 (양방향)
  - 같은 (provider, email)로 다시 들어오면 `createOrRefresh` 가 옛 토큰 인덱스를 지우고 새 토큰(UUID)으로 교체
- 발급 경로: 웹 `GET|POST /oauth/callback/{provider}`, 앱 네이티브 SDK `POST /oauth/mobile/login` — 기존 유저는 JWT, 신규 유저는
  `SocialLoginResponseDto{new_user=true, signup_token, suggested_nickname}` (`Oauth2Controller`. 필드는 `isNewUser` 지만 Lombok boolean
  getter `isNewUser()` 라 JSON 키는 `new_user` — REST Docs `Oauth2ControllerTest` 기준)
- 가입 완료: `POST /oauth/complete-signup` — 헤더 `X-Signup-Token` + 본문 `CompleteSignupRequestDto`(`nickname` 2~10자, `agreed_terms[]`,
  optional `device_type`·`device_id`·`preferred_locale`, LUT-599 optional `utm_source/medium/campaign`·`invite_code`) → users INSERT + JWT(`CreateJwtResponseDto`)
  - 서버 검증 순서(`Oauth2Service.completeSignup`): 필수 약관 전부 동의(LUT-366) → 예약 닉네임(`NICKNAME_006`, LUT-705) → 닉네임 중복, 대소문자 무시
    (`NICKNAME_001`, LUT-873) → 같은 (provider, email) 활성 유저 존재(`error.signup.already_completed`). 저장 직후 flush 해 부분 유니크 인덱스
    `uk_users_nickname_lower` 위반(동시 가입)도 `NICKNAME_001` 로 돌려준다. `preferred_locale` 은 지원 언어면 요청값, 아니면 세션값(QA-207)
  - 유입 채널(`signup_channel` 등)은 클라이언트가 아니라 `SignupChannelPolicy` 가 결정해 1회 기록(규칙은 CLAUDE.md "가입 유입 채널")
- 토큰 생존 확인: `GET /oauth/signup-session/check` (헤더 `X-Signup-Token`, 새로고침·재진입용 `{valid}`)
- 닉네임 중복 체크: `GET /api/v1/mypage/nickname/check` (비인증 허용)

## Race Condition (중복 키 오류) 해결 패턴 — `*Creator` REQUIRES_NEW 빈 (LUT-538/539)

"없으면 생성" insert 는 **호출자와 분리된 트랜잭션(`REQUIRES_NEW`) 전용 빈**에서 하고, 호출자는 중복 예외를 잡은 뒤 **재조회**한다.
같은 트랜잭션에서 `saveAndFlush + catch` 로 흡수하면 제약 위반이 세션을 오염시켜(`don't flush the Session after an exception occurs`)
rollback-only 가 되고, 재조회에 성공해도 커밋 시 `UnexpectedRollbackException` → 요청 전체 500 이 된다(예전 이 문서의 권장 패턴이 바로 이것이었다).

```java
// 내부 빈 — 예외를 삼키지 않는다 (삼키면 rollback-only 내부 트랜잭션 커밋 시 UnexpectedRollbackException)
@Transactional(transactionManager = "gamificationTransactionManager", propagation = Propagation.REQUIRES_NEW)
public void create(String userId) {
    userStatsRepository.saveAndFlush(UserStats.builder().userId(userId).build());
}

// 호출자 — 반환 엔티티를 쓰지 말고(detached) 자기 컨텍스트에서 재조회
try {
    userStatsCreator.create(userId);
} catch (DataIntegrityViolationException e) {
    // 다른 요청이 먼저 생성 — 아래 재조회가 그 행을 집는다
}
return userStatsRepository.findByUserId(userId).orElseThrow(...);
```

| Creator 빈 | 호출 지점 | 중복 시 |
|---|---|---|
| `UserStatsCreator` (LUT-538) | `UserStatsService.getOrCreateUserStats` | 재조회 |
| `UserAchievementCreator` (LUT-538·719) | `AchievementService.getOrCreateUserAchievement` | `ON CONFLICT DO NOTHING` — 0행이면 false → 재조회 |
| `AttendanceRecordCreator` | `AttendanceService.checkIn` | 재조회 후 `alreadyCheckedIn` 응답 |
| `GuildMemberDailyPointCreator` | `GuildPointService.findOrCreateDaily` | 재조회 |
| `UserItemCreator` | `UserItemService.grantItem` | `null` 반환(중복 지급 스킵) |
| `NotificationCreator` (id 반환) | `NotificationService.createNotificationInternal`(dedup 타입) | 호출자가 스킵, 성공 시 id 로 재조회 |
| `DailyMissionInstanceCreator` (id 반환) | `CreateNextPinnedInstanceStep.createWithRetry` | seq 재조회 후 최대 3회 재시도 |

LUT-539 미표기 행은 전부 LUT-539 에서 전환. 미션 생성 멱등 키 선점(`MissionIdempotencyTxService`, LUT-577)도 같은 이유로 REQUIRES_NEW 다.
경합이 잦은 지점은 insert 를 `ON CONFLICT DO NOTHING` 네이티브 쿼리로 해 중복 키 ERROR 로그를 없앤다(LUT-719 — catch 로 흡수해도 Hibernate·log4jdbc 가 중복마다 ERROR 를 남긴다).
반환 행 수(1/0)로 생성 여부를 안다. 같은 방식: `like_given_log`(LUT-890)·`practice_shield_log`(LUT-924)·`shop_gift_restriction`(LUT-887)·`tower_floor_visit`(LUT-634)·NPC 글 신고(LUT-760).
트레이드오프: 내부 트랜잭션이 먼저 커밋되므로 호출자가 이후 실패하면 생성된 행은 남는다 — 빈 행·멱등 행만 이 방식으로 만들 것.
