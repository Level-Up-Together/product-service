# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Development Commands

```bash
# Build
./gradlew clean build

# Run service + app tests (7,300+ — platform kernel/infra/saga 테스트는 platform 레포에서 별도 실행)
./gradlew test

# Run tests by module
./gradlew :service:test             # all service + global tests
./gradlew :app:test                 # application context, benchmark

# Run single test class / method
./gradlew :service:test --tests "*.Oauth2ControllerTest"
./gradlew :service:test --tests "*.Oauth2ControllerTest.getOauth2LoginUri"

# Run application
./gradlew bootRun                                          # Default (port 8443)
./gradlew bootRun --args='--spring.profiles.active=test'   # Test profile (port 18080)

# Generate API documentation
./gradlew openapi3 && ./gradlew sortOpenApiJson && ./gradlew copySortedOpenApiJson

# Generate GraphQL classes from DGS schema
./gradlew generateJava

# Test coverage report (minimum INSTRUCTION 80% + BRANCH 80% — service 모듈 jacocoTestCoverageVerification 이 check/CI 에서 강제)
./gradlew test jacocoTestReport
# Report: service/build/reports/jacoco/html/index.html
```

## Architecture Overview

**Multi-Service Monolith**: Spring Boot 3.4.5, Java 21, Gradle multi-module (`service` + `app` +
`includeBuild ../level-up-together-platform`). 13개 서비스가 단일 배포 단위지만 **서비스별 별도 DB** + Saga 패턴으로 MSA 전환 준비.
(adminservice는 별도 레포 `admin-service`(Admin Backend)로 이전됨)

**Why single service module**: 서비스 간 순환 의존성(user↔guild, user↔gamification 등)으로 독립 Gradle 모듈 불가.
`sourceSets.main.java.srcDirs`로 단일 컴파일.

**Platform shared library** (`../level-up-together-platform`):

- `kernel` — ApiResult, CustomException, Base Entity, Domain Events, **Facade 인터페이스** (UserQueryFacade,
  GuildQueryFacade, GamificationQueryFacade, MissionQueryFacade, TowerQueryFacade)
- `infra` — RedisConfig, JpaAuditingConfig, QueryDslConfig, JwtAuthenticationFilter, RestExceptionHandler,
  CryptoConverter
- `saga` — SagaOrchestrator, AbstractSagaStep (실행 로그는 메모리에만 — `saga_db` 는 2026-10-29 삭제, ADR-003)

### Service Modules

| Service               | Database        | 주요 책임                                      |
|-----------------------|-----------------|--------------------------------------------|
| `userservice`         | user_db         | OAuth2, JWT, 프로필, 친구·차단, 약관, UI 환경설정       |
| `missionservice`      | mission_db      | 미션 정의/진행/Saga, 미션북, daily instance(pinned) |
| `guildservice`        | guild_db        | 길드, 멤버, 경험치, 게시판, 초대                       |
| `chatservice`         | chat_db         | 길드 채팅, DM, 읽음 상태                           |
| `metaservice`         | meta_db         | 공통 코드, 캘린더, 레벨/출석 보상·길드 레벨 설정, **어드민 서비스 설정 `app_setting`** (Redis 캐시), 홈 화면 위젯 문장 `widget_message`. 금칙어·콘텐츠 번역 캐시 저장소도 meta_db |
| `feedservice`         | feed_db         | 피드 (CQRS Read Model), 좋아요, 댓글              |
| `notificationservice` | notification_db | 알림 생성/조회, FCM 푸시, 실시간(WS), 디바이스 토큰      |
| `gamificationservice` | gamification_db | 칭호, 업적, 통계, 경험치, 출석, 이벤트, 시즌, **상점/인벤토리/다이아**, 구독, 선물하기, 좋아요 주기 업적, 연속 실천·방어권, 아바타(부위·색 어드민 등록, 내 아바타 조회·저장) |
| `bffservice`          | -               | BFF API 통합, 통합 검색, 홈 화면 위젯 요약, 채팅 묶음 번역 `POST /api/v1/translations` |
| `noticeservice`       | -               | 공지/안내 (Admin Feign)                          |
| `supportservice`      | -               | 1:1 문의 + 신고 처리 (Admin Feign)               |
| `statsservice`        | stats_db        | **지표 집계(IR KPI)** — 유저 일별 활동(DAU 신호) 수집·적재 + 일별 KPI 스냅샷·코호트 리텐션·코호트 매출 + 첫날 행동별 리텐션 + 미션 통계 조회 + 언어별 사용자 수 |
| `towerservice`        | tower_db        | **레벨업 탑**(v1.1.5) — 층(어드민 CRUD·유저 목록, 저장 규칙 7개), 입장·인스턴스 배정·자동 착석, 미션 연동·상태 브로드캐스트·자리 기록, presence·실시간 위치·채팅/모더레이션·NPC·대기열·방문객·픽셀아트 — 상세는 "레벨업 탑" 절 |

### Transaction Manager (Critical)

`userTransactionManager`가 `@Primary`로 설정됨 → **각 서비스의 `@Transactional`에 명시적으로 트랜잭션 매니저 지정 필수**:

```java

@Transactional(transactionManager = "guildTransactionManager")
public void updateGuild(...) { ...}
```

| Service             | Transaction Manager                |
|---------------------|------------------------------------|
| userservice         | `userTransactionManager` (Primary) |
| missionservice      | `missionTransactionManager`        |
| guildservice        | `guildTransactionManager`          |
| chatservice         | `chatTransactionManager`           |
| metaservice         | `metaTransactionManager`           |
| feedservice         | `feedTransactionManager`           |
| notificationservice | `notificationTransactionManager`   |
| gamificationservice | `gamificationTransactionManager`   |
| statsservice        | `statsTransactionManager`          |
| towerservice        | `towerTransactionManager`          |

### Service Layer Pattern

각 서비스: `api/` (Controller) → `application/` 또는 `core/` (Service) → `domain/` (Entity/DTO/Enum) → `infrastructure/` (
Repository). 선택적으로 `scheduler/`, `saga/`. `feedservice`는 CQRS (`FeedQueryService` + `FeedCommandService`).

### Cross-Service Boundary Rules (MSA 준비)

**다른 서비스의 Repository/Service 직접 import 금지** — 반드시 Facade 인터페이스 사용:

```java
// BAD
private final UserTitleRepository userTitleRepository; // 다른 서비스 DB 직접 접근

// GOOD
private final GamificationQueryFacade gamificationQueryFacade;
```

Facade 인터페이스는 `lut-platform-kernel`에 정의, 각 서비스에서 구현. Facade DTO는 `io.pinkspider.global.facade.dto` (32개). Entity/Enum
import는 현행 유지 (MSA 전환 시 교체).

### API Response Format

All REST endpoints return `ApiResult<T>`:

```json
{
  "code": "000000",
  "message": "success",
  "value": {
    ...
  }
}
```

### Exception Handling (i18n)

`CustomException(code, messageKey)` — `RestExceptionHandler.resolveMessage()`가 `messageKey`로 MessageSource 조회, 없으면 원문
반환.

**피드 없음 404 · 볼 수 없는 피드 403** (`feedservice/api/exception/FeedExceptionHandler`): 플랫폼 `RestExceptionHandler`(HIGHEST_PRECEDENCE+1)는
`CustomException` 을 500 + error 로그로 낸다(`AUTH_001` 만 401). 그래서 피드는 전용 예외 두 개를 `HIGHEST_PRECEDENCE` 어드바이스로 먼저 받는다(시즌 `BffSeasonExceptionHandler` 와 같은 구조, error 로그 없음).
`FeedNotFoundException`(`000600` `error.feed.not_found`) → 404, `FeedAccessDeniedException`(`000720` `error.feed.access_denied`) → 403. 본문 `code`·`message` 는 예전과 같다(하위호환).
예전엔 둘 다 500 이라 웹이 "없는 글"과 서버 오류를 구분하지 못했다. 피드 없음 8곳(`FeedQueryService` 3·`FeedCommandService` 5 — 상세·댓글 목록·좋아요·댓글 쓰기·삭제·공개범위 수정·어드민 조회/삭제)과
`FeedAccessChecker.assertAccessible`(상세·댓글 목록·좋아요·댓글 쓰기·댓글 좋아요)이 이 예외를 던진다. 두 예외는 `CustomException` 을 상속하므로 예전처럼 잡던 코드는 그대로 동작한다.

**ApiStatus 코드 규칙** (6자리: 서비스 2자리 + 카테고리 2자리 + 일련번호 2자리):

| 서비스                  | 접두사 | 서비스                  | 접두사 |
|----------------------|-----|----------------------|-----|
| global               | 00  | payment-service      | 07  |
| bff-service          | 01  | meta-service         | 08  |
| api-gateway          | 02  | logger-service       | 09  |
| user-service         | 03  | stats-service        | 10  |
| guild-service        | 04  | batch-service        | 11  |
| mission-service      | 05  | gamification-service | 12  |
| app-push-service     | 06  | feed-service         | 13  |
| notification-service | 14  | tower-service        | 15  |

## Testing

| Module            | Tests  | Content                                                       |
|-------------------|--------|---------------------------------------------------------------|
| `platform:kernel` | 294    | util/wrapper/aop/converter/api tests + `NotificationTypeTest`  |
| `platform:infra`  | 102    | JwtUtil/JwtAuthenticationFilter/RestExceptionHandler/Crypto/Feign 등 (resolver/profanity 테스트는 `service`) |
| `platform:saga`   | 72     | saga framework tests (persistence 엔티티 테스트 18개는 2026-10-29 삭제) |
| `service`         | 8,257  | all service unit + controller tests, 10개 skipped (2026-12-31) |
| `app`             | 329    | `@SpringBootTest` (full context) + H2 통합(쿼리·트랜잭션 검증) + 벤치마크, 3개 skipped (2026-12-31) |

**커버리지 게이트** (`service/build.gradle` `jacocoTestCoverageVerification`, `check`에 연결): INSTRUCTION 80% + **BRANCH 80%**
두 룰. `jacocoExcludes`(config/dto/entity/enums/외부 의존 컴포넌트 등)가 리포트와 게이트에 동일 적용. 2026-12-31 기준 INSTRUCTION 95.12% /
BRANCH 91.60%. 분기 커버리지는 if/switch의 **모든 경로**를 요구하므로 새 조건 로직에는 양쪽 경로 테스트를 함께 작성할 것.
분기 공략 시 `jacocoTestReport.xml`의 `<line nr mb cb>`(mb=미커버 분기 수)로 정확한 라인을 찾을 수 있다. app 모듈의 75% 룰은
`check` 미연결·측정 대상 없음(무효).

**Shared utilities**: `service/shared-test/src/test/java/` (`ControllerTestConfig`, `BaseTestController`, `MockUtil`,
`TestApplication`). `kernel`의 `TestReflectionUtils`는 `java-test-fixtures` plugin으로 공유.

**Controller test**: `@WebMvcTest` + `@Import(ControllerTestConfig.class)` + `@AutoConfigureRestDocs` +
`@AutoConfigureMockMvc(addFilters = false)` + `@ActiveProfiles("test")`.

**Unit test**: `@ExtendWith(MockitoExtension.class)` + `@Mock`/`@InjectMocks`. JPA 엔티티 ID는 reflection으로 설정.

**Integration test** (`:app` only): `@SpringBootTest` + `@ActiveProfiles("test")` + 명시적
`@Transactional(transactionManager = "...")`.
**`@MockitoBean`·`properties` 를 더하면 스프링 컨텍스트가 하나 더 생긴다** — app 테스트 JVM 은 기본 힙 512MB 이고 컨텍스트 4개(기본 + LUT-653·887·890)로
이미 old 영역이 85% 를 넘는다. 5개째에서 OutOfMemoryError 가 Lettuce 이벤트 루프 스레드까지 죽여 종료 때 `LettuceConnectionFactory.stop` 이
끝나지 않고 gradle 이 1시간 넘게 멈췄다(2026-12-02). 새 통합 테스트는 가능하면 기본 컨텍스트를 그대로 쓰고, 가짜가 필요하면 테스트 동안만
빈 필드를 바꿔 끼운 뒤 되돌린다(`NotificationPushBadgeIntegrationTest` 참고).

**`app` 테스트는 Redis 가 필요하다** — test·push-test 프로필은 `localhost:6379`(비밀번호 없음)에 붙는다(`TEST_REDIS_HOST`·`TEST_REDIS_PORT`·`TEST_REDIS_PASSWORD`
로 바꿀 수 있다). 로컬은 `brew services start redis` 또는 `docker run -d -p 6379:6379 redis:7.0-alpine`, CI 는 두 워크플로의 `services: redis` 가 띄운다.
Redis 가 없으면 컨텍스트가 뜨다가 `RedisConnectionException` 으로 모든 `@SpringBootTest` 가 실패한다. 테스트가 남기는 키는 `CommonCodeTest`·`CryptoMetaDataTest`·`stream:app-push`·`userTitleInfo::*` 정도다(빈 Redis 에서 전체 테스트가 통한다).
예전엔 test 설정에 dev Redis 의 주소와 실제 비밀번호를 적어 두고 거기에 붙었다 — 공개 레포에 비밀번호가 드러나 있었고, dev 서버 방화벽을 닫자(2026-12-28)
GitHub 러너가 dev Redis 에 닿지 못해 CI 빌드가 막혔다(LUT-1043). **test 설정에 실제 서버의 주소·비밀번호를 적지 말 것. 테스트가 공용 서버에 기대게 만들지 말 것.**

**Test fixtures**: `service/{name}/src/test/resources/fixture/{servicename}/` JSON 파일 →`MockUtil.readJsonFileToClass()`.

**공개 엔드포인트 회귀 가드** (`SecurityConfigPublicEndpointTest`, LUT-350): 비로그인 허용 경로가 실제로 `SecurityConfig`에서
`permitAll`인지 검증한다.

기존 컨트롤러 테스트는 **구조적으로 경로 인가를 검증할 수 없다** — ① `ControllerTestConfig`의 테스트 필터체인이
`anyRequest().permitAll()`로 시큐리티를 통째로 끄고, ② `SecurityConfig` 자체가 `@Profile("!test")`라 `@ActiveProfiles("test")`
슬라이스에는 아예 올라오지 않는다.

그래서 이 테스트는 `@ActiveProfiles("security-guard")`(= `test`가 아님)로 **실제 `SecurityConfig`만** 올리고 컨트롤러는 하나도
등록하지 않는다. 차단되면 `AuthEntryPointJwt`가 401, 허용되면 핸들러가 없어 404가 나므로 단언은 "401인가 아닌가"로 충분하다.
**비로그인 허용 API를 추가할 때 이 테스트의 경로 목록에 함께 등록할 것.**

**CORS 허용 헤더 회귀 가드** (`SecurityConfigCorsTest`, LUT-587): 같은 `security-guard` 프로필로 실제 `SecurityConfig` 만 올려
preflight(OPTIONS) 응답의 `Access-Control-Allow-Headers` 를 검증한다. 클라이언트가 붙이는 커스텀 헤더(`X-Timezone`·`X-Signup-Token`·
`X-Device-Type`·`Idempotency-Key`·`X-Content-Language`) 전부 + 모르는 헤더 거부(와일드카드 아님) + 401 에러 응답의 CORS 헤더까지 고정한다.
**커스텀 헤더를 추가할 때 `SecurityConfig` 허용목록과 이 테스트의 `ALLOWED_CLIENT_HEADERS` 양쪽에 등록할 것.**

**OpenAPI 커버리지 가드** (`RestDocsOpenApiCoverageTest`): OpenAPI 명세(`openapi3`)는 epages `MockMvcRestDocumentationWrapper.document` 로 만든
조각만 담는다. 스프링 기본 `MockMvcRestDocumentation.document()` 는 테스트만 통과하고 그 API 는 Swagger·웹 명세 사본에서 빠진다(탑 API 33개·기기 토큰 등 46개가
그랬다). 이 테스트가 테스트 소스를 읽어 ① 기본 `document()` 사용 ② epages 조각이 하나도 없는 `@WebMvcTest` `*ControllerTest` 를 막는다.
기존 조각은 그대로 두고 `MockMvcRestDocumentationWrapper.document(id, ResourceSnippetParameters.builder().tag(..).description(..), 조각...)` 로 감싸면
요청·응답 필드·경로·쿼리 값이 OpenAPI 로 자동으로 옮겨진다. 태그는 사용자 API `Tower`·내부 API `… - Admin Internal` 관례.
POST·DELETE 의 쿼리 값은 `.param()` 이 아니라 `.queryParam()` 으로 보낼 것(폼 값으로 잡혀 `queryParameters` 조각이 실패한다).

## 코드 컨벤션

- **API 필드명**: snake_case (프론트 통신)
- **들여쓰기**: 4 spaces
- **DTO**: record 사용 권장
- **레이어 구조**: Controller → Service → Repository
- **테스트**: JUnit 5 + Mockito
- **날짜/시간**: ISO 8601 (`2026-03-24T14:30:45`), UTC 저장
- **에러 메시지**: i18n 메시지 키 (`error.xxx.yyy`), 한국어 하드코딩 금지
- **기본 언어**: 영어 (Default)
- **커밋 메시지**: `.claude/commands/commit.md` 규칙 — `type: [JIRA-번호] 설명`, 50자 이내, 한글, "with claude" 푸터 금지

### 코드 포맷팅 (Spotless + google-java-format AOSP)

전 Java 저장소는 Spotless + google-java-format(AOSP, 4-space, 100col)으로 자동 포맷팅 강제. Import 정렬 자동.
검사 경로는 `src/**` + `*-service/src/**` + `shared-test/src/**` (LUT-532 — 이전엔 `service/src`만 검사되어 서비스 코드 90%가 빠져 있었다.
새 서비스 디렉토리는 `*-service/` 명명을 따를 것). 일괄 포맷 커밋은 `.git-blame-ignore-revs`에 등록 — `git config blame.ignoreRevsFile .git-blame-ignore-revs`.

```bash
./gradlew spotlessApply  # 적용
./gradlew spotlessCheck  # CI에서 사용 — 위반 시 빌드 실패
```

**IntelliJ 사용자 권장 설정**: `google-java-format` 플러그인 + AOSP 모드 + VM Options `--add-exports`. 또는 Code Style을 Default IDE로 두기. 상세는 [`docs/CODE_FORMATTING.md`](docs/CODE_FORMATTING.md).

**Claude는 Java 코드 수정 후 반드시 `./gradlew :모듈:spotlessApply`를 실행하여 형식을 정정한다.** 작성 시 IDE 결과와 어긋날 수 있어 마무리 단계로 spotless 적용 필수.

## 브랜치 흐름 (전 레포 공통, 2026-10-29)

대상: product-service · admin-service · level-up-together-platform · level-up-together-frontend · level-up-together-admin-frontend · LevelUpTogetherReactNative.

| 작업 | 어디서 분기 | 브랜치 | 끝나면 |
|---|---|---|---|
| Jira 핫픽스 (parent LUT-123) | `main` | `hotfix/LUT-###` | `main` 에 머지 → 운영 배포 → 진행 중인 `epic/vX.Y.Z` 에도 머지 |
| 그 외 작업 | 진행 중인 `epic/vX.Y.Z` | `feature/LUT-###` | `epic/vX.Y.Z` 에 머지 |
| 릴리스 | — | `epic/vX.Y.Z` | `main` 에 머지 → 운영 배포 |

- 새 릴리스는 `main` 에서 `epic/vX.Y.Z` 를 분기하고, 첫 커밋으로 버전을 맞춘다(`chore: [LUT-에픽] vX.Y.Z 버전 정렬`).
- 핫픽스를 epic 에도 머지하는 이유: 빠뜨리면 다음 릴리스(epic → `main`)에서 그 수정이 사라지거나 충돌한다.
- 이 레포: `develop`·`epic/**` push → 개발 서버 배포(`gradle-dev.yml`), `main` push → 운영 롤링 배포(`gradle-prod.yml`). 운영 배포가 필요 없는 `main` 커밋(문서 등)은 메시지에 `[skip ci]`.
  platform 을 함께 바꿨으면 platform 의 같은 epic 을 먼저 push 한다(`X.Y.Z-SNAPSHOT` 발행 → 이 레포 dev 빌드가 받는다).
  platform 핫픽스는 `X.Y.Z.N`(네 번째 자리)으로 발행된다 — 이 레포 핫픽스 브랜치에서 `gradle.properties` 의
  `lutPlatformReleaseVersion=X.Y.Z.N` 으로 받는다(운영 빌드가 그 정식 버전을 찾는다). epic 에 머지할 때는 epic 값을 유지한다.

## 작업 완료 시 규칙

- 작업이 끝나면 반드시 프로젝트별 커밋 메시지를 생성 (커밋은 직접 실행)
- 커밋 메시지: `type: 설명` (feat/fix/refactor/docs/test/chore), JIRA 티켓 번호 포함 시 `[QA-123]` 형식, 50자 이내, "with claude" 없음
- 한글로 커밋 메시지 작성
- 새로 작성된 코드에 대한 테스트 코드 병행 작성 필수
- 필요시 CLAUDE.md, README.md 업데이트
- 문서(CLAUDE.md·README·docs)의 Jira 번호는 **배경(사고·함정·결정·예전 동작)을 설명할 때만** 단다. 기능·화면·필드를 설명하는 문장에는 달지 않는다 — 어느 티켓에서 바뀌었는지는 커밋 메시지 `[LUT-###]` 와 `git log --grep` 으로 찾는다 (2026-12-10).

## 배포 순서 · API 하위호환 (앱 스토어 버전 정합) — 필수

설계 결정: `docs/adr/ADR-014`.

RN 앱은 스토어 심사·단계적 배포를 거치므로 **구버전 앱이 새 백엔드와 몇 주 공존**한다. 심사에 올라간 앱 버전과 백엔드 API 가 어긋나면 되돌릴 방법이
없다(앱은 즉시 롤백 불가). 그래서:

1. **배포 순서는 항상 백엔드(product/admin) → 웹 → RN 심사 제출.** 앱이 의존하는 API 변경은 앱이 심사에 올라가기 전에 운영에 먼저 나가 있어야 한다.
   SQL 은 그보다 앞서(JPA validate), platform 은 그보다 앞서(SNAPSHOT publish).
2. **백엔드는 항상 하위호환을 유지한다** — 새 앱이 올라가도, 아직 업데이트 안 한 구앱이 남아 있어도 이슈가 없어야 한다.
   - 응답 필드·enum 값은 **추가만** 한다. 삭제·이름 변경·의미 변경 금지. 새 필드는 구앱이 무시해도 되게 optional 로.
   - 요청 필드는 구앱이 보내던 형식을 계속 받는다. 새 필드는 optional + 기본값. 필수화는 `app_version.min_version` 강제 업데이트가 끝난 뒤에만.
   - 엔드포인트 제거·경로 변경은 하지 않는다. 대체 API 를 추가하고 구 API 는 유지(필요하면 내부에서 새 로직으로 위임).
   - 공개 enum 에 값을 추가할 때는 구앱 파서가 모르는 값을 받아도 죽지 않는지(프론트 폴백) 함께 확인한다.
   - 예외는 `/api/internal/**`(admin-service 와 같은 트레인으로 배포) — 그래도 같은 릴리스에서 양쪽을 함께 바꾼다.
3. 호환을 깨는 변경이 불가피하면 **새 버전 API 를 추가**하고 구버전은 `min_version` 상향으로 구앱이 사라진 뒤 제거한다. 변경 PR·티켓에 "구앱 영향 없음" 근거를 적는다.

## Internationalization (i18n)

### 타임존

- JVM `TimeZone.setDefault(UTC)`, Hibernate `hibernate.jdbc.time_zone: UTC`, Jackson UTC, JDBC URL `TimeZone=UTC`
- 스케줄러는 `@Scheduled(cron = "...", zone = "Asia/Seoul")`로 비즈니스 시간대 명시

### 메시지 번역 (MessageSource)

`app/src/main/resources/i18n/` 하위에 `errors_{ko,en,ja,ar,zh}.properties`, `notifications_{ko,en,ja,ar,zh}.properties`,
`messages_{ko,en,ja,ar,zh}.properties`(zh = 중국어 간체). `MessageConfig`가 `ReloadableResourceBundleMessageSource` Bean 등록 (UTF-8,
`useCodeAsDefaultMessage=true`). `LocaleInterceptor`가 `Accept-Language` 헤더를 `LocaleContextHolder`로 설정(LUT-895 부터
`X-Content-Language` 도 `ContentLocaleContextHolder` 에 — 사용자 글 번역 전용, 아래 "기기·브라우저 언어" 절).

**언어별 어긋남 정리 (LUT-899, 당시 ko·en·ja·ar 4개 기준)** — 일본어를 나중에 더할 때 빠뜨린 곳들:
- **문구 번들은 언어마다 키가 같아야 한다** — 한 언어에 키가 없으면 다른 언어로 떨어지지 않고 **키 이름이 그대로** 나간다(`setFallbackToSystemLocale(false)`·기본 언어 없음). `errors_ar` 6개·`messages_ar` 1개가 빠져 있었다. app `I18nBundleKeyParityTest` 가 errors·notifications·messages 의 ko·en·ja·ar·zh 키 집합을 비교한다 — **키를 더할 때 5개 파일 모두에**. ja·ar·zh 파일은 `\uXXXX` 이스케이프(백슬래시 하나 — `I18nUnicodeEscapeTest`).
- **공통 코드 일본어**: `common_code.code_title_ja`(칸은 예전부터 있었고 값이 없었다 → meta Flyway `V1_2_0_002` 가 dev 45행 기준 id·code_name 일치 행을 채움, 운영에만 있는 코드는 비어 한국어로 나온다) + platform `CommonCodeDto.codeTitleJa`(`getLocalizedTitle` 이 ja·`ja-JP` 처리, 비면 한국어). 공통 코드 Redis 키는 `CommonCodeRedisConfig` 가 **기동마다 DB 전체로 덮어쓰므로** 배포 뒤 따로 지울 필요 없다.
- **이벤트 API `Accept-Language` 기본값**: `EventController` 가 `defaultValue = "ko"` 였다 → `SupportedLocale.extractLanguageCode`(헤더 없음·기본 언어 밖 = en, 목록이면 첫 언어)로 전역 규칙과 같게.
- **어드민 이름 검색은 5개 언어 이름을 본다**(zh 는 LUT-918): 칭호(`TitleRepository` 2개)·이벤트·상점 아이템·다이아 묶음·아이템 구매이력(`DiamondHistoryRepository` 2개) — 예전엔 ko·en 만. 검증은 app `AdminNameSearchQueryIntegrationTest`(H2). 업적·미션·미션 템플릿·카테고리·시즌·칭호/아이템 부여 이력은 원래 한국어만 보던 검색이라 그대로다.

**5번째 기본 언어 — 중국어(간체) `zh`**: 언어 코드는 `zh` 하나이고 **간체**다. 번체(`zh-TW`·`zh-HK`·`zh-MO`·`zh-Hant`)는 기본 언어가 아니다 — 지금처럼 화면은 영어, 사용자 글만 `X-Content-Language: zh-TW` 로 번체 번역.
- **간체·번체 판정은 한 곳** platform kernel `ChineseScriptUtils.isTraditional(tag)`(product 에서는 `SupportedLocale.isTraditionalChinese`) — 문자(`Hant`·`Hans`)가 지역(TW·HK·MO)보다 우선, 둘 다 없으면 간체. `extractLanguageCode` 는 `zh`·`zh-CN`·`zh-SG`·`zh-Hans` → `zh`, 번체 → 기본값 `en`. `ContentLocaleResolver`(헤더 정규화)·`Mission.localizedColumnCode`·platform `CommonCodeDto` 가 모두 이 함수를 쓴다.
- **번역 대상 코드는 `zh-CN`**: 화면 언어 `zh` 는 Google 목록(`GOOGLE_LANGUAGES`)에 없다 → `ContentLocaleResolver.resolve`(= `ContentLocaleContextHolder.targetLocale`)가 `translationTarget` 으로 `zh-CN` 을 돌려준다. 헤더로 오던 간체 독자와 번역 캐시를 함께 쓰고, 응답 `translation.target_locale`·언어 통계 기록 값도 `zh-CN`(`ui_language` 표시는 `isUiLanguageTarget`). **번역 대상에 `SupportedLocale` 코드를 직접 넘기지 말 것** — `isTranslatable("zh")` 는 false 라 오류 없이 "번역 안 됨"이 된다. 글 삭제 때 지우는 Redis 키도 `zh-CN`.
- **다국어 칸**: `*_ja` 가 있던 모든 엔티티·요청·응답 DTO 옆에 `*_zh`(JSON `title_zh`·`name_zh`·`description_zh`·`text_zh`·`code_title_zh` …). Flyway gamification `V1_2_0_003`·meta `V1_2_0_003`·mission `V1_2_0_002`·tower `V1_2_0_003` — 전부 NULL 허용, 값은 Flyway 가 아니라 SQL 레포 데이터 SQL 로 채웠다(LUT-922, dev·prod 2026-12-08 적용 — 운영에만 있는 문장은 보충 SQL `V007`~`V009`). `LocaleUtils.getLocalizedText` 5개 언어 오버로드(비면 다른 언어처럼 대표 값 = 한국어, 위젯 문장만 en → ko).
- **zh 는 어디서나 선택 값**(구 어드민·구 앱 호환): 탑 층·NPC 이름·대사처럼 ko·en·ja·ar 가 `@NotBlank` 인 요청에서도 zh 는 없어도 되고 DB 칸도 NULL 허용, 입력 폼의 "버튼·동의 문구 ko·en·ja·ar 필수" 검사(`150408`)에도 넣지 않았다. 길이 검사(`TowerNpcTextRule`)는 zh 도 본다. 임베디드 `TowerNpcLine` 은 표 세 개(`tower_npc_line`·`tower_npc_locked_line`·`tower_floor_guide_line`)에 `text_zh` 가 있다.
- `Mission.hasLocalizedText`·`hasLocalizedTitle`: 대상이 `zh`·`zh-CN` 이면 zh 칸을 본다. `zh-TW` 는 false(번체 독자에게는 번역한다).
- platform kernel: `CommonCodeDto.codeTitleZh`, 이름을 언어별로 싣는 파사드 DTO 4개(`UserTitleDto`·`UserItemDto`·`SeasonRankRewardDto`·`SeasonRewardItemDto`)·이벤트 10개에 zh 값. **예전 생성자는 남겼다**(zh = null) — 새 발행처는 zh 까지 받는 생성자를 쓴다.
- 그 밖: 문구 번들 `*_zh.properties`, 설정 언어 `preferred_locale = 'zh'`(`SupportedLocale.isSupported`), 기본 타임존 `Asia/Shanghai`, 예약 닉네임 "访客"·"訪客", 시즌 보상 표기 "第2~5名"·"综合", 어드민 이름 검색.
- `ContentLanguageDetector` 는 바꾸지 않았다 — 한자만 있는 글은 지금처럼 "모름"(한자만으로는 중국어·일본어를 가를 수 없다) → Google 감지값(`zh-CN`·`zh-TW`)으로 같은 언어 건너뛰기를 판단한다(주 언어 비교).

### 콘텐츠 번역 (Google Translation API)

설계 결정: `docs/adr/ADR-011`.

`TranslationService` — 3-tier 캐시 (Redis 7일 → DB → Google API). Feed/Guild 게시판·댓글·길드·미션 조회 시 `Accept-Language` 헤더(기본 언어 밖 기기·브라우저 언어는 `X-Content-Language`, 아래 LUT-895)로 on-demand
번역, 채팅은 묶음 번역 API(아래 LUT-894). `ContentType` enum: `FEED`, `FEED_COMMENT`, `GUILD_POST`, `GUILD_COMMENT`, `GUILD`, `MISSION`, `GUILD_CHAT`, `DM`, `TOWER_CHAT`, `FRIEND_REQUEST`, `GIFT_MESSAGE`, `GUILD_INVITATION`, `USER_BIO`, `TOWER_NPC_ENTRY`(이름을 바꾸면 쌓인 캐시를 못 찾는다 — 추가만). 설정: `google.translation.enabled`.

**원문 언어 판정·같은 언어 건너뛰기**: 피드(제목+설명)·피드 댓글·길드 글(제목+본문)·길드 댓글에 `source_locale`(feed_db·guild_db, NULL = 모름).
엔티티 `@PrePersist`·`@PreUpdate` 가 저장·수정 때 `ContentLanguageDetector` 로 판정한다 — **라이브러리 없이 문자 종류(유니코드 스크립트)로**: 한글 → `ko`,
가나(한자+가나 중 10% 이상) → `ja`, 아랍 문자 → `ar`(페르시아·우르두 전용 글자가 섞이면 모름). 라틴 문자만·한자만·동률·글자 2개(`MIN_LETTERS`) 미만은 NULL —
**라틴을 `en` 으로 단정하지 않는다**(스페인어 등을 영어로 잘못 보면 영어 독자 번역을 건너뛴다). 삭제된 피드 댓글은 내용이 안내 문구로 바뀌므로 다시 판정하지 않는다.
번역 판단은 모든 독자(영어 포함 — 예전엔 `FeedQueryService` 가 `en` 독자를 건너뛰었다)에게 같다:

| 원문 언어 | 처리 |
|---|---|
| 앎 + 읽는 사람 언어와 같음 | 캐시·Google 모두 안 봄 → "번역 안 됨"(실제 원문 언어) |
| 앎 + 다름 | 캐시 → Google |
| 모름 | ① 그 글의 같은 원문 해시 행이 `content_translation` 에 감지값(`source_locale`)을 갖고 있으면 그것으로 판단 ② 없으면 Google → 응답 `detectedSourceLanguage` 를 `content_translation.source_locale` 에 저장(지역 표기 `zh-TW` 그대로, 기본 언어 밖 언어도). 조회 경로라 피드·길드 표에는 쓰지 않는다 |

Google 이 읽는 사람 언어로 감지하면 결과 글자가 조금 달라도 "번역 안 됨". 응답 `translation.source_locale` 은 실제 원문 언어(모르면 없음), 언어 비교는 주 언어(`ko-KR` → `ko`)로.

**번역 대상은 "글자 2개 이상"** (LUT-893, `ContentLanguageDetector.hasEnoughLetters` — 원문 언어 판정과 같은 기준): 글자 = 유니코드 letter(코드포인트 기준, 한글 호환 자모 `ㅋㅋ` 도 letter → `ko`), 이모지·숫자·기호·공백만 있는 글은 번역·판정하지 않는다. 예전엔 **본문 길이 10자 이상**만이라 dev 살아 있는 피드 댓글의 85%·피드의 72%(설명이 없거나 짧음 — 제목이 길어도 안 됐다)가 번역되지 않았고, 짧은 한국어 댓글은 원문 언어를 몰라 한국어 독자에게도 Google 을 불렀다.
제목이 있는 글(피드·길드 글)은 제목 **또는** 본문 하나라도 기준을 넘으면 번역한다 — 본문이 넘으면 지금처럼(제목은 비어 있지 않으면 함께), **본문은 미달이고 제목만 넘으면 제목만 번역**하고 응답 `translation` 은 `is_translated: true`·`title` = 번역문·`content` = **원문 본문 그대로**(없으면 없음 — 웹은 `is_translated` 면 `content` 를 본문으로 쓴다). 이때 원문 언어 감지는 제목에서 가져온다(번역 캐시의 `title` 행 감지값 → Google 의 제목 감지값).
`content_translation` 은 (글, 필드, 대상 언어)당 1행(유니크 `uk_content_translation_target`, meta `V1_2_0_001` — 예전 유니크는 `source_locale` 을 포함했다), LUT-892 이전 행의 `source_locale`(늘 `en`)은 마이그레이션이 NULL 로 돌렸다.
Redis 키는 `translation:v2:{type}:{id}:{field}:{target}` 이고 값이 `원문해시|원문언어|번역문` — 원문 해시가 다르면(글이 고쳐짐) 미스다(옛 `translation:` 키는 번역문만 담아 수정 뒤 7일간 옛 번역을 돌려줬다, TTL 로 사라진다).
**기존 글 백필**: 배포 뒤 내부 API `POST /api/internal/feeds/source-locale/backfill`·`POST /api/internal/guilds/source-locale/backfill` 를 한 번 부른다(빈 행만 ID 순 500건씩, 일괄 UPDATE 라 `modified_at` 그대로, 여러 번 돌려도 같다 — `docs/INTERNAL_API.md`). JPQL·콜백은 app `SourceLocaleIntegrationTest`(H2).

**번역 대상 확대 — 길드·미션·채팅**:

- **길드** (`guildservice/application/GuildTranslator`): `GuildResponse.translation`(NON_NULL, 피드와 같은 모양) — `title` = 길드 이름, `content` = 소개. 이름은 "새벽 러닝 크루" 처럼 뜻 있는 이름이 대부분이라 함께 번역한다(화면이 번역된 이름을 쓸지는 웹이 정한다). 채우는 곳: `GuildQueryService` 의 상세·공개 목록·랭킹·검색·카테고리별 공개 길드·내 길드(길드 홈 나의 길드 포함)·추천 길드 → `GET /guilds/{id}`·`/public`·`/ranking`·`/search`·`/my`, BFF 길드 상세·길드 홈·홈. **내가 마스터인 길드는 원문**(`is_translated: false`). 생성·수정·이미지 응답, MVP·시즌 길드 카드(이름만)에는 없다. **초대 링크 미리보기 `GET /api/v1/guild-invite-links/{code}` 의 `guild.translation`**(이름·소개, 길드 상세와 같은 캐시 행 — 비로그인도 `Accept-Language`·`X-Content-Language` 로 번역한다. 가입 입구라 번역이 실패하면 필드 없이 원문으로 응답한다). **공개 프로필 `GET /api/v1/mypage/profile/{userId}` 의 `guilds[].translation`**(LUT-945 — 이름만, 같은 캐시 행, 내 프로필의 내가 마스터인 길드는 원문). **받은 길드 초대 `GET /api/v1/users/me/guild-invitations` 의 `guild_translation`**(이름만, 같은 캐시 행 — `GuildInvitationService` 가 `GuildTranslator.translateNames` 를 부른다. 같은 응답의 `translation` 은 초대 **메시지** 번역이라 필드를 따로 뒀다. 번역이 실패하면 필드 없이 원문으로 응답한다). BFF 길드 상세(`GET /bff/guild/{id}`)가 예전엔 Accept-Language 를 받지 않아 게시글이 기본 언어(영어)로 번역됐다 — 이제 길드 상세·게시글 목록에 넘긴다(카테고리명도 현지화된다).
- **미션** (`missionservice/application/MissionTranslator`): `MissionResponse.translation`(NON_NULL) — 제목·설명(대표 컬럼). **다른 사람이 만든 미션이 보이는 곳만**: `GET /missions/{id}`(상세 — `@CurrentUser(required = false)` 를 받아 3인자 `getMission(id, locale, viewerId)`, 2인자는 번역 없음), `/missions/guild/{guildId}`(길드 미션 목록), `/missions/user/{userId}`(다른 유저 — 본인 조회는 원문). 원문으로 두는 미션: 내가 만든 미션, 어드민이 읽는 사람 언어의 제목·설명(`title_en` 등)을 채운 미션(`Mission.hasLocalizedText` — 응답 title 이 이미 그 언어). 공개 미션(`/missions/public`, 웹 미사용)·통합 검색에는 없다. 캘린더는 아래 LUT-914, 나의 미션·오늘의 미션 BFF 는 아래 LUT-915. **탑 presence 의 미션명**은 방 전체에 한 번 브로드캐스트되는 값이라 그 값 자체는 번역하지 않고, 받는 쪽이 자기 언어의 이름을 따로 조회한다(아래 "탑 '미션 중' 카드").
  - **탑 '미션 중' 카드의 미션 이름** (`towerservice/application/TowerMissionTranslationService`): `GET /api/v1/tower/instances/{instanceId}/mission-translations?occupant_ids=1,2,3[&visitor_key]` → `value.items[{occupant_id, translation{title, source_locale, target_locale, is_translated}}]`(요청한 순서, `content` 없음). 스냅샷·`ENTER`·`USER_STATE` 의 `mission.title` 은 그대로 두고(모양 변화 없음), 웹이 화면에 보이는 점유자만 모아 부른다 — 채팅 묶음 번역과 같은 방식.
    예전엔 조회할 길이 없어 다른 언어 화면에도 원문 이름이 보였다(LUT-1006). 5개 언어 이름을 함께 브로드캐스트하지 않은 까닭: 기기 언어가 5개 밖인 독자(`X-Content-Language`)를 못 덮고, "내가 만든 미션은 원문" 같은 규칙이 읽는 사람마다 다르며, 아무도 안 읽는 언어까지 미션 시작마다 번역하게 된다. 스냅샷에 넣지 않은 까닭: 첫 번역은 Google 호출이라 방 입장이 그만큼 늦어진다.
    - 권한은 스냅샷과 같다(그 방 점유자만, 방문객은 `visitor_key` — 아니면 403 `150205`). 비로그인 허용 GET(`SecurityConfigPublicEndpointTest`). `occupant_ids` 는 쉼표로 구분한 숫자 1~50개 — 비었거나 숫자가 아니거나 넘치면 400 `150211`(`value.max_occupant_ids`). 스프링의 값 변환 오류는 플랫폼이 500 으로 내므로 **문자열로 받아 서비스가 직접 읽는다**. 빈도 제한 없음(요청당 50개 상한).
    - **요청한 사람 자신의 점유자도 돌려준다**(요청한 `occupant_ids` 에 들어 있을 때): 기준은 다른 화면(프로필·랭킹·미션 시작 시트)과 같다 — **내가 직접 쓴 미션은 원문(`is_translated: false`), 남이 만든 미션은 번역 이름, 언어별 제목이 있는 미션은 그 제목**. 판정은 누구의 카드인가가 아니라 어떤 미션인가이고 미션 서비스가 읽는 사람으로 한다(그래서 다른 사람이 내가 직접 쓴 미션을 수행 중이면 그 카드도 나에게는 원문). 예전엔 "내 미션은 원문"이라며 내 점유자를 통째로 뺐다 — 내가 길드 마스터의 길드 미션이나 어드민이 언어별 제목을 넣은 미션북·추천·시스템 미션을 수행 중이면 같은 미션이 미션 시작 시트에서는 그 언어 이름으로, 내 카드에서는 원문으로 보였다(LUT-1021). 방문객은 미션을 수행할 수 없어(늘 휴식 중) 자기 점유자를 넣어도 빠진다. 실제 번역 규칙까지 이은 테스트는 `TowerOwnMissionCardTranslationTest`.
    - ⚠ **미션북에서 가져온 미션·추천 미션은 만든 사람(`creator_id`)이 가져온 사람이다** — 글은 어드민이 언어별로 썼지만 "만든 사람이면 원문" 판정에는 내 미션으로 걸린다. 그래서 대표 제목 번역(`translateRepresentativeTitles`)의 **그 언어 제목 규칙은 만든 사람을 가리지 않는다**(다른 화면의 `Mission.getLocalizedTitle` 과 같다). 만든 사람이면 건너뛰게 두면 미션북 미션을 수행 중인 사람은 자기 카드만 한국어 대표 제목으로 남는다(같은 방의 다른 사람에게는 그 언어 제목으로 보이는데). 사용자가 직접 쓴 미션에는 언어별 제목이 없어(생성·수정 요청에 그 칸이 없다) 이 규칙에 걸리지 않는다. 읽는 사람 언어의 제목이 없는 내 미션(일본어 제목 없는 미션북 미션을 일본어로 읽음·기본 언어 밖 기기 언어)은 원문이다 — 내 미션은 Google 로 번역하지 않는다.
    - **항목이 빠지는 경우**(오류 아님 — 화면은 원문, 내 점유자도 같은 기준): 그 방에 없는 ID · 미션 중이 아니거나 비공개 미션(이름 없음) · 미션 ID 를 모르는 presence(아래 `missionId`) · **수행 중에 이름이 바뀐 미션**(presence 의 제목 ≠ 지금 제목 — 번역은 지금 제목으로 만든 다른 글) · 없는 미션. 번역이 실패하면 빈 `items` 로 200. `is_translated: false`(읽는 사람이 직접 쓴 미션·원문이 이미 읽는 사람 언어)는 그대로 실린다.
    - 번역은 global 인터페이스 `MissionTitleTranslationSource.translateShownTitles(키 → (미션 ID, 보여 준 제목), viewerId, acceptLanguage)`(mission `MissionTitleTranslationService` → `MissionTranslator.translateRepresentativeTitles`)가 한다 — 탑은 미션 저장소를 직접 보지 않는다. `translateTitles`(프로필·랭킹·캘린더)와 다른 점 둘: ① 보여 준 제목이 지금 제목과 같은 항목만(미션이 아니라 항목마다 — 같은 미션을 이름 바꾸기 전후에 시작한 두 사람이 한 방에 있을 수 있다) ② **어드민이 읽는 사람 언어의 제목을 채운 미션(미션북·시스템 미션의 `title_en` 등)은 "원문"이 아니라 그 제목을 돌려준다**(`is_translated: true`, Google 호출 없음). 프로필·랭킹은 서버가 응답 제목을 그 언어로 바꿔 내리므로 원문으로 두지만, 탑 카드는 대표 제목(한국어)이 방 전체에 나가 있다 — 원문으로 두면 그런 미션은 영어 화면에서도 한국어로 남는다. **대표 제목을 그대로 보여 주는 새 화면은 `translateTitles` 가 아니라 이 메서드를 쓸 것.**
    - 제목형 번역이라 채팅 번역 스위치(`app.translation.messages.enabled`)를 따르지 않는다. 트랜잭션을 걸지 않고(Google 호출 동안 탑 DB 연결을 붙들지 않는다) 다른 스레드로 넘기지 않는다(`ContentLocaleContextHolder` 는 요청 스레드에 묶여 있다).
  - **프로필·랭킹의 진행 중 미션 이름** (LUT-946): 공개 프로필 `in_progress_mission.translation`·랭킹(실시간·레벨 목록) `content[].in_progress_mission.translation`(`title` 만, NON_NULL) — 캘린더 블록과 같은 규칙(`MissionTranslator.translateTitles`). 보는 사람에게 **보이는 미션만**, 랭킹은 페이지 한 번에. 프로필(user)·랭킹(gamification)은 미션 저장소를 직접 보지 않고 global 인터페이스 `translation/mission/MissionTitleTranslationSource`(mission `MissionTitleTranslationService` 구현)를 부른다. 카테고리 이름은 원래 서버가 요청 언어로 바꿔 내린다. 실패하면 원문.
  - **캘린더 블록의 미션 이름** (LUT-914, `MissionTranslator.translateTitles` — **제목만**: 설명은 Google 에 보내지 않고, 번역 캐시의 제목 행은 위 번역과 함께 쓴다): `GET /missions/executions/weekly/{userId}`(다른 사람 프로필 주간 캘린더)·`GET /missions/executions/monthly`(내 캘린더)의 `daily_missions[날짜][].translation{title, source_locale, target_locale, is_translated}`(NON_NULL, `content` 없음 — 화면은 토글 없이 이름만 바꾼다). 주간은 **보이는 미션이고 보는 사람이 프로필 주인이 아닐 때만**(본인 프로필·`is_visible=false` 미션에는 필드가 없다), 월별은 **내가 만들지 않은 미션에만**(길드 마스터가 만든 길드 미션이 내 캘린더에 섞인다). 원문으로 두는 판단은 `Mission.hasLocalizedTitle`(어드민이 그 언어 **제목**을 채웠는가 — 설명만 채운 미션은 제목이 대표 컬럼이라 번역한다)와 "읽는 사람이 만든 미션". 고정 미션의 인스턴스 제목(완료 때 스냅샷)이 지금 제목과 다르면(완료 뒤 이름을 바꿈) 번역을 싣지 않는다 — 번역은 지금 제목으로 만든 다른 글이다. 번역이 실패해도 캘린더는 원문으로 응답한다(`MissionExecutionQueryService.applyTitleTranslations`).
  - **나의 미션의 길드 미션·길드 이름** (LUT-915): `GET /api/v1/bff/mission/today` — `my_missions[].translation`(제목·설명, **내가 만들지 않은 미션에만**: 길드 마스터가 만든 길드 미션 등. 내가 만든 미션에는 필드가 없다 — `MissionService.getMyMissions` 라 `GET /missions/my` 에도 붙는다) · `today_executions[]`·`completed_pinned_instances[]` 의 `translation`(제목만, 같은 규칙 — `GET /missions/executions/today` 에도 붙는다)·`guild_id`(길드 미션만, 문자열). **길드 이름**은 BFF 가 `guild_translation{title, source_locale, target_locale, is_translated}` 으로 세 목록 모두에 싣는다 — `GuildQueryService.translateGuildNames` → `GuildTranslator.translateNames`(이름만, 소개는 Google 에 보내지 않고 길드 번역 캐시의 제목 행을 함께 쓴다, 내가 마스터인 길드는 원문). 미션의 `guild_name` 은 **미션을 만들 때의 길드 이름**(길드 이름을 바꿔도 따라가지 않는다)이라, 지금 길드 이름과 다르면 `guild_translation` 을 싣지 않는다. 길드 미션이 없으면 길드 서비스를 부르지 않고, 번역이 실패해도 오늘의 미션은 원문으로 응답한다. `BffMissionService` 도 `bffExecutor` 를 `ContentLocaleContextHolder.propagating` 으로 감쌌다(안 감싸면 기본 언어 밖 독자에게 Accept-Language 로 번역된다).
- 원문 언어는 LUT-892 와 같은 방식: `guild.source_locale`(이름+소개)·`mission.source_locale`(제목+설명) 컬럼 + 엔티티 `@PrePersist`·`@PreUpdate`(Flyway guild `V1_2_0_002`·mission `V1_2_0_001`). **배포 뒤 백필**: `POST /api/internal/guilds/source-locale/backfill`(응답에 `guilds` 추가)·`POST /api/internal/missions/source-locale/backfill`(새 경로).
- **채팅 묶음 번역** `POST /api/v1/translations`(`bffservice/api/BffTranslationController` → `BffMessageTranslationService`) — 요청 `{type: GUILD_CHAT|DM|TOWER_CHAT, scope_id, ids[문자열 1~50], visitor_key?}`, 응답 `value.items[{id, translation{content, source_locale, target_locale, is_translated}}]`(요청한 ID 순서, 그 방에 없거나 삭제됐거나 이력에서 사라진 메시지는 그 항목만 빠진다). `scope_id` = 길드 ID·대화방 ID·탑 인스턴스 ID. **실시간 전송 경로(WebSocket·Redis 릴레이·`TowerChatService.send`)는 바꾸지 않는다** — 보낼 때 번역하면 전송이 Google 호출만큼 늦어진다. 웹이 화면에 보이는 메시지만 모아 부른다(길드 채팅·DM·탑 채팅 모두 같다 — 자동 번역을 끈 사용자는 "번역 보기" 를 누른 메시지만. 서버는 구분하지 않는다).
  - 메시지·권한은 종류별 `MessageTranslationSource`(global `translation/message` 인터페이스, chat·tower 서비스가 구현 — 묶음 API 가 다른 서비스 저장소를 직접 보지 않는다): 길드 채팅 = 로그인한 그 길드 활성 멤버, 사람 메시지(TEXT·IMAGE)만, 삭제·시스템 메시지·차단한 유저 제외(`GuildChatTranslationSource`) / DM = 로그인한 대화 당사자 + 그 대화의 길드 활성 멤버(없는 대화방도 403, `DirectMessageTranslationSource`) / 탑 채팅 = 그 방 점유자(로그인 유저 또는 방문객 `visitor_key`), `TowerChatService.history` 와 같은 경로라 최근 50건·차단 유저 제외(`TowerChatTranslationSource`).
  - **탑 채팅은 금칙어를 가린 처리된 문장(이력·브로드캐스트와 같은 값)을 번역한다** — 원문 로그 `tower_chat_log` 의 원문을 번역하면 가린 욕설이 번역문으로 새어 나간다. 탑 메시지 ID 는 UUID 문자열이라 번역 캐시 `content_id`(BIGINT)에는 **ID 의 SHA-256 앞 8바이트(양수 63비트)** 를 쓴다(`TowerChatTranslationSource.cacheIdOf`). 두 메시지가 같은 값이 돼도 캐시는 원문 해시가 같을 때만 쓰이므로 다른 글의 번역이 나가지 않는다(서로의 캐시 행을 덮어 캐시가 한 번 빗나갈 뿐).
  - 채팅은 원문 언어를 표에 저장하지 않고 **요청 때 `ContentLanguageDetector.detect` 로 판정**한다(같은 순수 함수라 결과가 같고, 큰 채팅 표에 컬럼·백필을 더하지 않는다). 같은 언어 건너뛰기·글자 2개 기준·캐시 3단계는 피드와 같다.
  - 거절(`BffTranslationExceptionHandler`, 이 컨트롤러 한정 HIGHEST_PRECEDENCE): 형식 오류·ids 50개 초과·모르는 종류 400 `000201` · 비로그인으로 길드 채팅·DM 401 `000202` · 권한 없음 403 `000203`(`MessageTranslationException`). 경로는 POST permitAll(탑 방문객) — `SecurityConfigPublicEndpointTest` 등록. 로그인 유저는 `@PerUserRateLimit` 1분 60회(넘으면 429), **방문객은 빈도 제한 없음**(요청당 50개 상한만).
  - **운영 스위치 `app.translation.messages.enabled`(기본 true, 이 레포 `application-prod.yml` 에서 false — 운영은 config-repository 값 `true` 가 덮어 2026-12-22 부터 켜져 있다)**: 채팅·DM 내용이 Google 로 나가므로 개인정보 처리방침의 번역 위탁 항목을 확인하기 전에는 운영에서 끄기로 하고 만든 스위치다. 꺼져 있으면 권한·메시지 확인은 그대로 하고 모든 항목을 `is_translated: false` 로 돌려준다(Google 호출 없음) — **오류 없이 200 이라 화면에서는 "번역이 안 된다"로만 보인다**(LUT-1004: 운영에서 채팅 번역이 안 된다는 신고의 원인이 꺼져 있던 이 스위치였다). 켜고 끄는 곳은 config-repository `product-service-prod.yml` 의 `app.translation.messages.enabled`(원격 설정이 로컬 yml 보다 우선)이고, 바꾼 뒤 product 를 재기동해야 반영된다. 운영 값이 실제로 켜졌는지는 같은 스위치를 따르는 비로그인 API(`GET /api/v1/tower/npcs/{npcId}/entries/random`, `Accept-Language: en`)의 `entries[].translation` 유무로 볼 수 있다.
  - **짧은 사용자 메시지 번역** (`translation/message/UserMessageTranslator`): 받은 친구 요청 메시지(`ContentType.FRIEND_REQUEST`, 캐시 ID = `friendship.id`) 같은 목록 속 짧은 글을 묶어 번역한다 —
    원문 언어는 요청 때 `ContentLanguageDetector.detect`, 대상 언어는 `ContentLocaleContextHolder.targetLocale`, 빈 메시지는 빼고, 실패하면 빈 결과(목록은 원문). **위 스위치를 같이 따른다**(꺼져 있으면 Google 을 부르지 않고 `translation` 필드 없음) —
    스위치 하나로 채팅·DM·탑 채팅과 함께 켜고 끈다. 받은 요청 목록 `GET /api/v1/friends/requests/received` 의 `translation`(NON_NULL, 보낸 요청 목록은 원문), 받은 선물 `GET /api/v1/shop/gifts/received/unopened` 의 `translation`(`GIFT_MESSAGE` 캐시 ID = `shop_gift.id` — 저장된 메시지가 이미 금칙어를 가린 문장이라 그대로 번역), 받은 길드 초대 `GET /api/v1/users/me/guild-invitations` 의 `translation`(`GUILD_INVITATION` 캐시 ID = `guild_invitation.id`, 길드가 보낸 초대 목록은 원문), 다른 사람 공개 프로필 `GET /api/v1/mypage/profile/{userId}` 의 `translation`(LUT-937 자기소개, 본인 프로필은 원문 — `USER_BIO` 캐시 ID 는 유저 ID 의 `TranslationCacheIds.ofString`(탑 채팅과 같은 SHA-256 앞 8바이트), 자기소개 수정·탈퇴 때 무효화, 정리는 자기소개 있는 활성 유저 ID 를 모두 해시해 비교), 탑 NPC 공개 글 `GET /api/v1/tower/npcs/{npcId}/entries/random` 의 `entries[].translation`(방문객 포함 — 노출 수를 올리는 조회 트랜잭션이 끝난 뒤 `TowerNpcEntryTranslator` 가 목록을 한 번에 번역).
  - **알림 문장 안의 사용자 글** (notification `NotificationTextTranslator`): `GUILD_DM` 미리보기(DM 본문 전체를 번역한 뒤 30자로 자름)·`GUILD_BULLETIN` 게시글 제목·`COMMENT_ON_MY_MISSION` 미션 이름·`GUILD_INVITE` 길드 이름·`GIFT_RECEIVED` 선물 메시지를 받는 사람 `preferred_locale`(기본 5개, `zh` → `zh-CN`)로 번역해 알림 행·푸시에 넣는다. 캐시는 화면 번역과 같은 행(제목형 = `title` 행: `GUILD`·`GUILD_POST`·`MISSION`, 메시지 = `content` 행: `DM`·`GIFT_MESSAGE`).
    메시지(DM·선물)는 **위 스위치를 따르고**(꺼져 있으면 원문), 제목형은 화면에서도 번역하는 글이라 스위치와 상관없다. 리스너가 `NotificationService.recipientLocale` 로 언어를 먼저 읽고 **알림 트랜잭션 밖에서** 번역한다(`sendLocalizedNotification` 의 인자 함수는 트랜잭션 안에서 돈다).
    `app.translation.notification.timeout-ms`(기본 2000)를 넘기거나 실패하면 원문(전용 스레드 2개). 외부 발행 알림(`INQUIRY_REPLIED`) 재현지화는 그대로.
    새 메시지 종류를 더할 때: `ContentType` 추가 + 이 번역기 + 원문을 가진 서비스의 `TranslationOriginLookup`(LUT-947 정리 — 친구 요청은 `FriendRequestTranslationOriginLookup`, 관계 행이 지워지면 다음 정리 때 번역문도 지워진다).
  - JPQL·콜백은 app `TranslationTargetIntegrationTest`(H2).

**기기·브라우저 언어로 번역 — 기본 언어 밖 언어** (`global/translation/ContentLocaleResolver`·`ContentLocaleContextHolder` — 기본 언어는 ko·en·ja·ar·zh(간체) 5개, 번체 중국어는 밖):
화면 문구는 ko·en·ja·ar·zh 5개라 그 밖 언어(스페인어·번체 중국어 등) 사용자는 화면이 영어다. 웹·앱은 **기기·브라우저 언어가 5개 밖일 때만** `X-Content-Language: <BCP-47>`
(예 `es`·`es-MX`·`zh-TW`)를 붙이고, 서버는 **사용자 글 번역 대상 언어만** 그 언어로 바꾼다 — 5개 언어 사용자는 보내지 않는다(화면 언어를 직접 고른 사람의 선택 = Accept-Language 를 지킨다). 예외: 기기가 간체 중국어인데 화면 언어 쿠키가 다른 언어로 고정돼 있으면 웹이 `zh-CN` 을 보낸다(중국어가 화면 언어가 되기 전처럼 글을 간체로 받게). 설정 > 국가에서 고른 나라의 언어가 5개 밖이고 Google 이 지원하면 웹은 기기·브라우저 언어보다 그 언어를 먼저 보낸다(쿠키 `LUT_COUNTRY_LANG`, 웹 `content-language.ts`).
화면 문구·오류 메시지·카테고리명·칭호(MessageSource·`LocaleUtils`)는 그대로 `Accept-Language`. 응답 모양은 같고 `translation.target_locale` 에 실제 대상 언어가 들어간다.

- **대상 언어는 한 곳**: 번역하는 곳(피드·피드 댓글 `FeedQueryService` 번역 헬퍼 3개, 길드 글·댓글 `GuildPostService`, `GuildTranslator`, `MissionTranslator`, 채팅 묶음 `BffMessageTranslationService`, 짧은 메시지 `UserMessageTranslator`)은
  `ContentLocaleContextHolder.targetLocale(acceptLanguage)` 로 정한다 = 유효한 헤더 값, 없거나 무효면 `SupportedLocale.extractLanguageCode(acceptLanguage)`.
  `FeedQueryService` 안의 `uiLocale` 은 화면 언어(칭호·카테고리명)라 번역에 직접 넘기지 말 것. 새로 번역을 붙이는 곳도 이 함수를 쓴다.
- **값은 스레드에 묶인다**(ThreadLocal, `LocaleInterceptor` 가 요청 처음에 담고 `afterCompletion` 에 비운다 — `LocaleContextHolder` 와 같은 방식). 조회를 실행기로 나누는 BFF 는
  `bffExecutor` 를 `ContentLocaleContextHolder.propagating(...)` 으로 감싼다(`BffHomeService`·`BffGuildService`·`BffMissionService`(LUT-915) — 맡길 때의 값을 작업 스레드에 옮기고 끝나면 되돌림).
  **다른 스레드에서 번역하는 코드를 새로 만들면 실행기를 감쌀 것** — 안 감싸면 오류 없이 Accept-Language 로 번역된다(조용한 회귀).
- **정규화** (`ContentLocaleResolver.normalize`): 형식 `^[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8}){0,2}$`(밑줄 → 하이픈, 35자 이하), 주 언어만 소문자(`es-MX` → `es`, `pt-BR` → `pt`),
  중국어만 번체·간체 유지(`Hant`·TW·HK·MO → `zh-TW`, `zh`·`Hans`·CN·SG → `zh-CN`, 문자가 지역보다 우선), 옛 코드 `iw`→`he`·`in`→`id`·`ji`→`yi`·`jw`→`jv`·`fil`→`tl`·`nb`/`nn`→`no`.
  **Google 지원 목록은 정적**(`GOOGLE_LANGUAGES`, 2022년까지 지원된 133개 − 메이테이어 = 132개 — 2024년 추가분은 넣지 않았다). 목록 밖·형식 오류 = 무효 → Accept-Language 로 번역(티켓 "Google 이 지원하지 않으면 지금처럼").
  목록 안인데 Google 이 400 을 주면 `TranslationService` 가 그 요청을 "번역 안 됨"으로 둔다(오류 없음, error 로그). `TranslationService` 의 대상 언어 검사도 이 목록(`isTranslatable`)이다.
- 원문 언어 비교·같은 언어 건너뛰기는 그대로 **주 언어**로 — `zh-CN` 글을 `zh-TW` 독자는 번역하지 않는다. 캐시(Redis 키·`content_translation` 행)는 대상 언어별이라 그대로,
  글을 지우거나 고치면 그 글의 DB 행에 있는 대상 언어의 Redis 키까지 지운다(아래 LUT-947).
- `Mission.hasLocalizedText` 는 기본 언어 밖 언어에 false — 예전엔 `extractLanguageCode` 가 `es` 를 `en` 으로 바꿔 title_en 이 있는 미션을 스페인어 독자에게 번역하지 않았다.
- 비용: 대상 언어가 늘수록 (글 × 언어) 캐시 미스가 는다(티켓 추정 — 10개 언어여도 월 약 32만 자, 무료 한도 50만 자 안).

**원문을 지우거나 고치면 번역문도 지운다** (LUT-947 — 예전엔 지우는 메서드만 있고 부르는 곳이 없어 번역문이 영원히 남았다. 개인정보 처리방침(LUT-943)이 "원문 글과 함께 파기" 라고 적는 전제):

- **바로 지우기**: 원문을 지우거나 고치는 곳이 `TranslationInvalidatedEvent(contentType, ids)`(global `translation/event`)를 내면 `TranslationInvalidationListener`(AFTER_COMMIT + `fallbackExecution`)가
  원문 트랜잭션 커밋 뒤 `TranslationService.deleteTranslationCaches`(meta, **REQUIRES_NEW** — 커밋 뒤라 새 트랜잭션, 500개씩, DB 행 + Redis 키)로 지운다. 롤백되면 남는다. 삭제가 실패해도 원문 쪽은 그대로(error 로그).
  내는 곳: 피드 삭제 4곳(`deleteFeed`·`deleteFeedById`·`deleteFeedByExecutionId`·`deleteFeedByAdmin` — 피드를 지우면 DB 가 댓글도 지우므로(`ON DELETE CASCADE`) **지우기 전에** `findIdsByFeedId` 로 댓글 ID 도 넘긴다)·피드 설명 수정 2곳·피드 댓글 수정/삭제/어드민 삭제,
  길드 글·댓글 수정/삭제(사용자·어드민 소프트/영구), 길드 이름·소개 수정(값이 바뀔 때만)·해체(`dissolveGuild`·마지막 마스터 탈퇴), 미션 제목·설명 수정(바뀔 때만, 사용자·어드민)·삭제, 길드 채팅·DM 삭제.
  **원문을 지우거나 고치는 곳을 새로 만들면 이 이벤트를 낼 것.** 새 번역 대상(`ContentType` 추가)도 같다.
- **원문 없는 번역문 정리** (`translation/origin/TranslationOrphanCleanupService`, 스케줄러 매일 04:30 KST·ShedLock, `app.translation.orphan-cleanup.enabled` 기본 true·test false):
  번역문이 있는 글 ID 를 종류별로 500개씩 훑어(`findContentIdsAfter` 커서), 원문을 가진 서비스의 `TranslationOriginLookup`(구현 9개 — 탑 채팅 밖 모든 `ContentType`, 정리가 다른 서비스 저장소를 직접 보지 않는다)이
  "있다" 고 답하지 않은 글의 번역문을 지운다. 지운 것으로 보는 것: 행 없음(피드·DB 연쇄 삭제 댓글·친구 요청·길드 초대·NPC 글), `is_deleted`(댓글·길드 글·길드 댓글·미션·채팅·DM), 비활성 길드(해체), 자기소개가 비었거나 탈퇴한 유저(자기소개). 선물 행은 회수·탈퇴 뒤에도 남아 번역문도 남는다. 확인이 실패한 종류는 건너뛴다(지우지 않는다).
  미션 삭제 때 피드 일괄 삭제(`deleteFeedsByMissionId`·`ByReferenceId`)처럼 지운 ID 를 모르는 경로는 이 정리가 맡는다. **탑 채팅**은 원문이 Redis 최근 50건뿐이라 확인할 수 없어 만든 지 7일 지난 번역문을 지운다(Redis 사본도 7일 TTL).
  배포 뒤 첫 실행이 이미 쌓인 번역문을 정리한다(따로 부르는 내부 API 없음). 새 번역 대상을 더하면 `TranslationOriginLookup` 구현도 더할 것(없으면 정리에서 빠진다).
- 탈퇴는 글을 지우지 않는다(익명화) — 번역문도 원문을 따라 남는다. JPQL·커밋 뒤 실행은 app `TranslationOrphanCleanupIntegrationTest`(H2).

### 유저 언어 설정

`Users.preferredLocale` (`VARCHAR(5) DEFAULT 'en'`). `PUT /api/v1/mypage/preferred-locale`로 변경. 푸시 발송 시 유저 locale 조회 후
MessageSource로 다국어 메시지 생성.

### 금칙어 (Profanity)

`ProfanityWord.locale` 컬럼으로 언어별(`ko`/`en`/`ar`/`ja`/`zh`) 관리(값 검증 없음 — 어드민이 넣는 값 그대로). Unique `(locale, word)`. 통합 검사 + locale별 검사 모두 지원.

## Event-Driven 패턴

```java
// 발행
eventPublisher.publishEvent(new YourEvent(userId, data));

// 수신
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
public void handleEvent(YourEvent event) { ...}
```

**주요 이벤트 흐름 매핑은 [`docs/EVENT_FLOWS.md`](docs/EVENT_FLOWS.md) 참조** (서비스별 발행/수신 30+ 매핑, 자동 피드 생성 축소 규칙 포함).

**AFTER_COMMIT 리스너 안에서 재발행한 이벤트의 수신자는 `fallbackExecution = true` 필수** (LUT-653): 커밋 후 콜백은 트랜잭션 동기화가 해제된 뒤라
재발행 이벤트는 "활성 트랜잭션 없음"으로 버려진다. 레벨업 → `UserLevelUpProfileSyncListener` → `UserProfileChangedEvent` → `*ProfileSnapshotEventListener` 4개가 그 경우였고
미션 댓글 `user_level` 이 레벨업 뒤에도 옛 값이었다. 단위 테스트는 publisher 를 mock 해 못 잡으니 실제 트랜잭션 통합 테스트(app `UserLevelUpSnapshotSyncIntegrationTest`)로 확인한다.

## 알림/푸시 파이프라인 (Kafka 미사용)

설계 결정: `docs/adr/ADR-012`.

도메인 이벤트 → `NotificationEventListener`(AFTER_COMMIT + `@Async`) → `NotificationService`:
① 카테고리 off면 전부 스킵 → ② DB 저장 (유저 preferredLocale로 **발송 시점 현지화**) → ③ Redis Pub/Sub
`notification:realtime` → WebSocket `/user/queue/notifications` 실시간 릴레이 → ④ `pushEnabled` && 방해금지 아님이면
**알림 행 커밋 뒤**(afterCommit) Redis Stream `stream:app-push` → `AppPushMessageConsumer` → `FcmPushService`(FCM).
스트림은 넣을 때마다 24시간보다 오래된 기록을 함께 자른다(XADD `MINID ~`, LUT-930 — product `AppPushMessageProducer`·admin `InquiryReplyPushPublisher` 둘 다. 소비해도 스트림 기록은 지워지지 않는다).
소비는 **처리 뒤 확인(XACK)** 이다(LUT-932 — 예전 auto-ack 는 배포·재시작 때 푸시를 잃었다): 일시 실패(예외)는 대기 목록에 남고 30초 워치독의 `PushStreamRecovery` 가 60초 넘게 남은 메시지를 XCLAIM 해 다시 처리한다(3번 받으면 포기, 적재 뒤 10분 지나면 보내지 않음, 다시 처리 땐 INQUIRY_REPLIED in-app 저장 생략). 형식 오류·대상 없음은 바로 확인. **소비자에서 다시 해도 소용없는 실패를 예외로 던지지 말 것** — 대기 목록에 남아 3번 반복된다. FCM 토큰별 실패는 `FcmPushService` 가 삼키므로 다시 보내지 않는다.
지표(`global/messaging/PushMetrics`·`notificationservice/messaging/config/PushStreamMetrics`): `lut_push_stream_published_total{result}`·`lut_push_consumed_total{result}`·`lut_push_fcm_sent_total`·`lut_push_fcm_failed_total{code}` + 게이지 `lut_push_stream_length`·`lut_push_stream_pending`(30초 캐시). 라벨은 고정 집합만 — 새 결과 값을 더할 때도 상수로.

- `NotificationType`은 platform kernel에 정의 (category, messageTemplate, actionUrlPattern, dedup 여부)
- 방해금지(quiet hours)는 유저 `preferred_timezone` 기준 판정, **푸시만 억제** (DB 저장은 유지)
- **알림 문장 속 마스터 데이터 이름(아이템·칭호·업적·탑 층)은 어드민에 등록된 받는 사람 언어의 이름**으로 넣는다(새로 번역하지 않는다): 이벤트가 언어별 이름을 모두 싣고(`titleName`·`titleNameEn`·…),
  `NotificationEventListener` 가 `sendLocalizedNotification` 의 인자 함수에서 `LocaleUtils.getLocalizedText` 로 고른다 — 그 언어 이름이 비어 있으면 대표 이름(한국어). 알림 목록에 저장되는 문장과 푸시가 같은 값이다.
  칭호 획득·업적 달성 알림은 예전에 한국어 이름 하나만 실어, 영어 문장 안에 한국어 이름이 들어갔다(`You acquired the '응원단' title!`). **이름이 들어가는 새 알림은 이름 하나만 넘기는 `sendNotification` 을 쓰지 말 것.**
- 카테고리 토글은 FRIEND/GUILD/SOCIAL/SYSTEM/ITEM_PUSH만(ITEM_PUSH 는 아래 "장착 아이템 푸시" 절) — MISSION/ACHIEVEMENT/INQUIRY/LEVEL/ITEM은 항상 발송 (`NotificationType` 44종, LUT-410 아이템·LUT-489 스티펜드·LUT-508 `ADMIN_PUSH`·LUT-634 `TOWER_FLOOR_UNLOCKED`·LUT-887 `GIFT_RECEIVED`·`GIFT_REVOKED`·LUT-924 `PRACTICE_SHIELD_USED`·길드 마스터 자동 승계 `GUILD_MASTER_CHANGE_NOTICE`·`GUILD_MASTER_ASSIGNED`·`GUILD_MASTER_CHANGED`·아바타 `AVATAR_PART_PURCHASED`·`AVATAR_PART_GRANTED` 포함). 타입 이름은 `notification.notification_type` 칸(VARCHAR 30) 안에 들어가야 한다 — platform `NotificationTypeTest` 가 막는다
- GUILD_DM은 수신자가 DM방 열람 중이면 이벤트 자체 미발행 (`DmPresenceService`, Redis TTL 60초)
- Consumer 재현지화는 외부 발행 타입(INQUIRY_REPLIED, admin-service 발행)만 — 내부 발행분을 재현지화하면 `{1}` 리터럴 노출
- **알림 설정 행(`notification_preference`, 유저당 하나)은 `NotificationPreferenceCreator` 가 별도 트랜잭션(`REQUIRES_NEW`)에서 만든다** — 첫 알림 때 "없으면" 만드는 행이다. 알림을 저장하는 트랜잭션 안에서 만들면, 설정 행이 없는 유저에게 알림 두 건이 동시에 만들어질 때(한 사건이 알림 둘을 내는 경우 — 레벨업 + 아바타 레벨 보상) 늦은 쪽이 유니크 제약에 걸려 그 알림이 통째로 사라진다(error 로그 `Transaction silently rolled back` 뿐). 진 쪽은 예외만 받고 다시 읽어 이어 간다. app `NotificationPreferenceCreateRaceIntegrationTest`.
- **앱 아이콘 숫자 = 알림 summary `unread_count` 한 출처**: 푸시의 iOS `aps.badge` 는 보내는 순간의 `NotificationRepository.countUnreadByUserId`
  (웹 헤더 숫자와 같은 쿼리)다. 예전의 디바이스 토큰 카운터 +1 은 읽음·삭제·인앱 알림 없는 푸시에서 어긋나 "다 읽었는데 아이콘 1" 이 남았다 — 없앴다.
  `device_token.badge_count` 는 같은 값으로 맞춰 두는 기록(`DeviceTokenResponse.badge_count` 응답 호환)일 뿐 아무도 읽지 않는다.
  - 푸시 적재는 **알림 행 커밋 뒤** — 컨슈머는 다른 스레드라 커밋 전에 적재하면 새 알림이 숫자에서 빠진다. 트랜잭션 안에서 `AppPushMessageProducer` 를 부르지 말 것(app `NotificationPushBadgeIntegrationTest` 가 막는다).
  - 알림 행 없이 나가는 푸시(테스트 푸시 `POST /device-tokens/test-push`, 토픽 푸시, `user_ids` 다중 푸시 — 뒤 둘은 지금 발행처 없음)는 숫자를 올리지 않는다(= 미읽음 수 그대로, 토픽은 badge 를 아예 안 싣는다).
  - 다시 맞추는 경로: 읽음·전체 읽음·**미읽음 알림 삭제**(단건 `DELETE /notifications/{id}` — 웹 길드 채팅 묶음 삭제도 이걸 건별로 부른다, 전체 삭제 `DELETE /notifications`(내 알림을 읽음 여부와 상관없이 모두 지우고 `value` 로 지운 개수, 미읽음이 있었을 때만 지운 뒤 다시 센 수로 맞춘다), 참조 삭제 `deleteByReference` 는 유저마다) → `DeviceTokenService.syncBadgeCount` = 카운터 + badge-only silent push(iOS, content-available 없음). 읽은·만료 알림 삭제는 수가 그대로라 생략.
    푸시는 **트랜잭션 커밋 뒤 다른 스레드**에서 나간다(`AfterCommitBadgePusher`, LUT-949 — 숫자는 보내는 순간 다시 센다, 롤백되면 안 보낸다). 예전엔 트랜잭션 안에서 FCM 을 동기로 불러 삭제·읽음 응답이 늦었고, 알림 화면에서 X 를 다시 눌러 같은 알림 삭제가 두 번 나갔다.
  - **단건 삭제는 멱등**(LUT-949): 이미 없는 알림이면 성공으로 끝낸다("알림을 찾을 수 없습니다" 오류 없음). 삭제는 지운 행 수를 돌려주는 JPQL(`deleteByIdAndUserId`)이라 같은 알림 삭제가 동시에 와도 늦은 쪽은 0 행을 지우고 성공한다. 남의 알림은 여전히 거절. 웹 알림 화면은 X 를 누르자마자 그 줄(묶음은 묶음 전체)을 숨기고 지우는 중인 알림은 다시 요청하지 않는다(실패한 것만 다시 보인다).
  - `POST /device-tokens/badge/reset` 은 이름과 달리 **0 이 아니라 미읽음 수로 맞추기** — 구 앱은 콜드 스타트에 이걸 부르고 응답 뒤 아이콘을 0 으로 지우므로, badge-only push 를 응답 `notification.badge.reset-push-delay-ms`(기본 3초) 뒤에 그 순간의 미읽음 수로 보내 숫자를 되살린다(`DeferredBadgeUpdater`). Android 는 트레이 기반이라 서버가 되살릴 수 없다.
  - 웹·새 앱은 summary `unread_count` 로 아이콘을 맞춘다(웹→앱 `badgeSync` 브릿지 — Android 유일 해제 경로).
- `Notification.is_pushed/pushed_at`은 "푸시 스트림 적재 성공" — FCM 실제 전달 여부가 아니라 "푸시가 나갔어야 하는 알림" 판별용 (LUT-301). 적재가 커밋 뒤라 커밋에 실리도록 미리 마킹하고, 커밋 뒤 적재가 실패하면 `NotificationPushMarkReverter`(REQUIRES_NEW)가 되돌린다 (LUT-891)
- **어드민 푸시 캠페인** (`notificationservice/application/AdminPushCampaign*`): 어드민이 제목·본문·이동 링크를 직접 써서
  전체(ACTIVE 유저 전원, `UserQueryFacade.findAllActiveUserIds`) 또는 일부 유저에게 보낸다. `POST /api/internal/push-campaigns`가
  `admin_push_campaign` 이력 행(PENDING)을 커밋하면 `AdminPushCampaignDispatcher`(AFTER_COMMIT + `@Async`)가 유저별로
  `createNotification(ADMIN_PUSH)`를 호출 — **표준 파이프라인을 그대로 타므로** SYSTEM 카테고리 토글·방해금지·현지화 규칙이 적용된다
  (`ADMIN_PUSH` 템플릿은 `{0}` 하나로 어드민 원문을 그대로 노출, 언어별 번역 없음). 결과는 sent/skipped(토글 off)/failed 건수와
  COMPLETED/FAILED 상태로 이력에 남고, ALL 대상은 **발송 시점에 재산출**되어 요청 시 `target_count`와 미세하게 다를 수 있다.
  중복 트리거는 PENDING 검사로 무시(재발송 없음). 에러 코드 140101(대상 없음)/140102(활성 유저 없음)/140103(캠페인 없음).

### 장착 아이템 푸시 (`gamificationservice/shop/{scheduler,application}`)

유저가 **장착 중인 HEAD 아이템**이 유저 로컬 시각에 맞춰 말을 거는 푸시(`EQUIPPED_ITEM_PUSH`). 매분 cron(`ItemPushScheduler`)
→ 아이템별 **슬롯 3개**(`item_push_setting`: 아침 `before_activity_time` 08:00~11:59 / 정오 **12:00 고정** / 오후 `after_complete_time`
12:00~20:59) → 유저 로컬 시각이 슬롯 이후 캐치업 창 안인 후보 → `ItemPushDispatchService.trySendForUser`(유저별 짧은 트랜잭션)에서
슬롯 조건·백오프·간격·로테이션·대사 선택·선점.

**발송 규칙 (LUT-573) — QA·기획 혼동이 반복된 지점이니 먼저 읽을 것:**

| 단계 | 규칙 |
|---|---|
| 슬롯 조건 | 아침 = 전날 완료 AND 오늘 미완료(`BEFORE_ACTIVITY` 대사) / 정오 = 전날 미완료 AND 오늘 미완료 AND 백오프 발송일(`INACTIVE`) / 오후 = 오늘 완료(`AFTER_COMPLETE`). **불일치면 그 슬롯 스킵**(다른 대사로 대체 안 함) |
| 설정 | 행 없음 또는 **두 시각 모두 null → 정오 포함 전체 미발송**. 한쪽만 설정해도 됨(비면 그 슬롯만 미발송). 미션 완료는 유저 로컬 날짜 기준 |
| 하루 1건 | `item_push_send_log` `(user_id, send_date)` 유니크 — 어느 슬롯이든 발송하면 그날 나머지 스킵. 장착을 바꿔도 그날은 재발송 없음 |
| **간격** | 유저+아이템 마지막 발송일로부터 **1일**(D 발송 → D+1, LUT-680 — LUT-573 의 2일에서 환원, 매일 최대 1건). INACTIVE 발송도 기산점. 새 아이템을 장착하면 그 아이템 이력이 없어 다음 슬롯에 바로 나감. LUT-573 이전 로그(`slot` null)는 간격 판정에서 제외 |
| **로테이션** | 직전 발송 슬롯이 아침이면 **바로 다음 날** 아침은 양보(= 아침→아침 2일), 오후에 기회(오후 조건 미충족이면 그날 푸시 없음 — 아침 대사로 대체 안 함). 오후가 못 나가면 그다음 날 아침 재개. INACTIVE 는 무관. 판정은 로그의 `slot`(ANY 폴백이어도 발송된 슬롯) |
| **백오프** | 정오 `INACTIVE` 는 **연속 미완료 일수 k ∈ {1,3,7,14,30,60,90} 인 날만**(LUT-543 — 예전 {1,3,7,14} 는 15일 이상 미완료·완료 이력 0건 유저가 영구 무음이었다, LUT-541). k 는 `BACKOFF_MAX_DAYS(90)` 초과 시 91로 saturate → **90일 넘게 미완료면 완료 전까지 중단**(그 뒤는 어드민 푸시 캠페인 LUT-508 몫). **완료 이력이 없는 유저는 가입일부터 센다**(`UserQueryFacade.getCreatedAts`). 스케줄러는 15일 창을 모두에게, 그 창에 완료가 없는 유저만 `[오늘-91, 오늘-15)` 를 추가 조회한다(활동 유저 비용 유지) |
| 대사 선택 | 슬롯 `trigger_type` 풀 → 비면 `ANY` 풀 → **그것도 비면 조용히 스킵**. 풀 안에서 **한 번도 안 보낸 대사(최신 등록 먼저) → 가장 오래전에 보낸 대사**. 랜덤 없음. 비활성·삭제 대사는 풀에서 빠지고 이력은 유지(재활성화 시 이전 이력대로) |

- **대사 미등록 = 그 슬롯의 유저는 무음**이다. 아이템을 추가하면 **상태 3종 대사를 모두 채웠는지 확인할 것**.
- 스킵 사유는 `ItemPushDispatchOutcome`(SENT/SKIP_ALREADY_SENT/SKIP_STATE_MISMATCH/SKIP_BACKOFF/SKIP_INTERVAL/SKIP_ROTATION/SKIP_NO_MESSAGE/SKIP_RACE)으로
  반환되고 로그에 남는다 — 진단은 `grep "장착 아이템 푸시" product-service.log`. 백오프 로그에는 k, 간격 로그에는 마지막 발송일·슬롯이 찍힌다.
- **슬롯 캐치업**: 유저 로컬 시각이 슬롯 이후 `item.push.catch-up-window-minutes`(기본 30분) 안이면 후보 — 그 1분 틱을 놓쳐도
  창 안의 다음 틱이 소급 발송한다. 자정을 넘기는 소급은 없다. 틱 시각은 run 진입 시 1회 스냅샷(루프 중 재계산 금지). 창 안 재평가는 인스턴스 로컬
  메모(아이템·**슬롯**·유저·로컬날짜)로 막고, 예외로 끝난 유저만 다음 틱에 재시도된다. `spring.task.scheduling.pool.size=4`(base yml).
- 어드민 내부 API `GET/PUT/DELETE /api/internal/shop-items/{itemId}/push-setting` — `{before_activity_time, after_complete_time}`(둘 다 선택, 서버 `@Pattern` 범위 검증). admin-service 패스스루 DTO 는 LUT-574.
- 알림 토글은 `notification_preference.item_push_notifications`, 카테고리는 `ITEM_PUSH`.
- **누르면 알림 목록이 열린다** (LUT-908): 이동 링크는 `/mypage/alarm`(`ItemPushDispatchService.ACTION_URL`) — 예전엔 인벤토리(`/mypage/inventory`)였다. 발송기가 넘긴 값이 그대로 저장돼
  kernel `NotificationType.EQUIPPED_ITEM_PUSH` 의 링크 패턴(인벤토리)은 쓰이지 않는다. 이미 쌓인 예전 알림은 웹 `notification-route.ts` 가 타입으로 알림 목록에 보낸다.
  **알림 종류 이름은 `EQUIPPED_ITEM_PUSH`** 이고 `ITEM_PUSH` 는 카테고리다(웹·앱에서 타입으로 비교할 때 헷갈리지 말 것). 구매·지급·선물 알림은 그대로 인벤토리.

## WebSocket 실시간 전파 — Redis 릴레이 필수 (LUT-263/QA-224/LUT-549)

설계 결정: `docs/adr/ADR-009`.

`WebSocketConfig`는 `enableSimpleBroker("/topic", "/queue")` — **인스턴스 로컬 메모리 브로커**다. prod는 ALB 뒤 2대(스티키 세션 없음)라
`SimpMessagingTemplate.convertAndSend*`를 직접 호출하면 **발신자가 붙은 인스턴스의 구독자에게만** 전달된다. 증상은 항상 "내 것은 보이고
상대 것만 안 보이며, 재조회하면 나온다" — dev(1대)에서는 재현되지 않으니 코드로 막아야 한다.

**모든 STOMP 전송은 Redis pub/sub 퍼블리셔 → 각 인스턴스 릴레이 경로를 탄다.** 신규 토픽/큐를 추가할 때 `SimpMessagingTemplate`을
컨트롤러·서비스에 주입하지 말 것(릴레이만 가진다).

| 경로 | 퍼블리셔 → 릴레이 | Redis 채널 |
|---|---|---|
| 알림 `/user/queue/notifications` | `NotificationRealtimePublisher` → `NotificationRealtimeRelay` | `notification:realtime` |
| 탑 인스턴스 `/topic/tower/instances/{id}` | `TowerRealtimePublisher.publishToInstance` → `TowerRealtimeRelay` | `tower:instance:realtime` (LUT-632 USER_STATE·MISSION_COMPLETED, LUT-631 ENTER·LEAVE·MOVE·LEVEL, LUT-633 CHAT·REACTION, LUT-869 JUMP) |
| DM `/user/queue/dm*` | `DmRealtimePublisher.publishToUser` → `DmRealtimeRelay` | `chat:dm:realtime` |
| 길드 채팅 `/topic/guild/{id}/chat`·`/read` | `GuildChatRealtimePublisher.publishToTopic` → `GuildChatRealtimeRelay` | `chat:guild:realtime` |

리스너 컨테이너는 `ChatRealtimeConfig`(chat 2채널)·`NotificationRealtimeConfig`·`TowerRealtimeConfig`. 퍼블리셔는 활성 트랜잭션이 있으면 afterCommit에
발행하고, 릴레이는 body를 **JSON 문자열 그대로** `convertAndSend`한다(프론트는 content-type 무관 `JSON.parse`). 브로드캐스트 DTO는
`@JsonNaming(SnakeCase)`를 붙여야 프론트와 필드가 맞는다. 유일한 직접 전송 허용 예외는 **발신자 본인에게 보내는 에러 에코**
(`GuildDirectMessageWebSocketController` `/queue/dm/errors`) — 발신자 세션은 반드시 현재 인스턴스에 있다.

**개인 대화(DM) 읽음 신호 `/user/queue/dm/read` 는 `GuildDirectMessageService.markAsRead` 가 보낸다** — 읽음 처리의 두 경로(REST
`POST /api/v1/guilds/{guildId}/dm/conversations/{conversationId}/read`·WebSocket `/app/guild/{guildId}/dm/{conversationId}/read`)가 같은 메서드를 부른다.
새로 읽은 메시지가 있을 때만, 그 메시지를 보낸 사람에게 `{conversation_id, read_by_user_id}`(`DmReadStatusUpdate`)가 간다. 내가 차단한 상대의 방은 읽음 처리도 신호도 없다.
예전엔 WebSocket 경로의 컨트롤러만 신호를 보냈는데 웹은 REST 로 읽음 처리해서, 대화를 이어 가는 중에도 보낸 사람 화면의 '안읽음'이 방을 다시 열 때까지 남았다(LUT-1044).
**읽음 처리 경로를 새로 만들면 신호를 컨트롤러에서 보내지 말고 이 서비스 메서드를 부를 것.**

## Redis Caching

캐시 이름별 TTL은 platform `infra`의 `RedisConfig`에서 정의 (역직렬화 오류 시 자동 evict 후 원본 메서드 실행):

| 캐시 이름                                                | TTL | 용도                        |
|------------------------------------------------------|-----|---------------------------|
| `todayPlayers`, `todayPlayersByCategory`, `mvpGuilds` | 2분  | 홈 화면 (칭호/레벨 변경 시 이벤트 evict) |
| `currentSeason`, `seasonMvpData`                      | 10분 | 시즌 (Admin 변경 시 즉시 삭제)     |
| `userTitleInfo`                                       | 5분  | 칭호 (`TitleService`)       |
| `userFriendIds`                                       | 10분 | 친구 ID (`FriendCacheService`) |
| `userProfile`                                         | 5분  | 프로필 (`UserProfileCacheService`) |
| `userExists`                                          | 5분  | JWT 인증 필터 유저 존재 확인        |
| `reportUnderReview`                                   | 1분  | 신고 진행 상태                  |
| `missionCategories`, `activeMissionCategories`        | 1시간 | 마스터 데이터 (Admin evict+reload) |
| `guildLevelConfigs`, `userLevelConfigs`               | 1시간 | 레벨 설정 (LUT-534 — 무기한 캐시가 컬럼 추가 후 스테일 JSON을 돌려줘 길드 레벨 강등 사고) |

그 외 설정·조회 캐시(출석 보상, 업적, `profanityWords`, `userDetailedTitleInfo`, `appSettings`(엔티티가 아니라 파싱한 값만 캐시) 등)는 각 `*CacheService`·`TitleService`·`ProfanityValidationService` 의 `@Cacheable` 사용 — **기본 설정은 TTL 없음(무기한)**이라 evict 이벤트에 전적으로 의존한다.
**캐시되는 엔티티에 컬럼을 추가할 때는 배포 직후 해당 키를 evict할 것**: 옛 JSON은 역직렬화 오류 없이 새 필드만 `null`로 살아남으므로 `RedisConfig`의 "오류 시 evict" 안전망에 걸리지 않는다. `@PostConstruct warmUpCache()`류 self-invocation은 캐시 프록시를 타지 않아 기동 시 갱신 효과가 없다.
길드 레벨 재판정(`GuildExperienceService.processLevelUp`)은 **강등 금지** — 재판정 결과가 현재 레벨보다 낮으면 유지한다. 현재 레벨의 기준값을 읽지 못하면(스테일 캐시 신호) warn, 기준값이 멀쩡하면(길드 미션 수행 취소 LUT-860 으로 포인트가 줄었거나 어드민이 기준을 올림) debug 만 남기고 레벨 안 포인트를 0 으로 둔다.

## 유저 일별 활동 수집 — DAU 신호 (`statsservice/activity`)

IR 용 KPI(DAU/WAU/MAU·리텐션)의 원천. 예전엔 "앱을 열었다" 신호가 없었다(`last_login_at` 은 소셜 로그인 때만, 세션은 이력 없음).

- **수집**: `UserActivityInterceptor`(`StatsActivityConfig` 의 `@Bean` — `@Component` 로 두면 `@WebMvcTest` 슬라이스가 HandlerInterceptor 를 스캔해 컨트롤러
  테스트가 깨진다)가 인증된 요청마다 `UserActivityRecorder.recordAsync` → Redis `SADD active:{KST날짜} userId` + `active:{KST날짜}:{deviceType}`(TTL 40일).
  `WebMvcConfig` 가 `ObjectProvider` 로 있을 때만 등록. 경로 `/api/**`·`/jwt/reissue`·`/graphql`, 제외 `/api/internal/**`·`/api/test/**`·`/api/v1/webhooks/**`·`/api/v1/widget/**`(홈 화면 위젯은 앱을 열지 않아도 30분마다 부른다, 가드 `WebMvcConfigActivityPathTest`).
  principal 이 userId 문자열인 인증만 인정(anonymousUser 제외). **어떤 예외도 요청을 막지 않는다**(비동기 + try/catch, Redis 장애 구간은 DAU 결측 허용).
- **언어도 함께 수집** (기본 언어 밖 언어 수요 측정): 같은 요청의 언어 = `ContentLocaleResolver.resolve(X-Content-Language, Accept-Language)`(유효한 기기·브라우저 언어의 정규화 값 `es`·`pt`·`zh-TW` …, 없거나 무효면 화면 언어 ko·en·ja·ar, 중국어 간체 화면은 `zh-CN` — 번역 대상 언어 LUT-895 와 같은 규칙)를
  `SADD active:lang:{KST날짜}:{언어} userId` + 색인 `active:lang:{KST날짜}`(그날 언어 목록 — flush 가 `KEYS`/`SCAN` 없이 키를 찾는다). 언어 기록은 DAU 기록 다음이라 실패해도 DAU 는 남는다.
- **적재**: `UserActivityFlushScheduler` 00:20 KST → `UserActivityFlushService.flush(date)` 가 집합을 읽어 `user_daily_activity`(user_id×activity_date 유니크, `device_types` 정렬 쉼표) 에 upsert. 멱등. 이어서 `UserLanguageFlushService.flush(date)`(LUT-900)가 `user_daily_language`(user_id×activity_date×language 유니크 — 하루에 언어가 둘일 수 있다)에 없는 행만 넣는다 — **트랜잭션·try/catch 가 따로**라 한쪽 실패가 다른 쪽을 막지 않는다. 수동: `POST /api/internal/stats/activity/flush?date=YYYY-MM-DD`(둘 다, 응답에 `flushed_language_rows` 추가).
- **설정** `app.stats.activity.enabled`(기본 true) · `excluded-user-ids`(팀원·운영자·QA·E2E 봇 — config-repository 환경별, 운영 20명 LUT-678). 이 목록은 DAU 수집(인터셉터)뿐 아니라 **KPI 전 지표**에서 뺀다(아래). `DeviceTypeResolver` 는 LUT-598 에서 `global/web` 로 이동(user-service 전용 아님).
- **DB**: `stats_db`. DB 자체는 수동 생성(`CREATE DATABASE stats_db`), 테이블은 Flyway `db/migration/stats/`(prod 는 Flyway baseline `1.1.3.12` 이하인 `V1_1_3_008`·`V1_1_3_012` 를 SQL 레포로 수동 적용했다). 날짜 경계는 **KST**.

## KPI 일별 스냅샷 · 코호트 (`statsservice/kpi`)

상세 레퍼런스(지표 정의·제외 규칙·API·운영 점검): [`docs/KPI_STATS.md`](docs/KPI_STATS.md), 설계 결정: `docs/adr/ADR-008`.

매일 00:40 KST(활동 flush 00:20 뒤) `KpiSnapshotScheduler` → `KpiRebuildService.runDaily` 가 어제·그제 `daily_kpi_snapshot` 과 창이 닫힌 `cohort_retention`, 13개월 전~당월 코호트의 `cohort_revenue` 를 upsert 한다(멱등. LUT-660 — month_12 점이 닫히는 달까지. 예전엔 전월·당월만이라 오래된 코호트의 1·3·6·12개월 점이 수동 rebuild 로만 채워졌다). 소급은 `POST /api/internal/kpi/rebuild?from&to`(어제까지, 최대 400일) — 서버 기동 시 자동 실행 없음(LUT-595 원칙).

- **원천 조회는 `infrastructure/source/*SourceReader`** — 다른 서비스 Repository/Service 를 import 하지 않고 각 DB 의 `DataSource` 빈에 `NamedParameterJdbcTemplate` 로 읽기 전용 SQL 을 던진다(`KpiSourceConfig`). KPI 는 읽기 모델이라 테이블 스키마 결합을 허용하며, MSA 전환 시 이 클래스들만 이벤트/API 로 바꾼다. SQL 을 고치면 dev DB 에서 먼저 실행해 볼 것(H2 통합 테스트 없음).
- **날짜 경계 KST** (`KpiDates`): KST 날짜 → UTC 구간 `[D-1 15:00, D 15:00)`. 테스트 계정(`users.provider='test'`)은 **user_db 기반 지표**(가입·탈퇴·활성 유저·코호트 모수)에서만 빠진다. 제외 유저(`app.stats.activity.excluded-user-ids`)는 **모든 지표**에서 빠진다(LUT-678 — `kpi/domain/ExcludedUsers` 를 각 리더 SQL 에 `NOT IN (:excluded)` 로 넘긴다. 빈 목록은 센티널 `__none__` 1개, 코호트 매출은 모수에서 빠져 자동 제외. 예전엔 DAU/WAU/MAU·REQUEST 리텐션만). 목록 변경 후엔 재기동 + `kpi/rebuild` 소급.
- **지표**: dau/wau/mau = `user_daily_activity`(REQUEST, LUT-598 배포일부터) · `attendance_dau` = 출석(소급 가능) · 미션 완료 = `mission_execution`+`daily_mission_instance` COMPLETED(completed_at) · 구독 = `subscription_payment_history` PURCHASE/trial/REFUND + 체험→유료 전환 + `user_subscription` 활성/연장 없는 만료 · 매출 = **`price_source IS NOT NULL` 행만**(미상 제외), 환불 음수, **구독·매출·결제 유저 전부 `test_purchase = FALSE` 만**(Sandbox·라이선스 테스터 제외, `GamificationSourceReaderTest` 가 쿼리 목록을 가드), KRW 외 통화는 `fx_rate`(월, 수동) 있을 때만 `revenue_krw` 에 합산(원본은 `revenue_by_currency` JSONB).
- **코호트 리텐션** `RetentionMetric` D1/D3/D7/D14/D30(classic)·W1(1~7일)·W2_4(8~30일) × `RetentionSource` REQUEST/ATTENDANCE. 창이 닫힌(어제 이내) 지표만 저장. REQUEST 는 활동 데이터 시작일(`min activity_date`) 이전 창은 계산하지 않는다. D0 없음(LUT-597 전 출석 0·요청은 가입 호출 포함).
- **코호트 매출** 가입 월 × month_n {0,1,3,6,12}: 그 월말이 지난 점만, KRW 누적(구독+다이아). LTV = 누적 ÷ cohort_size (응답 `ltv_krw`).
- **Micrometer 게이지** (LUT-605, `kpi/metrics/KpiMetricsExporter`): 최신 스냅샷 1행을 `lut_kpi_{dau,wau,mau,attendance_dau,signups,withdrawals,active_users,mission_completions,mission_active_users,paying_users,active_subscriptions,new_subscriptions,churned_subscriptions,revenue_krw}` + `lut_kpi_snapshot_age_days`(KST 오늘−snapshot_date, 정상 1 — 2 이상이면 00:40 스케줄러 실패) + `lut_kpi_snapshot_date_epoch_seconds` 로 `/showmethemoney/prometheus` 에 노출한다. 스크레이프마다 DB 를 치지 않게 5분 캐시, 조회 실패는 NaN(스크레이프를 깨지 않음). `@Scheduled` 가 아니라 인스턴스별 독립(ShedLock 불필요). Grafana Cloud 연동은 infra 레포 `docs/grafana-cloud.md`.
- **HTTP 지연 히스토그램은 SLO 버킷만** (`application.yml` `management.metrics.distribution.slo.[http.server.requests]=100ms,300ms,1s,3s`): Boot 기본은 버킷 off 라 p95 를 낼 수 없고, `percentiles-histogram=true` 는 버킷 ~70개 × uri·status 조합이라 Grafana Cloud Free 시리즈 한도(1만)를 넘긴다. 경계 5개(+Inf)만 노출해 `histogram_quantile` 로 추정한다. 새 지표를 추가할 때는 시리즈 수(라벨 조합)를 먼저 세어 볼 것.
- **내부 API 파라미터 오류는 400** (LUT-616, `statsservice/api/exception/StatsRequestExceptionHandler`): `@DateTimeFormat` 변환 실패·enum 허용값 밖 → `100101`, 필수 파라미터 누락 → `100102`. 플랫폼 `RestExceptionHandler` 의 `Exception.class` 핸들러가 Spring 기본 400 보다 먼저 500 을 내므로 statsservice 패키지 한정 `HIGHEST_PRECEDENCE` 어드바이스로 가로챈다(LUT-577 미션 어드바이스와 같은 구조). `@WebMvcTest` 슬라이스에는 플랫폼 핸들러가 없어 테스트만으로는 500 이 안 보인다.
- **첫날 행동별 리텐션** (`statsservice/firstday`): 가입 후 24시간 행동으로 NOT_COMPLETED(미션 미완료)·SOLO(완료, 상호작용 없음)·SOCIAL(완료, 친구 요청·수락·길드 가입·피드 좋아요/댓글 주고받음·DM·탑 채팅/받은 응원)로 나눠 `first_day_retention`(stats_db, 유저 1행)에 D1·D7·D30(KST 가입일+N 접속)을 채운다. 00:50 KST 스케줄러, 접속 기록 시작일 이후 가입자·탈퇴자 포함. `GET /api/internal/kpi/first-day-retention?range=4w|8w|12w&platform=` 이 D7 판정(`RetentionVerdictPolicy` — 5%p·30명·z 95%)까지 낸다. 탑 리액션은 DB 에 없어 셀 수 없다. 상세 `docs/KPI_STATS.md` §3.8.
- **미션 통계** (`statsservice/missionstats`): `GET /api/internal/mission-stats/summary?from&to`(생성·완료·완료율·일별·종류/수행 방식/카테고리별) · `/users?from&to&page&size&sort&keyword`(사용자별 완료 수·분포) — 어드민 미션 통계 화면. 스냅샷 없이 요청 때 mission_db 를 읽는다(KST, 최대 400일). **완료 수는 KPI `mission_completions` 와 같은 SQL**(제외 규칙도 같아 `provider='test'` 는 빼지 않는다), **완료율은 예정일 기준**(월간 리포트 LUT-566 정의 — 예정 중 완료 ÷ 예정). 생성은 미션북 가져오기·길드 포함, 어드민이 직접 만든 시스템 미션(`source=SYSTEM`·원본 없음) 제외, 지운 미션의 기록도 센다. 카테고리 이름은 meta_db(`MetaSourceReader`). 상세 `docs/KPI_STATS.md` §3.9.
- **언어별 사용자 수** (`statsservice/language`): `GET /api/internal/kpi/languages?from&to`(KST 양끝 포함, 최대 400일 — 넘으면 400 `100101`) → `{from, to, data_since, total_users, languages[{language, users, share, avg_dau, ui_language}], daily[{date, language, users}]}` — 어드민 KPI 화면. `user_daily_language` 를 요청 때 JPQL 로 집계(스냅샷 없음, app `UserDailyLanguageQueryIntegrationTest`). **한 유저가 두 언어면 양쪽에 세어 `share` 합이 1 을 넘을 수 있다**. `avg_dau` = 일별 합 ÷ 기간 일수(기록 시작 `data_since` 전 날짜도 0 으로 든다), `daily` 는 모든 날짜 × `languages` 언어(0 포함). 제외 유저는 수집 때 + 조회 때(`NOT IN`) 모두 뺀다. 비로그인 방문은 범위 밖. 상세 `docs/KPI_STATS.md` §3.10.
- **길드 주간 성과** (`statsservice/guildstats`): `GET /api/internal/guild-stats/weekly[?week=YYYY-MM-DD]` — 어드민 길드 주간 성과 화면. `week`(KST 날짜)가 든 주(월~일)의 길드별 길드원·새 길드원·활동 길드원·7일/30일 출석·31일+ 재방문·주간 포인트·길드 미션 완료(그 주·30일)·데려온 가입 + 전체 한 줄. 없으면 지난주, 아직 시작하지 않은 주는 400 `100101`. 스냅샷 없이 요청 때 user·guild·mission·gamification DB 를 읽는다. **SQL 레포의 운영 집계 스크립트 `queries/utils/psql/guild_weekly_report/` 를 그대로 옮긴 것이고 같은 DB·같은 주면 같은 숫자여야 한다** — SQL 6개는 원천 리더의 `GUILD_WEEKLY_*` 상수, 합치는 규칙(`merge_guild_weekly.py`)은 `GuildWeeklyCalculator`. 한쪽을 고치면 다른 쪽도 함께 고친다(`GuildWeeklyGoldenTest` 가 스크립트가 만든 CSV 와 모든 칸을 견준다. SQL 은 H2 로 못 돌려, 고치면 견본 폴더 `fixture/statsservice/guildweekly/` 의 README 대로 로컬 PostgreSQL 에서 원본 파일과 견준다). 뺄 계정(제외 목록·테스트 계정·**탈퇴한 사람**·user_db 에 없는 ID)은 SQL 이 아니라 계산에서 빼고 뺀 수를 `excluded_accounts` 로 싣는다 — 이 여섯 쿼리는 리더의 "모든 쿼리가 제외 유저를 뺀다" 가드 목록에 넣지 않는다. 이름에 숫자가 든 응답 필드(`attended_7d` 등)는 `@JsonProperty` 로 이름을 직접 준다(snake_case 변환은 숫자 앞에 밑줄을 넣지 않는다). 상세 `docs/KPI_STATS.md` §3.11.
- 내부 API `GET /api/internal/kpi/daily|retention|revenue/cohorts|signups/by-channel` 는 P3-a admin Feign(`MvpKpiFeignClient`) 이 그대로 읽는다. `signups/by-channel?from_month&to_month` 는 KST 월 × `signup_channel`(null→`unknown`, provider≠test) 가입자로 어드민 CAC 분모 — 스냅샷이 아니라 user_db 직접 집계. 날짜 파라미터는 ISO(`@DateTimeFormat`), 월은 `yyyy-MM`; 형식 오류 400, from>to 는 바꿔서 처리.

## 가입 유입 채널 — CAC 원천 (`userservice/oauth/domain/policy/SignupChannelPolicy`)

가입 완료(`POST /oauth/complete-signup`) 때 `users` 에 **1회 기록, 이후 불변**: `signup_channel`·`utm_source/medium/campaign`·`signup_device_type`·`invite_code`.
배포 전 가입자는 전부 null(= 유입 미상). 채널 이름은 **서버가 정한다** — 클라이언트는 UTM 원문·초대 코드만 보낸다(요청 DTO optional 4필드, 구앱·구웹 호환).

| 우선순위 | 조건 | `signup_channel` |
|---|---|---|
| 1 | `invite_code` 있음 (길드 초대 링크 LUT-519, 웹이 `return_url` 쿠키에서 읽음) | `invite` |
| 2 | `utm_source` 있음 | utm_source 소문자 (50자) |
| 3 | 가입 기기 ios/ipad/android (앱 웹뷰) | `store_ios` / `store_android` |
| 4 | 그 외 | `organic_web` |

웹은 `UtmCapture`(Providers)가 첫 진입 URL 의 UTM 을 **first-touch 쿠키** `{prefix}utm`(JSON, 30일, 덮어쓰지 않음)으로 보관하고, 가입 완료 요청에 `getSignupAttributionFields()` 로 실어 보낸 뒤 지운다(`src/lib/marketing/utm.ts`).
CAC = 채널별 마케팅비 ÷ 채널별 가입자 — 마케팅비 입력·계산은 P3-a(어드민).

## Scheduler & Distributed Lock (ShedLock)

멀티 EC2에서 `@Scheduled` 동시 실행 방지를 위해 **모든 스케줄러는 `@SchedulerLock` 필수**. `ShedLockConfig`가 Redis SETNX 기반 LockProvider 등록 (
`prefix=lut`). `SchedulerLockCoverageTest`(단위 테스트, `./gradlew test` 때 실행)가 누락 락과 중복 이름을 검출. 설계 결정: `docs/adr/ADR-013`.

```java

@Scheduled(cron = "0 0 0 * * *", zone = "Asia/Seoul")
@SchedulerLock(name = "MyScheduler_method", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
public void run() { ...}
```

| 스케줄러                                                        | 주기/Zone                     | 비고                         |
|-------------------------------------------------------------|-----------------------------|----------------------------|
| `DailyMissionInstanceScheduler.generateDailyInstances`      | `0 0 0 * * *` KST           | 고정 미션 일일 인스턴스 생성 + 자정 자동완료. 대상 = **활성 미션(DRAFT/OPEN/IN_PROGRESS)의 ACCEPTED·IN_PROGRESS 참여자**(LUT-566 — 예전엔 ACCEPTED만·미션 상태 미확인이라 종료 미션에 매일 MISSED 적립, 첫 완료 뒤엔 생성 중단) |
| `MissionAutoCompleteScheduler.autoCompleteExpiredMissions`  | 5분 fixedRate                | 만료(4시간) 미션 자동 종료(baseExp 120) + 경고 알림  |
| `MissionReminderScheduler.sendReminders`                    | 매시 0,30분 (zone 미지정 → JVM 기본 UTC) | 미션 리마인더 푸시 — 설정 요일·시각, 유저 preferred_timezone 기준 |
| `ItemPushScheduler.sendEquippedItemPushes`                  | `0 * * * * *` (매분, lock 50s)  | 장착 아이템 푸시 — 유저 로컬 `HH:mm` 슬롯 + 30분 캐치업 창, 상태·백오프 판정 (규칙은 위 "장착 아이템 푸시" 절) |
| `TokenMaintenanceScheduler.cleanupExpiredSessions`          | `0 0 2 * * *` KST           | 만료된 OAuth 세션 정리            |
| `TokenMaintenanceScheduler.cleanupOrphanedUserSessions`     | `0 30 2 * * *` KST          | 고아 user_sessions 참조 정리     |
| `DailyMvpHistoryScheduler.saveDailyMvpHistory{Kst,Ast,Utc}` | `0 0 0 * * *` (Asia/Seoul·Asia/Riyadh·UTC) | 타임존별 일간 MVP 기록             |
| `SeasonRewardScheduler.processEndedSeasonRewards`           | `0 0 3 * * *` KST           | 종료된 시즌 보상 자동 부여            |
| `SubscriptionStipendScheduler.grantDailyStipends`           | `0 10 0 * * *` UTC          | 구독자 일일 블루다이아 1개 지급 (멱등=구독ID+지급일) |
| `SubscriptionLedgerReconcileScheduler.reconcileAndroidLedgers` | `0 30 0 * * *` UTC       | 활성·최근 만료(7일) Android 구독의 원장 증분 대조 + 초회 주문 STORE 정정. 백필 카운터 `source=daily` 가 0 이 아니면 RTDN 경로 이상 |
| `MissionIdempotencyKeyCleanupScheduler.cleanupExpiredKeys`  | `0 15 * * * *` KST (매시)    | 24시간 지난 미션 생성 멱등 키 삭제 |
| `TranslationOrphanCleanupScheduler.cleanup`                  | `0 30 4 * * *` KST          | 원문 없는 번역문 정리 + 7일 지난 탑 채팅 번역문 삭제 (콘텐츠 번역 절) |
| `UserActivityFlushScheduler.flushRecentDays`                 | `0 20 0 * * *` KST          | Redis `active:{날짜}` 활동 집합 → `stats_db.user_daily_activity` 적재(그제·어제 2일, 멱등) |
| `KpiSnapshotScheduler.buildDailySnapshot`                    | `0 40 0 * * *` KST          | 어제·그제 `daily_kpi_snapshot` + 최근 31일 `cohort_retention` + 13개월 전~당월 `cohort_revenue` 재계산(멱등) |
| `FirstDayRetentionScheduler.run`                             | `0 50 0 * * *` KST          | 첫날 행동별 리텐션 — 가입 후 24시간 지난 새 가입자 그룹 분류 + 미확정 D1·D7·D30 채우기(멱등) |
| `TowerSeatReconcileScheduler.reconcile`                       | 5분 fixedDelay (`tower.seat.reconcile-delay-ms`) | 탑 미션 중 점유자를 실제 미션 상태와 대조해 끝난 유저 정리 — 이벤트 없는 자정 MISSED·유실 대비 |
| `TowerPresenceCleanupScheduler.cleanup`                       | 1분 fixedDelay (`tower.presence.cleanup-delay-ms`) | 탑 방문객 10분 무조작 퇴장·고아 presence 삭제·끊김 유실 정리 · 연결 집합 고아 항목 정리 |
| `TowerQueueScheduler.process`                                 | 2초 fixedDelay (`tower.queue.process-delay-ms`) | 탑 입장 대기열 — 마감 지난 입장 신호·조회 끊긴 표 정리, 남는 자리만큼 다음 순번 입장 신호 (상한 없으면 아무것도 안 함) |
| `TowerPixelArtRecoveryScheduler.recover`                     | 10분 fixedDelay (`tower.pixel.recovery-delay-ms`) | 탑 픽셀아트 변환이 대기로 10분 넘게 남은 층을 다시 보낸다(서버가 변환 도중 꺼짐) |
| `PracticeShieldScheduler.run`                                 | `0 5/10 * * * *` (10분마다, lock 9분) | 연속 실천 방어권 배치 — 놓친 날이 끝난 구독자의 그 날을 방어권으로 덮고 기록, 방어된 다음 날 아침(유저 로컬 9시 이후) 사용 알림 (규칙은 "기록 통계" 절) |
| `GuildMasterSuccessionScheduler.run`                          | `0 0 10 * * *` KST (`guild.master-succession.cron`) | 길드 마스터 자동 승계 — 예고해 둔 길드 처리(마스터가 출석했으면 거둠, 기한이 지났으면 승계) + 3개월 미출석 마스터의 길드에 새 예고 (규칙은 "길드 마스터 자동 승계" 절) |

## DB 마이그레이션 — Flyway (`global/config/datasource/flyway`)

**dev·prod 모두 Flyway** (dev 2026-10-23 · prod 는 v1.1.3 운영 배포를 수동 psql 로 마친 직후 config `app.flyway.enabled=true`·`baseline-version=1.1.3.12`, 2026-10-28).
prod 첫 적용 파일은 LUT-666 핫픽스 `gamification/V1_1_3_013`(2026-10-29). `admin_db` 는 이 레포가 아니라 admin-service 자체 Flyway(v1.1.4 부터).
상세 레퍼런스·새 마이그레이션 체크리스트: [`docs/DB_MIGRATION.md`](docs/DB_MIGRATION.md), 설계 결정: `docs/adr/ADR-007`. Boot 자동설정은 DB 하나만 다루므로
`spring.flyway.enabled=false` 로 끄고, 10개 `XxxDataSourceConfig`(LUT-598 `stats`·LUT-629 `tower` 포함) 가 각각 `xxxFlywayMigration` 빈(`initMethod=migrate`)을 두며 `xxxEntityManagerFactory`
가 `@DependsOn` 한다 — Flyway 가 스키마를 맞춘 뒤 Hibernate `validate`(각 config 의 `jpaProperties()` 가 코드로 지정, yml `ddl-auto` 와 무관)가 돈다.

- 파일: `app/src/main/resources/db/migration/<db>/V<major>_<minor>_<patch>_<seq3>__<ticket>_<desc>.sql` (예 `V1_1_4_001__lut600_add_x.sql`).
  릴리스 번호가 앞이라 번호가 계속 커진다. `FlywayMigrationNamingTest`(app)가 규칙을 검사. **적용된 파일은 고치지 않는다**(checksum → 기동 실패).
- `app.flyway.enabled`(기본 false — 테스트·local 은 off, local 이 공유 dev DB 에 다른 브랜치 파일을 먼저 넣지 않게) · `baseline-version`(기존 DB 를
  "여기까지 적용됨" 으로 받아들이는 지점, 1.1.3 V007 = `1.1.3.7`). history 표는 DB 마다 `flyway_schema_history`.
- **Flyway 에 두지 않는 것**: 큰 데이터 보정(재산정·소급·백필) — 서버 기동 시점 자동 실행은 위험. 지금처럼 `level-up-together-sql` + 수동.
  기준은 "서버가 뜨는 데 꼭 필요한가".
- 롤링 배포 중 옛 코드와 새 스키마가 공존한다 — 컬럼 이름 변경·삭제는 "추가 → 코드 배포 → 다음 릴리스에 삭제". DB 간 순서 의존은 만들지 않는다.

## Saga Pattern

미션 완료 등 다단계 비즈니스 로직은 `SagaStep<Context>` 를 구현해 `execute` / `compensate`(보상 트랜잭션) 를 둔다. 오케스트레이터는
`missionservice/saga/MissionCompletionSaga.java` 참고 — Regular/Pinned 분기 + step 클래스 12개(`saga/steps/`). 새 step 추가 시 `getName()`, 보상 로직,
멱등성 고려 필수. platform `AbstractSagaStep`(`doExecute`/`doCompensate` 템플릿)도 있지만 지금 상속하는 step 은 없다. 각 step 은 자기 서비스 트랜잭션 매니저로 따로 커밋한다.
**Saga 실행 상태는 DB 에 저장하지 않는다**(오케스트레이터 메모리 로그만, `saga_db` 는 한 번도 쓰이지 않아 2026-10-29 dev·prod 삭제 — ADR-003).
그래서 요청 처리 중 서버가 종료되면 일부 step 만 반영된 채 남고 복구 기록이 없다 — 긴 작업·외부 호출을 필수 step 에 넣지 말 것.

⚠ **일반 미션의 mission 쓰기는 step 에서 커밋되지 않는다**: `CompleteExecutionStep`·`UpdateParticipantProgressStep` 의 `@Transactional(REQUIRES_NEW)` 에는
트랜잭션 매니저 이름이 없어 user 매니저가 열리고, mission 쓰기는 바깥 mission 트랜잭션(`MissionExecutionService.completeExecution`·자동 종료 스케줄러 둘)에 합류해 Saga 가 다 끝난 뒤에 커밋된다.
고정 미션 step 은 `missionTransactionManager` 를 지정해 step 마다 커밋한다. 그래서 지급 뒤에 처리가 끊기면 일반 미션은 "경험치는 지급됐는데 수행은 진행 중", 고정 미션은 "인스턴스는 완료인데 뒤 step 은 안 돎"으로 남는다.
매니저 이름만 넣어 고치지 말 것 — 바깥 트랜잭션이 같은 수행 엔티티를 들고 있다(Saga 실행 상태를 저장할 때 함께 정리한다).

**지급 step 은 멱등 키로 한 번만 지급한다** (`missionservice/saga/MissionGrantKeys`, 규칙 `global/idempotency/IdempotencyKeys`): 유저 경험치 `MISSION_COMPLETE:E{수행 ID}`·`MISSION_COMPLETE:P{인스턴스 ID}`,
체크 일일 마일스톤 보너스 `MILESTONE:{유저}:{수행 날짜}:{3|5}`(날짜 = 일일 한도와 같은 경계), 길드 경험치 `GUILD_MISSION:E{수행 ID}`·`P{인스턴스 ID}`.
지급 step 은 `addExperienceOnce`·`addGuildExperienceOnce` 를 부른다. 같은 키의 지급 행이 있으면(`experience_history.idempotency_key`·`guild_experience_history.idempotency_key` — NULL 을 뺀 부분 유니크 인덱스, Flyway gamification·guild `V1_3_0_001`)
경험치·활동 포인트를 다시 올리지 않고 그때 결과(지급 직후 레벨·갚은 누적 마이너스 경험치 `exp_deducted`)를 돌려주며, 레벨업 이벤트도 다시 내지 않는다.
예전엔 지급은 커밋됐는데 그 뒤에 호출이 실패하면 step 재시도(최대 2회)가 경험치를 한 번 더 줬다. 위의 "경험치는 지급됐는데 수행은 진행 중" 상태에서 다시 완료해도 같은 키라 두 번 지급되지 않는다.
- ⚠ **지급을 되돌리는 곳은 그 지급의 키를 "사용 끝"(키 뒤에 `:R{행 ID}`)으로 바꾼다** — 같은 수행은 다시 완료될 수 있다(완료 취소는 수행을 대기로, Saga 보상은 이전 상태로 되돌린다). 키가 그대로 남으면 다시 완료해도 경험치·마일스톤 보너스가 나오지 않는다(오류 없음).
  되돌리는 곳은 둘이다: Saga 보상(`revertExperienceGrant`·`revertGuildExperienceGrant` — 지급 행에 적힌 금액과 갚은 마이너스 경험치로 되돌리고, 키를 바꾸는 UPDATE 가 1행일 때만 뺀다. 이미 되돌렸으면 아무것도 하지 않는다)과
  완료한 수행 취소(`cancelExperience(…, 지급 키)`·`cancelGuildMissionExperience(…, 지급 키)` — 키 없는 예전 지급·자동 종료 지급은 키 처리만 건너뛴다). **지급을 되돌리는 새 경로를 만들면 키도 바꿀 것.**
- 키 없는 `addExperience`·`addGuildExperience`(출석·업적 보상·자동 종료 등)는 그대로다. 미션 완료 Saga 밖에서 같은 지급을 두 번 부를 수 있는 새 경로는 `…Once` 를 쓴다.
- `ExperienceHistory` 엔티티는 내 경험치 이력 API(`GET /api/v1/users/experience/me/history`) 응답으로 그대로 나간다 — 두 칸은 `@JsonIgnore`(응답 모양 그대로). 이 엔티티에 칸을 더하면 응답에 실을지부터 정할 것.
- 운영의 유니크 인덱스는 부분 인덱스(Flyway)이고 테스트(H2)는 엔티티 선언의 일반 유니크 인덱스다(두 DB 모두 NULL 은 여러 행 가능). 실제 DB 검증은 app `MissionExpIdempotencyIntegrationTest`(같은 키 두 번·되돌린 뒤 다시 지급·완료 → 취소 → 다시 완료·지급 뒤 처리가 끊긴 경우).

## 레벨업 탑 (towerservice, v1.1.5 LUT-629~)

기획서는 Claude Docs "레벨업 탑 기획서"(2026-10-23). 10번째 DB `tower_db` — dev·prod 모두 `CREATE DATABASE tower_db` 는 수동, 표는 Flyway `db/migration/tower/`.

- **층 `tower_floor`**: 층 번호(유일)·이름 5개 언어(zh 선택)·입장 레벨(null = 제한 없음)·비로그인 허용·배경/마스크 URL·입장 지점(배경 원본 픽셀)·BGM·인스턴스 상한(30)·공개.
  어드민 내부 API `GET/POST/PUT/DELETE /api/internal/tower/floors[/{id}]`(admin-service 패스스루는 LUT-635). **저장 규칙 7개**는 `TowerFloorRuleValidator` 가 저장 뒤 전체 목록으로 판정 — 번호 중복 · 1층 입장 레벨 금지 · 입장 레벨 있는 층 비로그인 허용 금지 · 위층 입장 레벨 역전 금지(제한 없음 = 최저) · 비로그인 허용 1층부터 연속 · 공개 층 번호 1부터 연속 · 입장 지점 마스크 안(`ImageFloorMaskChecker` 가 마스크 PNG 픽셀을 읽는다 — **SSRF 방어**: https 만, `tower.floor.allowed-image-hosts`(CDN 호스트, config-repository 환경별) 만, 사설·루프백 주소 거부, 리다이렉트 금지; `tower.floor.mask-check.enabled` 로 local 에서만 끌 수 있음). 삭제도 남는 층끼리 같은 규칙. 거절은 **400 `1501xx`**(`TowerExceptionHandler`, 플랫폼 500 보다 먼저), 없음 404 `150101`.
- **유저 목록** `GET /api/v1/tower/floors` — **비로그인 허용**(permitAll GET + `@CurrentUser(required = false)`, `SecurityConfigPublicEndpointTest` 등록). 공개 층만 번호 순, 잠금은 서버 판정(로그인 = 레벨 부족, 방문객 = 비허용 층), `default_floor_number` = 마지막 입장 층(`tower_user_state`, 입장 API LUT-630 이 갱신) 아니면 입장 가능한 가장 낮은 층. 공개 층이 없으면 빈 목록(디폴트 층 없음).
  각 층에 `population`(층 전체 인원) 포함.
- **입장·배정** (`tower_instance`·`tower_occupant`, Flyway V1_1_5_003): `POST /api/v1/tower/floors/{n}/enter`(비로그인 허용 POST, 인스턴스 지정 파라미터 없음 — 처음 진입은 무조건 자동 배정) ·
  `POST /api/v1/tower/leave`(방문객은 입장 응답의 `visitor_key` 로 본인 확인). **판정은 서버**(`TowerEntryService`): 비공개/없는 층 404 `150201` · 비로그인 비허용 층 403 `150202`(제한 없는 층도 허용이 꺼져 있으면 로그인 필요) ·
  레벨 < 입장 레벨 403 `150203`(층 번호가 아니라 **그 층에 등록된 입장 레벨**로 판정). 배정은 층 행 `SELECT … FOR UPDATE`(`findByFloorNumberForUpdate`) 안에서 `TowerInstanceAllocator` —
  직접 입장·방문객은 **정원이 남은 방 중 사람이 가장 많은 곳**(균등 분산 금지), 전부 차면 새 방(31번째 → 2번 방). 정원(`instance_capacity`)에는 직접 입장(자리 유지 중 포함)·방문객만 세고 **자동 착석자는 세지 않는다**.
  서버는 유저 의사 없이 방을 합치거나 옮기지 않는다 — 유일한 예외는 직접 입장으로 방 전체 인원(자동 착석 포함)이 상한을 넘을 때 자동 착석자를 같은 층 다른 방(없으면 새 방)으로 보내는 자리 양보. 아무도 없는 방은 바로 닫는다(행 삭제).
  **복귀**: 미션 중(`mission_active`) 유저가 같은 층에 다시 들어오면 배정·대기열 없이 원래 방(`resumed`), 자동 착석 자리가 있는 유저는 그 자리에서 직접 입장(그 방이 직접 입장자로 차 있으면 일반 배정), 다른 층으로 들어오면 자리를 옮긴다. 퇴장은 멱등이고 미션 중이면 자리를 남긴다(`seat_held`). 입장 응답 `auto_seat_continued` = 자동 착석 자리에서 직접 입장으로 이어졌는가(LUT-646 분석 — 자동 착석 → 직접 입장 전환율, 추가 필드).
  **자동 착석** `TowerSeatService.onMissionStarted(userId, TowerMissionInfo)`(호출·설정값 "탑 자동 착석"·브로드캐스트는 LUT-632): 입장 가능한 공개 층 중 **사람이 가장 적은 층**(층 전체 인원 `byFloorFresh`, 같으면 낮은 층) → 그 층에서 **사람이 가장 적은 방**(일반 입장과 반대), 입장 레벨이 부족한 층은 비어 있어도 제외.
  **자동 착석 지정 층**: 어드민이 탑 공통 설정에 층을 지정해 두면(`tower_setting.auto_seat_floor_id` = 층 **ID** — 층 번호는 어드민이 바꿀 수 있다) 사람 수와 상관없이 그 층에 앉힌다. 방은 같은 규칙이라 그 층의 방이 다 차면 같은 층에 새 방을 연다(다른 층으로 넘기지 않는다). **그 유저가 지정 층에 들어갈 수 없으면**(입장 레벨 부족·층이 비공개·층이 지워짐) 자동 착석을 건너뛰지 않고 위의 "사람이 가장 적은 층" 규칙으로 앉힌다 — 판정은 "지정 층이 이 유저의 입장 가능한 공개 층 목록에 있는가" 하나다. **이 설정은 이 경로(미션 시작 → 자동 착석)에만 쓰인다** — 직접 입장·방 이동·대기열·복귀는 보지 않는다. 미션 시작마다 캐시 없이 읽는다(키 하나 조회).
  **자리는 바닥 마스크 안 랜덤**(LUT-757, `TowerAutoSeatPicker` — 예전엔 늘 입장 지점이라 미션 시작자들이 한 자리에 겹쳤다): `WalkableMask.randomWalkable`(이동·입장과 같은 붉은 픽셀 규칙)로 후보 24개까지 뽑아 **같은 방 점유자(presence 좌표)·그 층 공개 NPC 와 `tower.seat.min-distance-px`(배경 원본 픽셀, 기본 80) 이상** 떨어진 첫 칸, 없으면 후보 중 가장 먼 칸. 마스크를 못 읽거나 바닥 칸이 없으면 입장 지점. 직접 입장은 여전히 입장 지점, 자리 유지·복귀(`resume`·자동 착석 → 직접 입장)는 원래 자리.
  `onMissionEnded(userId, completed)`: 자동 착석자·연결 끊긴 유저는 퇴장, 연결된 유저는 휴식 중. 층 인원 `TowerPopulationService`(모든 종류 합, NPC 제외, 인스턴스 로컬 메모 `tower.population.cache-seconds` 기본 30초).
  방문객 세션·제재·빈도 제한은 아래 "방문객" 절, 좌표·연결 여부는 LUT-631(Redis).
- **미션 연동·상태 브로드캐스트**: mission-service 가 수행(타이머) 시작·종료에 kernel 이벤트 `MissionExecutionStartedEvent`(일반 `RegularMissionExecutionStrategy.startExecution`·고정 `DailyMissionInstanceService.startInstance`) /
  `MissionExecutionEndedEvent`(완료 = `MissionCompletionSaga.runSaga` 성공 단일 지점 `COMPLETED`, 4시간 자동 종료 = `MissionAutoCompleteScheduler` `AUTO_COMPLETED`, 진행 중 취소 skip = `SKIPPED`)를 낸다 —
  미션 자체 상태 이벤트(`MissionStateChangedEvent`)와 다르다. `TowerMissionEventListener`(AFTER_COMMIT + `fallbackExecution`) → `TowerSeatService.onMissionStarted(userId, TowerMissionInfo)`: 탑에 있으면 미션 중 + 같은 방에
  `USER_STATE{MISSION}` 브로드캐스트(**공개(PUBLIC) 미션만 미션명·카테고리, 나머지는 "미션 중"만**), 없으면 유저 설정 **"탑 자동 착석"**(`user_ui_preference.tower_auto_seat` 기본 켬 + `tower_auto_seat_notice_seen`, `UserQueryFacade.isTowerAutoSeatEnabled`)이 켜진 유저만 자동 착석.
  `onMissionEnded(userId, completed)`: 완료면 `MISSION_COMPLETED{cheer_window_seconds:10}` 를 먼저 보내고, 자동 착석자·연결 끊긴 유저(`TowerPresenceGateway` = `TowerPresenceService`, Redis presence 의 `connected`)는 퇴장, 연결된 유저는 `USER_STATE{REST}`.
  자정 일괄 MISSED 처럼 이벤트가 없는 경로는 `TowerSeatReconcileScheduler`(5분, ShedLock)가 `MissionQueryFacade.findInProgressMissions` 로 대조해 정리. 탑 밖에서 시작한 미션도 입장하면 미션 중(`TowerEntryService.enter` 가 `findInProgressMission` 조회).
  **실시간은 Redis 릴레이** `TowerRealtimePublisher`(`tower:instance:realtime`) → `TowerRealtimeRelay` → `/topic/tower/instances/{id}`(`TowerRealtimeConfig`, LUT-631 이 ENTER/LEAVE/MOVE 를 같은 토픽에 보탠다).
  `POST /api/v1/tower/vacate`(로그인) = 자리 직접 비우기(미션은 계속, 자동 착석 자리 포함). `GET /api/v1/tower/me`(로그인) = 내 자리 `{seated, floor_number, auto_seated, mission_active}` — 미션 진행 화면 탑 카드가 앱을 다시 열어도 서버 값으로 그린다. 미션 단위 자리 기록 `tower_mission_seat`(층·자동 착석·응원 수, 응원은 LUT-633 이 `addCheer`) → 완료 응답 `tower_seat{floor_number, auto_seated, cheer_count}`(`TowerQueryFacade`, 탑에 앉지 않았으면 없음). 일반·고정 미션 같다.
  **고정 미션의 완료 결과는 한 번 더 옮겨진다** — Saga 가 `DailyMissionInstanceResponse` 를 채운 뒤 `MissionExecutionResponse.fromDailyInstance` 가 그것을 옮겨 응답으로 낸다. 그래서 완료 응답에 필드를 더할 때는 **두 응답 클래스와 이 변환 함수, 세 곳**에 넣는다. 변환 함수에서 빠지면 오류 없이 값만 사라진다 — 탑 자리가 두 클래스에만 들어가 고정 미션 완료 화면에 탑 안내가 나오지 않았다(LUT-998). `MissionExecutionResponseTest` 가 두 클래스에 같은 이름·같은 타입으로 있는 필드를 변환 함수가 모두 옮기는지 본다.
- **presence·실시간 위치** (LUT-631, `towerservice/presence`): "누가 어느 방에 있는가" 는 DB(`tower_occupant`), **좌표·상태·연결 여부·아바타 데이터는 Redis** `tower:presence:{instanceId}`(해시, 점유자 ID → `TowerPresence` JSON, `TowerPresenceStore`) — 노드 메모리 금지(prod 2대).
  단일 창구 `TowerPresenceService`: 점유자 행 생성 → `register`(프로필 썸네일·닉네임·레벨·장착 아이템을 한 번 읽어 저장 + `ENTER`), 삭제 → `unregister`(`LEAVE`, `TowerInstanceAllocator.remove` 가 호출), 자리 양보 → `moveInstance`.
  **클라이언트 순서**: `POST .../enter` → `/topic/tower/instances/{id}` 구독 → `/app/tower/instances/{id}/join {occupant_id, visitor_key?}`(세션 ↔ 점유자 묶기, 마지막 위치 마스크 재검증 후 `MOVE` 로 복원, 밖이면 입장 지점) → `GET /api/v1/tower/instances/{id}/presence[?visitor_key]`(스냅샷, 그 방 점유자만 — 아니면 403 `150205`; 요청자와 차단 관계는 제외).
  **이동** `/app/tower/instances/{id}/move {x, y}` 는 목적지만 — 서버가 `TowerFloorMaskCache`(마스크 PNG 격자, `tower.floor.mask-cache-seconds` 600초, 어드민 수정 시 evict)로 검증하고 밖이면 `WalkableMask.snapInside`(반지름 `tower.presence.snap-radius-mask-px` 150)로 가장 가까운 안쪽으로 보정해 `MOVE` 브로드캐스트(너무 멀면 무시).
  **점프** `/app/tower/instances/{id}/jump`(본문 없음, LUT-869 — 웹 PC 스페이스 키 LUT-867): 그 세션에 묶인 점유자가 그 방에 있을 때만 같은 방에 `JUMP{occupant_id}` 를 보낸다(보낸 본인 포함, 로그인 유저·방문객 모두). 좌표·상태는 바꾸지 않아 저장도 없고 스냅샷에도 없다(무조작 시각도 그대로). 세션마다 직전에 받아들인 점프로부터 `tower.presence.jump-min-interval-ms`(기본 400 — 화면 점프 길이 450ms 보다 조금 짧게, 요청마다 다른 네트워크 지연 여유) 안의 요청은 버린다(`TowerJumpRateLimiter`, 노드 메모리, 끊기면 지움).
  **끊김**: `WebSocketConfig` 가 STOMP heartbeat 10초(**전역** — 채팅·DM·알림 연결도 heartbeat 없이 조용하면 닫힌다)로 감지 → `SessionDisconnectEvent` → `TowerConnectionService.disconnect`: 미션 중 로그인 유저는 자리 유지(presence `connected=false`, 퇴장 이벤트 없음 — 다른 유저에겐 연결된 것과 같음), 휴식 중 유저·방문객은 즉시 퇴장. 재접속은 같은 점유자로 join(옛 세션 끊김은 무시).
  방문객 10분 무조작(`tower.presence.visitor-idle-minutes`)·고아 presence·끊김 유실은 `TowerPresenceCleanupScheduler`(매분, ShedLock)가 정리. 레벨업(`UserLevelUpEvent`) → `TowerLevelChangeListener` → `LEVEL` 브로드캐스트(이름표). **미션 정보도 presence 에**(LUT-749): presence 에 `mission{title, category_id}`(공개 미션만, 비공개·휴식 null)를 두고 스냅샷이 내린다 — 예전엔 `USER_STATE` 이벤트에만 실려 늦게 들어온 사람에게 이미 미션 중이던 사람의 미션명이 안 보였다. 채우는 곳: 미션 시작(`onMissionStarted` 의 `updateState`·자동 착석 `register`), 미션 중 입장(`findInProgressMission` → `register`), 미션 중 복귀(`updateState` 뒤 `refreshAvatar` 의 ENTER), 휴식이면 비운다. `TowerPresence` 는 `@JsonIgnoreProperties(ignoreUnknown)` 라 롤링 배포 중 옛 서버도 새 JSON 을 읽는다. **미션 ID 는 서버만 본다**: presence 맨 바깥의 `missionId`(Redis JSON `mission_id`) = `mission` 이 가리키는 미션 — '미션 중' 카드의 이름 번역 조회("콘텐츠 번역" 절)가 미션을 찾는 데만 쓰고, **화면으로 나가는 값(`TowerPresenceView`·스냅샷·`ENTER`·`USER_STATE`)에는 싣지 않는다**. `mission` 과 한 몸이다 — 채우는 곳도 같고(presence 서비스의 `register`·`updateState` 가 `TowerMissionInfo` 를 통째로 받아 이름·카테고리와 ID 를 한 곳에서 고른다), 미션 정보가 없으면(휴식·비공개 미션) 레코드 생성자가 ID 를 지운다(비공개 미션의 ID 를 남기지 않는다). presence 를 읽고 다시 쓰는 길(`with*` — 이동·연결·레벨·아바타 재조회·방 이동)은 그대로 들고 간다 — **`TowerPresence` 를 새로 조립하는 코드를 더하면 `missionId` 를 넘길 것**(떨어뜨리면 오류 없이 번역만 사라진다). 이 값이 없는 presence(배포 전에 쓰인 것·롤링 배포 중 옛 서버가 다시 쓴 것·Redis 유실 뒤 다시 만든 것)는 번역 조회에서 빠질 뿐이다. ⚠ **새 필드는 맨 바깥 레코드에만 더할 것** — `ignoreUnknown` 은 바깥에만 붙어 있어, 안쪽 `mission`(`MissionInfo`)에 더하면 모르는 필드를 거부하는 ObjectMapper 로는 옛 서버가 새 JSON 을 읽지 못한다(운영의 `LmObjectMapper` 는 전역으로 무시하지만 그 설정에 기대지 않는다, `TowerPresenceStoreTest`). **아바타 재조회**(LUT-737): presence 의 닉네임·사진·레벨·장착 아이템은 점유자를 새로 만들 때만 읽혀서, 자리를 이어 쓰는 복귀(자리 유지·자동 착석 → 직접 입장)에서 옛 아이템이 보였다 — 로그인 유저의 복귀 입장과 장착 변경(`ItemEquippedEvent` → `TowerAvatarChangeListener`)은 `TowerPresenceService.refreshAvatar` 로 다시 채우고 같은 방에 `ENTER` 를 보낸다(클라이언트 ENTER 는 업서트라 다른 유저 화면도 바뀐다, 위치·연결·상태는 그대로). 방문객 이름은 `visitor_no`(네 자리, 입장 때 발급)를 클라이언트가 locale 로 조립.
  미결(631 완료 조건 중 사람 몫): **부하 테스트**(동시 접속별 지연·오류율, 탑 전체 상한 확정 → LUT-701 설정값)와 인스턴스별 노드 고정(Redis 릴레이로 정합성은 보장되므로 성능 결과를 보고 결정).
- **어드민 이미지 업로드·공통 설정** (`application/image/`·`TowerSettingService`): 층 API 는 이미지 **주소**만 받으므로 `POST /api/internal/tower/floors/images?kind=BACKGROUND|MASK|NPC|NPC_MOTION`(multipart `file`, jpg·png·webp 15MB, **마스크는 PNG 만** 150112)가
  저장 후 **절대 https 주소**를 돌려준다 — prod `S3TowerImageStorageService`(키 `tower/{kind}/{uuid}.{ext}`, CDN `images.level-up-together.com` = 허용 호스트), 그 외 `LocalTowerImageStorageService`(`uploads/tower/{kind}/`, `TowerImageWebConfig` 정적 서빙, 절대 주소는
  `app.upload.tower-image.public-base-url`(config-repository dev `https://dev.level-up-together.com:8443`) 로 조립 — 비면 상대 경로가 나와 층 API 가 거절한다). 응답 `width`/`height` 는 헤더만 읽어(webp 는 null) 어드민이 짧은 변 1536px 미만 경고에 쓴다.
  층 수정·삭제로 안 쓰게 된 **우리 저장소 이미지는 커밋 뒤 삭제**(다른 층이 같은 주소를 쓰면 유지, 외부 주소 무시). 거절 150110(파일 없음·크기·확장자)·150111(저장 실패 500)·`000012`(이미지 아님, LUT-710).
  **배경 음악** (LUT-637): `POST /api/internal/tower/floors/audio`(multipart `file`, mp3·aac·m4a **10MB**, `TowerFloorAudioService` 가 헤더(ID3·MPEG/ADTS 프레임 동기·M4A `ftyp`)로 진짜 오디오인지 본다 → 아니면 400 `150113`)가 같은 저장소 `tower/bgm/` 에 두고 `{url, size_bytes, content_type}` 를 돌려준다(이미지 API 에 `kind=BGM` 은 150110). **공개 층은 `bgm_url` 필수** — `TowerFloorRuleValidator` 가 저장 대상 층만 보고 400 `150114`(기존 공개 층은 다음 저장 때 걸린다). 교체해도 이미 안에 있는 유저는 그대로이고 다음 입장부터 새 곡(층 API 가 입장 때 URL 을 준다). 안 쓰게 된 곡도 이미지처럼 커밋 뒤 삭제(`countByBackgroundImageUrlOrFloorMaskUrlOrBgmUrl`). 길이(권장 1분 30초~2분)는 서버가 디코딩하지 않고 어드민이 `<audio>` 메타데이터로 안내한다. 재생은 웹 LUT-645.
  **i18n 주의**: ja·ar properties 에 유니코드 이스케이프를 넣을 때 백슬래시를 두 번 쓰지 말 것 — 629·633·635 의 탑 오류 문구 23줄이 `\\u3053…` 로 저장돼 화면에 코드가 그대로 보였다(LUT-637 에서 수정, `app` `I18nUnicodeEscapeTest` 가 모든 번들을 읽어 막는다).
  **탑 공통 설정** `tower_setting`(키-값, Flyway V1_1_5_006) — `GET/PUT /api/internal/tower/settings {max_concurrent_users}`(null = 제한 없음, 캐시 없이 읽어 저장 즉시 반영). 대기열 LUT-701 이 `TowerSettingService.getMaxConcurrentUsers()` 로 판정하며 기본값은 631 부하 테스트 결과. admin-service 패스스루·화면은 LUT-635/636.
  **자동 착석 지정 층 설정** `auto_seat_floor`(같은 API·같은 표의 키 `auto_seat_floor_id`, 표 변경 없음): 요청 `{"auto_seat_floor": {"floor_id": 12}}` = 지정(비공개 층도 받는다 — 공개 전에 미리 정해 둔다) · `{"floor_id": null}` = 지정 해제 · **필드 없음(null) = 그대로**. 응답은 `auto_seat_floor{floor_id, floor_number, floor_name(ko), is_public}` 또는 null(지정 없음) — `is_public: false` 면 지정은 남아 있지만 쓰이지 않는 상태라 화면이 경고한다. 없는 층은 400 `150701`(같은 요청의 다른 값도 저장하지 않는다).
  ⚠ **이 PUT 은 "값이 없음"의 뜻이 항목마다 다르다** — `max_concurrent_users` null = **제한 없음으로 바꿈**(행 삭제), `npc_exposure_percent` null = 그대로, `auto_seat_floor` 없음 = 그대로. `max_concurrent_users` 는 구 어드민이 null 로 상한을 풀기 때문에 뜻을 바꿀 수 없다 — 그래서 **새 항목을 더할 때는 "없으면 그대로"로 만들고, 지우는 동작은 객체 안의 값으로 따로 표현한다**(구 어드민·구 패스스루는 새 필드를 보내지 않는다). 한 항목만 저장하는 화면도 `max_concurrent_users` 는 지금 값을 함께 보내야 한다.
  **층 삭제**(`TowerFloorAdminService.delete`)는 그 층이 지정 층이어도 막지 않고 같은 트랜잭션에서 지정을 지운다(`TowerSettingService.clearAutoSeatFloorOf`). 층을 **비공개로 바꾸는 수정은 지정을 지우지 않는다**(다시 공개하면 다시 쓰인다). 지정한 층이 없는데 설정 행만 남은 경우(롤링 배포 중 옛 서버가 층을 지움)는 조회가 지정 없음으로 답하고 자동 착석은 사람이 가장 적은 층으로 간다 — 층 ID 는 다시 쓰이지 않아 다른 층을 가리키게 되지 않는다.
- **채팅·리액션·모더레이션** (`application/chat/`·`TowerChatService`): 전송은 **REST**(거부 사유 코드를 바로 받는다 — 비로그인 허용, 방문객은 `visitor_key`), 수신은 같은 인스턴스 토픽의 `CHAT`/`REACTION` 이벤트.
  `POST /api/v1/tower/instances/{id}/chat {content, visitor_key?}` → 처리된 메시지(원문 아님) · `POST .../reactions {emoji, target_user_id?, visitor_key?}` · `GET .../chat`(최근 50건, Redis `tower:chat:history:{id}`, 로그인 요청자는 차단 유저 제외) · `GET /api/v1/tower/chat/reactions`(프리셋 6종).
  **판정 순서**(서버가 최종, LUT-768 부터 **미션 중에도 채팅 허용** — 예전 `150304` 거부 폐지·번호 예약): 점유자 아님 403 `150301` → 길이(로그인 200·방문객 40) 400 `150307` → 방문객 URL·전화·메신저 400 `150308` → 제한 중 403 `150306` → 간격(로그인 1초·방문객 5초, Redis SETNX) 429 `150302` → 같은 내용 연속 400 `150303` → 금칙어.
  **금칙어**는 어드민 비속어 목록(`ProfanityValidationService.getActiveProfanityWordsWithSeverity`, 캐시 `profanityWords` — 어드민 변경 시 evict)으로 **공백·특수문자를 지운 소문자**로 비교: LOW·MEDIUM 은 그 단어만 `**` 로 가리고 전송, HIGH 는 전체 거부 400 `150305`, MEDIUM 이 60초 안 3회면 300초 제한(`tower.chat.*` 설정). 원문은 `tower_chat_log`(Flyway V1_1_5_007, 거절도 기록)에만 남고 다른 유저에게는 절대 안 나간다.
  **응원** = 완료 연출 뒤 10초 창(`TowerCheerWindowStore`, `MISSION_COMPLETED` 때 `TowerSeatService` 가 연다) 안에 `target_user_id` 로 보낸 리액션 1회(점유자당) → `addCheer`, 보상 없음. 차단 유저 숨김은 토픽이 방 공용이라 **클라이언트가 `user_id` 로**(이력 API 는 서버가 뺀다). Redis 장애 시 제한은 통과(fail-open). 운영자 뮤트·로그 보관 기간·어드민 화면은 미결. 웹 UI 는 LUT-643.
- **입장 대기열** (`application/queue/` — `TowerQueueService` + `TowerQueueStore`(Redis 구현 `RedisTowerQueueStore`)): 상한 = 어드민 `max_concurrent_users`(null = 제한 없음 → 대기열 꺼짐, 5초 메모). 기준은 **웹소켓 연결 수**(`tower:ws:connected` 집합 — `TowerPresenceStore` 가 세션을 묶을 때 넣고 풀 때 뺀다, 자리만 유지 중인 미션 유저는 빠진다) **+ 아직 마감 전인 입장 가능 표 수**.
  `POST .../enter` 가 상한이면 배정 대신 `queued=true` + `queue{ticket, status WAITING|ADMITTED, position, estimated_wait_seconds(순번×20초), population, admit_expires_in_seconds}`(추가 필드). **이미 안(직접 입장·방문객 점유자, 자리 유지 포함)이면 층 이동·복귀라 대기열을 거치지 않는다**(상한을 잠시 넘을 수 있다), 자동 착석만 한 유저는 새 입장으로 본다.
  줄은 둘 — **로그인 줄이 방문객 줄보다 늘 앞**(먼저 선 방문객도 나중 로그인 유저에게 밀린다, 안의 방문객을 내보내지는 않는다). 자리가 나면 앞 순번에 ADMITTED(30초 창, `tower.queue.admit-window-seconds`) → `enter?queue_ticket=` 로 들어오면 표 소비. 창이 지나면 표를 버리고 다음 순번(그 표로 오면 줄 끝에 다시). 기다리는 사람이 있으면 표 없는 요청도 줄 끝(건너뛰기 불가), 같은 유저의 재요청은 같은 표.
  대기 화면은 `GET /api/v1/tower/queue/{ticket}` 을 몇 초마다 조회(비로그인 허용, 로그인 표는 주인만, 없거나 끝난 표 404 `150206`) — **20초(`tower.queue.stale-seconds`) 조회가 없으면 화면을 벗어난 것으로 보고 줄에서 뺀다**(1단계: 백그라운드 대기·입장 푸시 없음), `DELETE` = 대기 그만하기. 입장 허용 계산(`admitPending`)은 조회·입장 요청마다 + `TowerQueueScheduler`(2초, ShedLock) 안전망, Redis 잠금으로 한 노드만. 대기 중 시작한 미션은 입장 때 `findInProgressMission`(또는 자동 착석 → 직접 입장 전환)으로 미션 중. 연결 집합의 점유자 행 없는 항목은 presence 정리 스케줄러가 뺀다.
- **방 목록·방 이동** (`TowerRoomService`, Flyway V1_1_5_016 `tower_instance.instance_no`): 방 번호는 층 안에서 1부터, 방을 열 때 **비어 있는 가장 작은 번호**(닫힌 방 번호 재사용, 방을 여는 두 경로가 층 행 잠금 안이라 겹치지 않음). 롤링 중 옛 코드가 연 방은 번호가 null 일 수 있어 목록은 빈 번호로 대신 보여 주고 다음에 방을 열 때 채운다. `GET /api/v1/tower/floors/{n}/instances[?visitor_key]` = 그 층에 있는 사람(직접 입장·방문객, 자동 착석만 한 유저 제외)만, 방 번호 순 `{instance_id, instance_no, population(정원 기준 — 자동 착석 제외), total_population, capacity, full, current}` + 층 전체 인원. `POST /api/v1/tower/instances/{id}/move-in {visitor_key?}` = 같은 층 다른 방으로(처음 입장은 여전히 자동 배정): 층 행 잠금 안에서 판정, 미션 중 상태·좌표 그대로, 이전 방 LEAVE·새 방 ENTER(`moveInstance`), 빈 방 닫기·자동 착석 넘침 정리, 응답은 입장 응답 모양. 거절 409 `150207` 가득 참(다른 방으로 대신 보내지 않음) · 429 `150208` 10초 안 재이동(`TowerRoomMoveLimiter`, 단위 `u:`/`v:`, 성공 때만 표시, 문구 `{0}`초 + `value.retry_after_seconds` — `TowerException` 이 문구 인자·세부 값을 실을 수 있다) · 400 `150209` 다른 층 · 404 `150210` 없는 방, 탑에 없으면 403 `150205`. 두 경로 모두 비로그인 허용(`SecurityConfigPublicEndpointTest`). 친구·길드원 수는 아직 없다.
- **방문객(비로그인) 세션·제재·신고** (`application/visitor/` — 단일 창구 `TowerVisitorGate`): 방문객 입장은 `POST .../enter` 본문(선택) `{visitor_key, device_id}` + 서버가 본 IP(`global/web/ClientIpResolver` — admin LUT-684 와 같은 규칙, 신뢰 프록시 뒤면 XFF 오른쪽 값)·User-Agent 로 판정한다.
  **세션** = Redis `tower:visitor:session:{key}`(24시간, `TowerVisitorSessionStore`) — 서버가 발급한 키로 다시 오면 **같은 이름 번호**로 들어오고, 이미 안에 있으면(같은 층 = 그 자리로 복귀, 다른 층 = 옮김) **대기열을 거치지 않는다**. 서버가 모르는 키는 무시하고 새 세션(클라이언트가 고른 키를 믿지 않는다). 공개 식별자 `visitor_tag`(키 SHA-256 앞 16자리, `TowerVisitorTag`)가 presence·스냅샷·`CHAT` 에 붙어 로그인 유저가 **세션 기준으로 숨기기**를 이어 간다(키는 비밀이라 내리지 않는다).
  **제재**(`tower_visitor_sanction`, Flyway V1_1_5_010) = IP 또는 기기 ID × CHAT(채팅·리액션) / ENTRY(입장 + 채팅), 기간 또는 해제할 때까지 — 입장 403 `150501`, 채팅·리액션 403 `150502`(세션의 IP·기기와 지금 요청 IP 모두 본다). 활성 목록은 노드마다 30초 메모. **IP 빈도**(`TowerVisitorRateLimiter`, Redis): 방문객 입장 1분 20건·IP 당 쓰는 중인 세션 10개(10분 창) 초과 429 `150503`, 방문객 채팅·리액션 IP 1분 12건 초과 429 `150302`. 전송 간격·같은 내용·MEDIUM 제한(`TowerChatGuard`)의 단위는 점유자가 아니라 **유저 `u:{userId}` / 방문객 세션 `v:{key}`** — 층 이동·재입장으로 초기화되지 않는다.
  **연결·이동**: 토큰 없는 STOMP CONNECT 는 IP 당 20개(`WebSocketAnonymousConnectionLimiter`, `ws:anon:{ip}`, 끊기면 뺀다 — `WebSocketCookieHandshakeInterceptor` 가 IP 를 세션 attribute 로 남긴다), 이동 메시지는 세션당 1초 5건(`TowerMoveRateLimiter`, 노드 메모리, 넘으면 버림). Redis 장애 시 제한은 모두 통과(fail-open).
  **신고** `POST /api/v1/tower/instances/{id}/visitor-reports {occupant_id, reason?}`(로그인 필요, 신고자도 그 방에 있어야 403 `150205`, 대상이 그 방 방문객이 아니면 404 `150504`, 24시간 안 같은 방문객 재신고는 기존 ID `duplicate`) → `tower_visitor_report` 에 세션의 IP·기기 ID·UA 와 최근 원문(`tower_chat_log`, 최대 20줄 JSON)을 남긴다. 어드민은 `/api/internal/tower/visitor-reports` 를 보고 `/visitor-sanctions` 로 제재(패스스루·화면은 후속). 방문객의 미션 시작은 인증 필요 경로라 401(`SecurityConfigPublicEndpointTest`).
  **닉네임**: "방문객"·"Visitor"·"ビジター"·"زائر"·"访客"·"訪客" 로 시작하는 닉네임(대소문자·앞뒤 공백 무시)은 가입(`completeSignup`)·변경(`updateNickname`) 때 `NICKNAME_006`, 중복 확인 API 는 사용 불가, 공급자 닉네임은 제안하지 않는다(`ReservedNicknamePolicy`).
- **NPC·실제 흔적** (LUT-693, `tower_npc`·`tower_npc_line`, Flyway V1_1_5_009): NPC(층 주민)는 층마다 어드민이 등록(층당 인원 제한 없음 — LUT-836 에서 3명 제한·150402 를 없앴다, 다른 층에 쓰려면 그 층에 다시 등록) — 이름·상태 문구(선택)·대사 목록(순서, 문장마다) 5개 언어(zh 선택), 프로필 이미지(층 이미지 API `kind=NPC`), 자리(배경 그림 안 150403 — LUT-746 부터 이동 불가 영역에도 둔다: 유저가 걸어와 NPC 를 가리지 않게 카운터 뒤·벽 앞. 배경을 못 읽으면 150109), 공개. 대사 한 문장은 **글자 수 160**(LUT-751 `TowerNpcTextRule.fitsNpcLine` — 언어와 상관없이 유니코드 문자 단위, 넘으면 150404. 예전엔 표시 폭 80 = 한글 40자). 첫 방문 안내 문장(LUT-734)은 여전히 **표시 폭 80**(`fits` — 한글·한자·가나·전각·이모지 2, 그 외 1, 말풍선 2줄).
  **자동 말풍선**(Flyway V1_1_5_013): NPC 마다 `auto_bubble`(기본 꺼짐)·`bubble_interval_seconds`(5~60, 기본 10, 범위 밖 400) — 켜면 클라이언트가 n초마다 대사를 순서대로 머리 위 말풍선으로 띄운다(터치 대사 카드와 같은 순번, 채팅 기록엔 안 남김). 수정 요청에서 null = 그대로(구 어드민 호환), 스냅샷 `npcs[]` 에 두 값(추가 필드).
  **창 이미지·이동 링크**(LUT-733, Flyway V1_1_5_014): NPC 요청·응답·스냅샷의 `card{image_url, link{type SHOP_ITEM·EVENT·SUBSCRIPTION·PATH, target_id, path}, link_label×5(zh 선택), starts_on, ends_on}` — 수정 요청에서 `card` 없음 = 그대로(구 어드민 호환), 있으면 통째로 바꾸고 이미지·링크가 다 비면 지움. 저장 검증: 상점 아이템은 **판매 중**·이벤트는 있는 것(150405, 파사드 `GamificationQueryFacade.findOnSaleShopItemIds/findExistingEventIds` — platform kernel), PATH 는 `/` 로 시작하는 앱 경로만(`//`·`://`·공백·역슬래시 금지, `TowerNpcCardRule`, 150406), 기간 역전 150407. 스냅샷은 오늘(KST) 기간 밖이거나 링크 대상이 없으면 `card` 를 null 로(대상 확인 실패도 그 종류만 뺀다). 창 이미지도 `TowerStoredFileCleaner` 참조 확인·커밋 뒤 삭제 대상.
  **움직이는 그림**(Flyway tower `V1_1_9_002` `tower_npc.motion_*` — 앱 LUT-865): NPC 요청·응답·스냅샷의 `motion{sheet_url, frames[{x,y,w,h,duration_ms}], foot_x, foot_y, content_top, height, flip, play_mode LOOP|OCCASIONAL, interval_seconds}`(없으면 null — 앱은 원형 썸네일). 탑은 Canvas 2D 라 움직이는 WebP/GIF 대신 **시트 한 장 + 프레임 정보**로 장을 넘긴다(iOS 웹뷰에서 첫 장면에 멈출 수 있다). 시트는 층 이미지 업로드 `kind=NPC_MOTION`(PNG·WebP 만, 5MB — 어드민이 Spritix PNG 를 WebP 로 줄여 올린다)이 발급한 주소만(`imageStorage.isOwned`, 아니면 400 `150417` — 앱이 `crossOrigin` 으로 불러온다). 값 관계(`TowerNpcMotionRule` — 장 1~120·칸이 시트 한 변 4096px 안·`0 ≤ foot_x ≤ 칸 폭`·`content_top < foot_y ≤ 칸 높이`)가 틀리면 400 `150416`, 범위(키 24~200·쉬는 시간 1~60·한 장 16~5000ms)는 요청 검증. 비우면 키 64·뒤집기 false·OCCASIONAL·6초(앱과 같은 값). **수정 요청에서 `motion` 없음 = 그대로**(구 어드민 호환), `sheet_url` 이 비었으면 지움. 프레임은 `motion_frames` JSONB 에 snake_case JSON 으로 두고 못 읽으면 응답에서 null. 안 쓰게 된 시트도 `TowerStoredFileCleaner`(`countByMotionSheetUrl`)가 커밋 뒤 지운다.
  **구독자 전용 NPC**(LUT-882, Flyway tower `V1_2_0_001` `tower_npc.subscriber_only` + `tower_npc_locked_line` — 멤버십 혜택 "등불의 정령"): NPC 요청·응답에 `subscriber_only`(기본 false)·`locked_lines`(대체 대사 — `lines` 와 같은 구조·같은 160자 규칙, 0~50개). **수정 요청에서 없으면 그대로**(구 어드민 호환), `locked_lines: []` = 비움. 입장 스냅샷은 **요청한 사람에 따라 가린다** — 구독자 전용 NPC 를 구독자가 아닌 사람(비로그인·방문객 포함)이 보면 `npcs[].lines` 자리에 대체 대사를 싣고 `locked: true`(실제 대사는 응답에 없다 — 유료 혜택이라 클라이언트가 가리지 않는다), 대체 대사가 비었으면 기본 문장 `✧ ･ﾟ ♪ … ✧` 한 줄(`TowerNpc.lockedLinesOrDefault`). 구독자와 일반 NPC 는 `locked: false`·실제 대사. 이름·상태 문구·움직이는 그림·자리는 가리지 않는다(정령은 모두에게 보인다), 자동 말풍선도 같은 `lines` 라 함께 가려진다. 구독 판정은 `TowerNpcEntryService.isSubscriber` = `GamificationQueryFacade.isSubscriptionEntitled`(체험·유예 포함, `/subscriptions/me` 와 같은 기준) — 층에 구독자 전용 NPC 가 있을 때만 한 번 부르고, **판정에 실패하면 가린다**. 구독 상태가 바뀌면 다음 스냅샷(재입장)부터 반영된다. 그 NPC 의 입력 폼에 구독자가 아닌 사람이 글을 내면 403 `150418`. **이미 공개된 NPC 에는 켜지 않는다**(보던 대사를 빼앗게 된다 — 새 정령에만). 층별 첫 방문 안내 문장은 가리지 않는다.
  **NPC 산책 설정·걷기 그림**(LUT-879, Flyway tower `V1_2_0_002` `tower_npc.walk_*`·`walk_motion_*` — 1단계 LUT-878 은 웹 상수로 모두 걷게 했고, 2단계부터 **어드민이 켠 NPC 만** 걷는다): NPC 요청·응답·스냅샷에 두 묶음. ① `walk_motion` = 걷는 동안의 그림 — `motion` 과 **완전히 같은 모양·같은 검사**(같은 DTO `TowerNpcMotionDto`, 값 관계 150416·`kind=NPC_MOTION` 주소 150417, 엔티티는 `TowerNpcMotion` 을 `@AttributeOverrides` 로 한 번 더 임베드). 지금의 `motion` 은 서 있을 때(idle) 그림으로 그대로 쓰고(이관 없음), `walk_motion` 이 없으면 웹이 `motion` 그림으로 걷는다. 걷는 동안은 웹이 계속 재생하므로 `play_mode`·`interval_seconds` 는 저장·전달만 한다. ② `walk{enabled, range_type RADIUS|MASK, radius, mask_url, speed, rest_min_seconds, rest_max_seconds, art_facing LEFT|RIGHT}` = 산책 설정 — 기본 꺼짐·RADIUS·반경 90(배경 원본 px 20~400)·초당 30px(5~150)·쉬는 시간 4~10초(최소 0~60·최대 1~120)·LEFT. `art_facing` 은 설정한 그림(뒤집기 반영 후)이 보는 쪽이고 웹이 반대쪽으로 걸을 때만 그림을 뒤집는다. `mask_url` 은 층 이미지 업로드 `kind=MASK`(https, 빈 문자열 = 없음). **수정 요청에서 둘 다 없으면 그대로**(구 어드민 호환): `walk_motion` 은 `sheet_url` 이 비었으면 지움, `walk` 는 있으면 통째로 바꾸고 빠진 값은 기본값(예전 값이 아니다). **어드민 응답의 `walk` 는 늘 채워서**(꺼져 있어도, LUT-879 이전 행처럼 저장한 적 없으면 기본값 + `enabled:false` — DB 는 `walk_enabled` 만 NOT NULL 이고 나머지는 NULL 일 수 있다), **입장 스냅샷의 `npcs[].walk` 는 켜져 있을 때만**(꺼져 있으면 null = 걷지 않음, 구 서버는 필드가 없다 = 걷지 않음). `walk_motion` 은 산책이 꺼져 있어도 값이 있으면 내린다. 숫자 범위·모르는 enum 은 요청 검증 400, 관계 오류는 `TowerNpcAdminService.validateWalk` — **켜진 설정만** 본다: `range_type=MASK` 인데 마스크 없음·쉬는 시간 최소 > 최대(비운 쪽은 기본값으로 비교) 400 `150419`, 마스크가 배경과 비율이 다름 400 `150420`(못 읽음 `150109`, `tower.floor.mask-check.enabled` 를 따른다). 꺼진 설정은 값만 저장한다(다시 켤 때 검사 — 입력 받기 설정과 같은 방식), RADIUS 면 마스크 주소가 있어도 검사하지 않고 그대로 둔다. 안 쓰게 된 걷는 그림 시트·산책 영역 마스크도 `TowerStoredFileCleaner` 가 커밋 뒤 지운다(`countByWalkMotionSheetUrl`·`countByWalkMaskUrl` — 서 있는 그림과 같은 시트를 함께 쓰면 한쪽을 지워도 남는다, NPC 삭제·층 삭제 포함). 위치는 서버가 모른다 — 걷는 자리는 웹이 정하고(방 사이 동기화 없음) 자동 착석 자리 피하기·NPC 자리 검증은 여전히 등록한 자리(집 위치) 기준이다. 구독자 전용·입력 받기 등 다른 설정과는 무관.
  **NPC 입력 받기**(`tower_npc_form`·`tower_npc_entry`·`tower_npc_entry_report`, Flyway V1_1_5_018 — `TowerNpcEntryService`·`TowerNpcEntryAdminService`): NPC 카드 대사 아래 입력칸으로 유저 글을 받아 어드민이 보고 방에도 보여 준다. 어드민 설정만 바꿔 트리 쪽지(한 줄·비로그인·태그)·보름달 소원(여러 줄·이메일·로그인만·떠오르는 글) 같은 이벤트를 만든다.
  설정은 NPC 요청의 `form`(NPC 당 1행, 수정 요청에서 null = 그대로): 켬·본문 칸 `INPUT|TEXTAREA`·안내 문구×5·최대 글자 수(기본 100, 상한 500)·버튼 문구×5·로그인만·이메일 받기·동의 문구×5·공개 방식 `NONE|TAG|FLOAT`·공개 영역 마스크. **이메일 받기를 켜면 로그인만 받기를 서버가 강제**(엔티티 `isLoginRequired` 도 다시 강제). 켜진 설정은 버튼 문구 ko·en·ja·ar 필수(zh 선택), 이메일이면 동의 문구 ko·en·ja·ar 필수, 공개 방식이면 마스크 필수(150408)·배경과 비율 동일(150409, 못 읽음 150109). 스냅샷 `npcs[].form`(켜진 것만, `entry_count` = 공개 글 수) — 구 클라이언트는 무시.
  제출 `POST /api/v1/tower/npcs/{npcId}/entries {body, email?, consent?, visitor_key?}`(비로그인 허용): 공개 NPC·켜진 설정(150401·150410) → 로그인 전용이면 방문객 403 `150411`(화면에서 막아도 서버가 다시 막는다) → 방문객은 세션 키(150204)·채팅과 같은 기기·IP 제재·IP 빈도 → 본문 비었거나 초과 `150412` → 이메일 형식·동의 `150413` → **같은 NPC 하루(KST) 1회**(로그인 user_id / 방문객 visitor_key 또는 요청 IP) 429 `150414` → 채팅과 같은 욕설 가림(`**`, HIGH 는 150305). 닉네임은 제출 때 스냅샷(`author_name`), 이메일은 `CryptoConverter` 로 암호화 저장.
  공개 조회 `GET .../npcs/{npcId}/entries/random?limit=50&exclude=1,2`: 공개 글을 **덜 보여 준 글부터**(`view_count` 오름차순, 같으면 `random()`) 최대 50개, 내려준 글은 노출 수 일괄 +1(정확한 집계 불필요). `NONE`·꺼짐이면 빈 목록. 응답은 `entry_id, body, author_name(로그인), visitor_no·visitor_tag(방문객), user_id, is_seed(시드 = NPC 이름 표시), total` — **이메일은 절대 안 내린다**. 신고 `POST .../npcs/entries/{entryId}/reports {visitor_key?}` — `tower_npc_entry_report` PK(`u:userId`/`v:visitorKey`)로 1인 1회(`ON CONFLICT DO NOTHING`), **3건이면 자동 HIDDEN**(어드민이 다시 공개 가능).
  어드민 내부 API `/api/internal/tower/npcs/{npcId}/entries`: `GET ?status&reported&from&to&page&size`(KST 날짜, 최신 먼저, 이메일 포함) · `GET /export`(전체 — CSV·감사 로그는 admin-service) · `PUT /{entryId}/status {status}` · `POST /seed {body}`(운영자 글, 금칙어 가림 없음) · `DELETE /emails`(이메일 일괄 파기, 본문 유지). 안 쓰게 된 공개 영역 마스크도 `TowerStoredFileCleaner` 가 지운다. 어드민 화면·패스스루는 LUT-761, 웹은 LUT-762/764.
  **NPC 는 점유자가 아니다** — 퇴장하지 않고, 인원 표시·인스턴스 배정·지표에 들어가지 않는다(별도 표라 자연히 0명). 입장 스냅샷(`GET .../presence`)이 `npcs`(그 층 공개 NPC 전원, 모든 방 같은 자리 — 수정은 다음 스냅샷부터)·`npc_shown`·`traces` 를 함께 내린다(추가 필드).
  **A/B**: `tower_setting.npc_exposure_percent`(0~100, 기본 100, `PUT /api/internal/tower/settings` 에서 null = 안 바꿈) — 유저 ID(방문객은 방문객 키) `hashCode` 0~99 버킷이 비율보다 작으면 노출, 같은 유저는 늘 같은 그룹. 숨김 그룹은 `npcs` 빈 배열 + `npc_shown=false`(분석 이벤트 파라미터).
  **실제 흔적** `traces{completed_today, seats[]}`: 미션 완료 때 `TowerSeatService.onMissionEnded(completed)` 가 열린 자리 기록 `tower_mission_seat` 에 `completed_at`·완료 자리(presence 좌표, 못 읽으면 점유자 자리, 탑 밖이면 null)를 남기고, `TowerTraceService` 가 오늘(KST) 이 층의 완료 **사람 수**(distinct)와 자리(최근 50곳, 누구인지 비노출)를 센다. 조회 실패는 빈 흔적(스냅샷은 내려간다). 층·NPC 수정·삭제로 안 쓰게 된 파일은 공용 `TowerStoredFileCleaner`(층·NPC 참조 둘 다 확인)가 커밋 뒤 지운다(층 삭제 = 그 층 NPC 이미지 포함, DB 는 ON DELETE CASCADE).
- **층별 첫 방문 안내** (LUT-734, `TowerFloorGuideService`, Flyway V1_1_5_015 `tower_floor_guide`·`tower_floor_guide_line` + `tower_floor_visit.guide_seen_version`): 층당 1행 — 켜기, 안내 NPC(그 층 NPC, 지우면 NULL), 문장 1~5개(5개 언어·zh 선택, NPC 대사와 같은 2줄 규칙), 마지막 문장의 미션 시작 버튼·문구(5개 언어·zh 선택), 버전. 어드민 `GET/PUT /api/internal/tower/floors/{floorId}/guide`(150601 NPC 없음·다른 층 · 150602 2줄 초과 · 150603 켰는데 문장 없음), **`reshow=true` 로 저장할 때만 버전을 올린다**. 유저 층 목록 `floors[].guide` = 켜짐 + 안내 NPC 가 그 층 **공개** NPC + 문장 있음일 때만(아니면 null). **첫 방문 판정은 서버**: 입장이 방문 행을 넣은 뒤 `UPDATE tower_floor_visit SET guide_seen_version = v WHERE … AND guide_seen_version < v` 1행이면 입장 응답 `first_visit=true`(기기를 바꿔도 다시 안 뜸, 다시 보여 주기 = 버전 올림), 안내 없으면 false, **방문객·대기는 null**(웹이 기기에 기억). 1층 탑지기 하드코딩 안내(LUT-695)는 웹에서 이 설정으로 바뀌었다.
- **효과 레이어·앞 가림** (Flyway V1_1_5_011 — `tower_floor.occlusion_mask_url` + `tower_floor_light`·`tower_floor_effect_layer`): 층 어드민 요청에 추가 필드 3개 — `occlusion_mask_url`(선택, 층당 1개) · `lights[]`(불빛 점 최대 50개: 좌표·반경 배경 원본 픽셀, `#rrggbb`, 밝기·깜빡임 세기·속도 0~100, 항상 켜짐) · `effect_layers[]`(SNOW·STARS 각 1개: 마스크 URL·켜기·기간 `starts_on`/`ends_on`(KST, 양끝 포함, 비우면 상시)·`amount` 1~300(눈 밀도/별 개수)·`speed` 1~100·크기 1~20).
  **수정 요청에서 null = 그대로**(구 어드민·패스스루 호환), 앞 가림 빈 문자열·목록 `[]` = 지움. 거절: 종류 중복·크기 최소 > 최대·시작 > 종료 400 `150115`, 앞 가림·효과 마스크가 배경과 비율이 다름(2% 허용 — 4분의 1 해상도 반올림) 400 `150116`, 못 읽음 `150109`(비율 검사는 `tower.floor.mask-check.enabled` 를 따른다). 상한·범위는 요청 검증(@Size·@Min·@Max).
  **구름(CLOUD, LUT-740, Flyway V1_1_5_017 `spread`)**: 같은 표에 종류만 추가 — `amount` = 짙기 0~100(기본 60) · `speed` = 흐름 속도 0~100(기본 40) · `spread` = 번짐(원본 px 0~200, 비우면 60), 크기는 쓰지 않아 1 로 저장. 요청 검증(@Min/@Max)은 두 종류를 합친 범위만 막고 **종류별 범위는 `TowerFloorRuleValidator.inKindRange`**(눈·별 개수 1~300·속도 1~100·크기 1~20, 어기면 150115).
  **물방울(RAIN, LUT-785, Flyway tower `V1_1_6_001` `drop_count`)**: 유리창 빗물 — 칠한 유리 영역에 빗물이 맺히고 흘러내린다(시안 6층 "비 오는 온실"). `amount` = 맺힌 물방울 밀도 1~100 · `speed` = 흐르는 속도 1~100(둘 다 50 = 시안 그대로) · `drop_count` = 흐르는 물방울 수 0~120(비우면 46 — 시안 유리 302,072칸 ÷ 6,500), 크기는 1 로 저장. 렌더링은 웹 LUT-786. 요청의 `effect_layers` 상한은 종류 수(LUT-863 부터 7 — 예전 2 는 구름 추가 뒤 세 종류를 다 켤 수 없었다).
  **꽃가루(POLLEN, LUT-838, Flyway tower `V1_1_7_002` `color`)**: 칠한 영역에서 생겨나 흔들리며 떨어진다(시안 2층 "등나무 꽃잎"). `amount` = 밀도 1~100 · `speed` = 떨어지는 속도 1~100(둘 다 50 = 시안 그대로) · `color` = 기준 색 `#rrggbb`(비우면 등나무 보라 `#c9b3f0`, 소문자로 저장 — 화면이 이 색과 비슷한 계열 여러 색으로 그린다), 크기는 1 로 저장. 색 형식 오류는 요청 검증 400, 종류별 범위 밖은 150115. 다른 종류의 `color` 는 null.
  **비 내림(RAINFALL, LUT-839, Flyway tower `V1_1_7_003` `direction`·`angle`)**: 칠한 영역 안에서만 빗줄기가 위에서 아래로 내린다 — **유리창에 맺히는 `RAIN` 과 다른 효과**라 이름을 따로 둔다. `amount` = 밀도 1~100 · `speed` = 내리는 속도 1~100(둘 다 50 = 기본) · `direction` = `STRAIGHT`(일자, 비우면 일자) / `SLANTED`(사선) · `angle` = 사선일 때 수직에서 기운 각도(도, **양수 = 오른쪽 아래로·음수 = 왼쪽 아래로**, 절댓값 5~45, 비우면 20 — 일자면 버린다), 크기는 1 로 저장. 요청 검증은 -45~45 만 막고 사선의 절댓값 5 미만은 150115(방향을 비우면 `TowerFloorEffectLayerDto.toEmbeddable` 이 일자로 채운다). 다른 종류의 `direction`·`angle` 은 null.
  **반딧불(FIREFLY, LUT-863, Flyway tower `V1_1_9_001` — 주석만, 새 컬럼 없음)**: 칠한 영역에서 생겨나 좌우로 흔들리며 천천히 위로 떠오르고 깜빡인다(9층 반딧불 숲). `amount` = 밀도 1~100 · `speed` = 떠오르는 속도 1~100(둘 다 50 = 기본) · `size_min`·`size_max` = 한 마리 지름(배경 px 1~20, 최소 ≤ 최대, 비우면 2·5 — 눈·별과 달리 비워도 된다) · `color` = 빛 색 `#rrggbb`(비우면 `#e8ff8a`, 소문자로 저장 — 꽃가루와 같은 컬럼). 종류별 범위 밖·최소 > 최대는 150115, 색 형식 오류는 요청 검증 400. 요청의 `effect_layers` 상한은 7. 렌더링은 웹·어드민 미리보기(같은 상수).
  유저 층 목록은 앞 가림·불빛 점을 그대로, 효과 레이어는 **오늘(KST) 켜진 것만** 내린다(추가 필드, 어드민 응답은 전부). 마스크 업로드는 기존 `floors/images?kind=MASK`(PNG). 안 쓰게 된 앞 가림·효과 마스크도 `TowerStoredFileCleaner` 가 커밋 뒤 지운다(다른 층의 앞 가림·효과 레이어 참조 확인). 기준선 계산·렌더링은 웹 LUT-726.
- **계단 영역** (Flyway tower `V1_1_7_001` — `tower_floor.stairs_mask_url`): 층 어드민 요청·응답과 유저 층 목록(`floors[].stairs_mask_url`, 추가 필드)에 계단 영역 마스크 주소를 싣는다. 앞 가림 마스크와 같은 빨간 칠 PNG(업로드는 `floors/images?kind=MASK`)이고 **없으면 그 층은 기능이 꺼진다**. 수정 요청에서 null = 그대로·빈 문자열 = 지움, 배경과 비율이 다르면 400 `150116`·못 읽으면 `150109`(앞 가림과 같은 검사), 안 쓰게 된 파일은 `TowerStoredFileCleaner` 가 커밋 뒤 지운다(`countByStairsMaskUrl`). 서버는 저장·전달만 한다 — 아바타가 영역에 닿았는지 판정해 층 선택 시트를 여는 것은 웹(`tower-stairs.ts`)이다.
- **픽셀아트 배경** (`application/pixel/` — Flyway V1_1_5_012 `tower_floor_pixel_art` 층당 1행): 원본(배경)을 등록·교체하면 커밋 뒤 **탑 전용 1스레드 실행기**(`TowerPixelArtConfig`, 대기열 20)에서 `TowerPixelArtConverter`(순수 Java — OpenCV·별도 작업자 없음)가 고밀도(높이 576, 입장 기본)·픽셀(높이 384) 두 장을 만든다. 가로는 원본 비율(2816×1536 → 1056·704). 순서는 시안과 같다: 기준 높이 768 로 면적 축소 → 양방향 필터 2회 + mean-shift → 목표 크기 면적 축소 → 채도 ×1.12·언샤프 → Lab k-means(기본 64색) → 외톨이 픽셀 정리 → 8비트 인덱스 PNG. 한 장 약 2.5초.
  **결정성**: 같은 원본·같은 설정이면 바이트 단위로 같은 PNG(단일 스레드·`StrictMath`·고정 시드·팔레트 정렬) → 버전 = PNG SHA-256 앞 16자리, 파일 이름도 `tower/pixel/{버전}.png`(같은 결과 = 같은 주소). 프론트 효과 맵(LUT-729)이 이 버전으로 대조한다 — **JDK 를 바꾸면 PNG 압축 바이트가 달라질 수 있으니 재생성 후 효과 맵을 다시 확인할 것**.
  요청 번호(`request_seq`)로 늦게 끝난 옛 작업이 새 결과를 덮지 않는다. 실패는 1회 재시도 뒤 FAILED(결과 비움). 대기로 10분 넘게 남은 행(서버가 변환 도중 꺼짐·대기열 넘침)은 `TowerPixelArtRecoveryScheduler`(10분, ShedLock)가 다시 보낸다. 유저 층 목록은 **지금 배경으로 만든 DONE 결과만** `pixel_dense`·`pixel_standard{url,width,height,version}`(아니면 null → 원본), 어드민 응답은 `pixel_art{status,colors,sharpness,stale,dense,standard,error_message,…}`. 재생성 `POST /api/internal/tower/floors/{id}/pixel-art {colors? 8~256, sharpness? 0~200}`(LUT-728). 업로드 API 는 `kind=PIXEL` 을 받지 않는다(150110). 바닥·자리·앞 가림 좌표는 그대로 원본 좌표계(픽셀 배경은 배율만 곱한다).
- **보상** (LUT-634): **탑 전용 경험치 없음**(어디서 시작하든 같은 EXP, 응원 보상 없음). ① **층 해제 알림**: `TowerFloorUnlockListener`(tower, `UserLevelUpEvent` AFTER_COMMIT+fallback)가 공개 층 중 **입장 레벨 기준** "이전 레벨 < 입장 레벨 ≤ 새 레벨"(제한 없는 층 제외, 층 번호와 무관)인 층을 찾아 **가장 높은 층 1건**으로 kernel `TowerFloorUnlockedEvent` 를 재발행 → `NotificationEventListener`(`fallbackExecution = true` 필수, LUT-653) → `TOWER_FLOOR_UNLOCKED`(SYSTEM, referenceId=층 번호 dedup, 링크 `/tower/{n}`, 장소명은 수신자 locale). `UserLevelUpEvent` 에 `previousLevel` 이 생겼다(3-인자 생성자는 newLevel-1).
  ② **층 첫 입장 업적·칭호**: `tower_floor_visit`(유저×층 유니크, Flyway V008)에 `ON CONFLICT DO NOTHING` 으로 넣어 1행이면 `TowerFloorFirstEnteredEvent` → gamification `AchievementEventListener` 가 `TOWER_SERVICE` 데이터 소스 업적을 재판정(`TowerServiceCheckStrategy`: `visitedFloorCount`·`highestVisitedFloor`, 값은 `TowerQueryFacade.countVisitedFloors/highestVisitedFloor`). 보상 칭호는 기존 흐름(완료 → 자동 수령 → `TitleAcquiredEvent` → 웹 `TitleAcquisitionModal`). **업적·칭호 행은 어드민 마스터 데이터**(check_logic_type `TOWER_SERVICE` + achievement `category_code SPECIAL` + title) — 시드는 SQL 레포 `done/migration/1.1.5/lut634_tower_achievements.sql`(dev·prod 수동) — **선행 조건: Flyway gamification `V1_1_5_002` 가 `check_logic_type.chk_data_source` 제약에 `TOWER_SERVICE` 를 더한다**(없으면 시드가 23514). 판정 소스 enum `CheckLogicDataSource` 에 값을 더하면 이 제약도 같이 넓힐 것 — app `CheckLogicDataSourceConstraintTest` 가 둘이 같은지 본다. 방문객은 기록하지 않는다.

## 상점 · 다이아 경제 (gamificationservice/shop)

다이아(`DiamondType`: `LEVEL_UP` / `MISSION_BOOK` / `SHOP` / `PINK_PURCHASE` / `SUBSCRIPTION` / `GIFT`(LUT-887 선물에 쓴 핑크 — `SHOP` 과 나눠 어드민 구매 이력에 섞이지 않는다) / `AVATAR_SHOP`(아바타 상점에서 쓴 다이아 — 아래 "아바타 상점". `SHOP` 행의 `source_id` 는 프로필 꾸미기 아이템 ID 로 읽히므로 나눴다))로 프로필 꾸미기 아이템을 사고 장착하는 구조.
`diamond_history.type` 칸은 VARCHAR(30)이고 CHECK 제약이 없어 타입을 더해도 스키마 변경이 없다. 이 값은 어드민 유저 상세의 다이아 내역에 문자열로 나간다 — admin-service 는 String 으로 받고 어드민 웹은 모르는 값을 원문 그대로 보여 준다(라벨은 어드민 웹이 따로 더한다).
**핑크다이아**: 결제 구매 재화 — `user_diamond.pink_balance`로 블루(기존 `balance`)와 분리 관리.
`/diamonds/me` 응답의 `balance`는 블루+핑크 합계(하위호환), `blue_balance`/`pink_balance`로 세부 제공.
묶음상품(`diamond_bundle`)은 어드민이 등록(이름·설명 다국어/개수/이미지/스토어 상품ID).

**IAP 결제**: 앱 전용(웹은 '앱에서 결제' 모달). 흐름: 웹 상점 → RN 브릿지(`requestIapPurchase`)
→ react-native-iap 스토어 결제 → RN이 `POST /api/v1/diamond-bundles/{id}/purchase`로 영수증 전달
→ `IapVerificationService` 검증(iOS verifyReceipt·21007 샌드박스 재시도 / Android Play Developer API·서비스계정 JWT)
→ 멱등 지급(`diamond_bundle_purchase.store_transaction_id` 유니크 — **다른 계정이 같은 결제를 보내면 `120705`**) → RN `finishTransaction`(지급 성공 후에만 —
실패 시 pending 유지, 앱 재시작 시 `restorePendingPurchases`가 멱등 재처리). 가격 표시는 스토어
`localizedPrice`만 사용(국가/환율별 상이 — 서버 저장가 표시 금지). `iap.verification.enabled=false`(기본)면
검증 스킵(스토어 자격증명이 없는 환경용) — **dev·prod 는 config 에서 활성화 + Apple/Google 자격증명 필수**.

**결제 가격 캡처 · 결제이력**: `diamond_bundle_purchase`에 `price_amount`/`price_currency`/`status`
(`PAID`/`REFUNDED`)/`refunded_at` 저장 — 어드민 CS/환불 대응·매출 확인용. 플랫폼별 캡처 방식이 다르다:
- **Android**: `verifyGoogle()`이 Play Developer API 응답의 `priceAmountMicros`(÷1,000,000)/`priceCurrencyCode`를 파싱.
- **iOS**: 레거시 `verifyReceipt` 응답에는 가격 필드가 없어 **Apple App Store Server API**(`AppStoreServerAPIClient.getTransactionInfo`
  → `SignedDataVerifier.verifyAndDecodeTransaction`로 JWS 검증·디코딩 → `price`(밀리유닛, ÷1000)/`currency`)를 추가 호출.
  `IapAppleProperties`(`iap.apple.*`: `key-id`/`issuer-id`/`private-key`/`bundle-id`/`app-id`)로 자격증명 주입,
  `classpath:apple/AppleRootCA-G3.cer`를 신뢰 루트로 사용. `sandbox`/`prod` 환경별로 별도 클라이언트 인스턴스를 lazy 캐싱.
  가격 캡처는 **best-effort**(모든 예외를 잡아 `IapVerificationResult.withoutPrice(...)`로 폴백) — 실패해도 결제/지급 자체는
  막지 않는다(가격 없이 저장). 자격증명(App Store Connect .p8 키·Key ID·Issuer ID·App Apple ID)은
  `config-repository/product-service/product-service-{dev,prod}.yml`의 `iap.apple.*`에 있다(코드베이스 직접 커밋 금지).
- **환불 처리** (`diamond/application/DiamondRefundService`): 스토어 환불 알림(Apple 서버 알림의 소모성 거래 `REFUND`·`REVOKE` / Google RTDN `voidedPurchaseNotification` 의 일회성 상품)과 운영자 수동 처리(`POST /api/internal/diamond-payments/{purchaseId}/refund`)가 결제 건을 `REFUNDED` + `refunded_at` 로 표시하고 그 핑크가 쓰인 **선물을 회수**한다(아래 "선물하기" 절). 멱등(이미 `REFUNDED` 면 no-op, 행 잠금). **다이아 잔액은 건드리지 않는다** — 환불된 결제로 받은 핑크 중 남은 것을 회수하는 정책은 없다(미결).
- **iOS 영수증 없는 요청**: react-native-iap v16(StoreKit 2)은 `getReceiptDataIOS()`가 빈 값을 줄 수 있어 RN이
  `transaction_id`만 보낸다. `receipt`가 없으면 `verifyReceipt` 대신 **App Store Server API**(`fetchAppleTransaction`,
  prod→sandbox 폴백)로 상품 일치·미환불(`revocationDate`)을 검증한다 — 구독 검증과 같은 경로. `receipt`가 있으면 기존
  `verifyReceipt` 경로 유지. 예전엔 receipt 필수(120701)라 iOS 다이아 결제가 dev에서 항상 실패했다.
  RN 스토어 결제 대기에는 60초 타임아웃(`STORE_PURCHASE_TIMEOUT_MS`, LUT-502 — 웹 브릿지 대기보다 짧게)이 있어 무응답 시 `store_timeout`으로 회신한다.
- **동시 지급 낙관락 충돌**: 앱 기동 시 StoreKit이 미완료 트랜잭션 여러 건을 한꺼번에 재전달하면 같은 유저의
  `UserDiamond`(@Version) 갱신이 충돌해 500이 났고, 클라이언트가 finish를 못 해 큐에 남았다. `DiamondBundlePurchaseService`가
  `ObjectOptimisticLockingFailureException`이면 처음 시도를 포함해 3번까지 다시 돌리고(`OPTIMISTIC_LOCK_MAX_ATTEMPTS`, 트랜잭션 전체 롤백이라 구매 기록 중복 없음), RN은 고아 재전달을
  직렬 큐로 하나씩 보낸다. iOS 구독은 결제 전 활성 구독을 서버 검증해 다른 계정 소유(120802)면 스토어에 가지 않고 즉시 회신한다 —
  StoreKit은 이미 구독 중이면 이벤트 없이 시스템 알럿만 띄워 60초 행이 걸렸다. 웹은 `timeout`/`store_timeout`을 "결과 미확인"으로 안내한다.

| 엔드포인트                                                             | 인증            | 용도                                    |
|-------------------------------------------------------------------|---------------|---------------------------------------|
| `GET /api/v1/shop-items`                                          | **비로그인 허용** (GET만) | 판매중 아이템 — 희귀도→가격→ID 순, 고정가·유저별 잠금 포함 |
| `POST /api/v1/shop-items/{id}/purchase`                           | 필요            | 구매 (다이아 차감 + 인벤토리 지급, 단일 트랜잭션)        |
| `GET /api/v1/user-items`                                          | 필요            | 인벤토리 조회                               |
| `POST /api/v1/user-items/{id}/equip`, `.../unequip`               | 필요            | 장착 / 해제                               |
| `GET /api/v1/diamonds/me`                                         | 필요            | 보유 다이아 잔액 (블루/핑크 분리)      |
| `GET /api/v1/diamond-bundles`                                     | **비로그인 허용** (GET만) | 판매중 핑크다이아 묶음상품 — 개수 오름차순 |
| `POST /api/v1/diamond-bundles/{id}/purchase`                      | 필요            | IAP 영수증 검증 + 핑크다이아 멱등 지급  |
| `GET /api/internal/shop-items`, `/api/internal/shop-purchases`    | Internal      | Admin 아이템 관리 · 구매이력         |
| `GET /api/internal/diamond-bundles`                               | Internal      | Admin 다이아 묶음상품 관리          |
| `GET /api/internal/diamond-payments`                              | Internal      | Admin 다이아 결제이력 조회 — 어드민은 `DIAMOND_PAYMENT_READ` 권한 필요. `user_id` 필터 지원 |
| `GET /api/internal/subscription-payments`                         | Internal      | Admin 구독 결제 이력 — 유저 상세 탭(`user_id`)과 결제이력 통합 페이지(닉네임·기간·플랫폼·플랜·이벤트 필터) 공용. `subscription_payment_history` append-only 원장(만료 엄격 연장 시에만 기록, verify·웹훅 이중 도착 자연 멱등). 가격은 iOS JWS + Android Orders API |
| `POST /api/internal/subscription-payments/reconcile`              | Internal      | Android 구독 원장을 Play 갱신 주문 연번(`..0`~최신)과 전수 대조 — 누락 갱신 백필·어긋난 행 정정, 구독 권한은 불변 (LUT-617). `user_id` 필수 |
| `POST/GET /api/internal/item-grants`, `DELETE .../{id}`           | Internal      | Admin 아이템 수동 지급/이력/회수 — 멱등(보유 시 no-op), 회수=인벤토리 삭제+이력 revoked 마킹, `ITEM_GRANTED` 푸시 |
| `POST /api/v1/shop/gifts`                                         | 필요            | 친구에게 아이템 선물 — 핑크 다이아만 차감, `Idempotency-Key` |
| `GET /api/v1/shop/gifts/received/unopened`, `POST .../{giftId}/open` | 필요         | 받은 선물(안 연 것, 최대 20개) · 선물 상자 열기 |
| `GET /api/internal/shop-gifts`, `.../restrictions`(+`POST`·`/{userId}/lift`·`/{userId}/logs`) | Internal | Admin 선물 내역 · 선물 제한 목록/수동 제한/해제/이력 (어드민 전달 LUT-889) |
| `POST /api/internal/diamond-payments/{purchaseId}/refund`         | Internal      | 다이아 결제 건 환불 처리 + 선물 회수 — 운영자 수동·스토어 알림 누락 대비 (LUT-887) |

**합산 차감**: 아이템 구매는 블루+핑크 합산 잔액에서 **블루(무상) 우선 소진**
(`UserDiamond.spendCombined`) — 유상 재화 환불 정산 관행. 원장(`diamond_history`)에 `pink_amount`로
유상 몫을 구분 기록, `balance_after`는 총잔액(블루+핑크) 의미로 통일.

**가격은 고정가 (2026-11-08)** — 어드민에 입력한 `shop_item.price` 가 곧 판매가이고 유저 레벨과 무관하다. 목록·상세 응답의
`price`·`effective_price`·`list_price` 는 **모두 같은 값**이고 구매(`ShopService.purchaseItem`)의 차감·잔액 부족(120605) 판정도 이 값이다.
LUT-348 의 등급 차이 할증(배수 1~8, 10단위 올림)은 없앴다 — 다이아를 사는 쪽은 대부분 낮은 레벨 유저라 실제로 돈을 쓰는 사람에게 웃돈을 받는 구조였고,
"등급에 도달하면 더 저렴해요" 안내가 구매를 미루게 했다. 세 필드를 지우지 않은 이유: 구앱 호환 + 나중에 할인 행사를 할 때 `list_price > effective_price` 로
취소선을 다시 쓴다(프론트는 그 조건에서만 취소선을 그린다). 가격 조정·이미 할증가로 산 유저 보상은 운영 몫(마이그레이션 없음).
`LevelRarityPolicy` 는 이제 레벨 → 등급 매핑(`fromLevel`: <3 COMMON, <10 UNCOMMON, <200 RARE, <500 EPIC, <900 LEGENDARY, 그 이상 MYTHIC)과
**잠금**(아래)에만 쓴다. 프론트(`shop-access.ts`)도 가격을 계산하지 않는다.

**잠금 (LUT-758 뒤에도 유지)** — 내 등급 이하는 전부 해금, 내 등급 위는 **각 섹션에서 가격이 가장 낮은 3개**(`DEFAULT_UNLOCK_COUNT`)만 해금.
"가장 낮은 가격" 순서는 어드민 입력가 `price` 로 정한다 — 어드민에서 가격을 바꾸면 열리는 3개도 바뀔 수 있다.
섹션 = **탭(`ShopTabGroup`: `WINGS`=BASIC·FULL / `ETC`=나머지) × 희귀도**. 희귀도만으로 세면 한쪽 탭의 해금 슬롯을 다른 탭
아이템이 가져가 특정 탭의 상위 등급이 통째로 잠겨 보인다. 목록 조회와 구매 재판정은 **같은 정렬(`SHOP_ORDER`)·같은 섹션 기준**을 써야 한다.

**장착 배타** — `ShopItemType.equipConflictTypes()`. BASIC(날개)과 FULL(전신)은 몸 영역을 공유해 상호 배타, 나머지는 타입 단위.

**동시성** — 다이아 차감은 `UserDiamond` 낙관적 락(`@Version`), 지급은 `uk_user_item` 유니크 제약이 방어. `ShopService`는
`UserItemService.grantItem`(중복 insert 흡수)과 달리 **중복을 실패로 처리**해 이중 차감을 막는다.

**비로그인 열람** — `userId == null`이면 보유 아이템 없음 + 레벨 1(COMMON)로 잠금을 판정한다. 가격은 레벨과 무관하다.

### 선물하기 (`gamificationservice/gift`)

핑크 다이아로 상점 아이템을 **친구에게** 선물한다. 다이아 잔액 이체는 없다(받는 사람은 아이템을 받는다). 어드민 전달·화면은 LUT-889, 웹은 별도 티켓.

- **정책**: 결제 재화는 **핑크만**(블루가 있어도 안 쓴다 — 부계정으로 모은 블루를 몰아주는 길을 막는다. `UserDiamond.spendPink`, 일반 구매의 `spendCombined` "블루 먼저" 와 다르다) · 대상은 수락된 친구, 어느 쪽이든 차단이면 불가 · 받는 사람이 이미 가진 아이템 불가 · **보내는 사람·받는 사람 둘 다에게 열린 아이템만**(상점과 같은 `LevelRarityPolicy.isLocked` 를 각자의 레벨 + 같은 `ShopService.rankInSection` 으로) · 가격은 상점 표시가(`ShopItemResponse.fixedPrice`) · 메시지 한 줄 40자(선택).
- **확인 순서 — 전부 차감 전**(`ShopGiftTxService.send`, 순서가 곧 화면에 먼저 보이는 사유): 키 형식 `121012` → (같은 키의 저장된 선물이 있으면 그대로 응답) → 자기 자신 `121010` → 받는 사람 없음·탈퇴·정지 `121011`(`getActiveUserIds`) → 보내는 사람 선물 제한 `121007` → 차단 `121002` → 친구 아님 `121001` → 판매 중 아님 `121015` → 메시지 길이 `121009`·금칙어 `121008` → 받는 사람 보유 `121003` → 보내는 사람 잠금 `121004` → 받는 사람 잠금 `121005` → 핑크 부족 `121006` → 환불된 결제의 핑크 `121019`. 그다음 핑크 차감(원장 `diamond_history.type = GIFT`) → 선물 행 → 핑크 출처 행 → 받는 사람 `user_item`(유니크 위반 = 그사이 보유 → `121003` 으로 전체 롤백) → 커밋 뒤 `GIFT_RECEIVED` 알림.
- **오류는 4xx**: `ShopGiftException`(`ShopGiftError` — 코드·문구 키·상태) → 선물 패키지 한정 `ShopGiftExceptionHandler`(`HIGHEST_PRECEDENCE`, 탑 `TowerExceptionHandler` 와 같은 구조 — 플랫폼은 `CustomException` 을 500 으로 바꾼다). `121001` 친구 아님 403 · `121002` 차단 403(**문구는 121001 과 같다** — 차단 사실 비노출) · `121003` 이미 보유 409 · `121004`·`121005` 잠금 403 · `121006` 핑크 부족 400 · `121007` 제한 계정 403 · `121008`·`121009` 메시지 400 · `121010` 자기 자신 400 · `121011` 유저 없음 404 · `121012` 키 형식 400 · `121013` 같은 키 처리 중 409 · `121014` 선물 없음 404 · `121015` 판매 중 아님 404 · `121019` 환불된 결제의 핑크 403. 어드민 내부 전용: `121016` 결제 건 없음 404 · `121017` 제한 중 아님 404 · `121018` 이미 제한 중 409.
- **멱등**: `Idempotency-Key`(선택, 영숫자·하이픈 8~64자) — `shop_gift` 유니크 `(sender_id, idempotency_key)`. 같은 키 재요청은 차감·지급 없이 저장된 선물로 응답(잔액은 지금 값), 동시에 오면 유니크에 진 쪽이 `121013`. 키가 없으면 매번 새 선물. 같은 유저의 다이아 지출이 겹쳐 `UserDiamond` 낙관적 락이 충돌하면 `ShopGiftService` 가 트랜잭션을 처음 시도를 포함해 3번까지 처음부터 다시 돌린다(LUT-504 와 같은 방식 — 핑크 출처도 다시 계산된다).
- **메시지 금칙어**는 탑 채팅과 같은 규칙 — 가리는 함수를 공용 `profanity/application/ProfanityMasker`(순수 함수)로 꺼냈고 `TowerChatModerationService` 도 그것을 부른다(탑 동작 그대로). LOW·MEDIUM 은 `**` 로 가려 저장, HIGH 는 거절. 원문은 저장하지 않는다.
- **핑크 출처 추적 `shop_gift_funding`** (`PinkFundingAllocator`, 상태 없는 선입선출 계산): 유저의 `diamond_bundle_purchase` 를 결제 순(시각, ID)으로 늘어놓은 것이 "핑크가 들어온 순서"(환불된 건 포함), `spentBefore` = 원장의 음수 `pink_amount` 합. 이번 선물의 핑크는 `[spentBefore, spentBefore + 가격)` 구간 → 겹치는 결제 건마다 겹친 양이 한 행, 결제 건 총합을 넘는 몫은 `purchase_id = NULL`(운영 지급 등 추적 불가). 일반 구매 경로는 건드리지 않는다(원장에 쓴 양이 이미 있다). ⚠ **핑크를 차감하는 새 경로를 만들면 반드시 `diamond_history.pink_amount` 를 음수로 남길 것** — 안 남기면 이 계산이 어긋난다(아바타 상점 구매 `DiamondService.spendForAvatar` 도 핑크에서 나간 양을 음수로 남긴다 — app `ShopGiftFlowIntegrationTest` 가 아바타 구매 뒤 선물의 출처가 그만큼 밀리는지 본다).
- **환불된 결제의 핑크로는 선물할 수 없다** (`121019`, 403): 이 선물의 핑크 출처(위 계산)에 이미 `REFUNDED` 인 결제 건이 **하나라도** 걸리면 거절한다. 환불 처리는 그 시점에 걸린 선물만 회수하고 끝나므로(잔액은 회수하지 않는다), 환불 뒤에 남은 핑크로 보낸 선물은 회수할 길이 없기 때문이다("결제 → 환불 → 남은 핑크로 선물" 우회). 그 핑크는 **본인 구매에는 쓸 수 있고**, 다 쓰여 출처 구간이 다음 결제 건으로 넘어가면 다시 선물할 수 있다(일반 구매도 같은 순서로 핑크를 쓴다). 결제 건으로 추적되지 않는 핑크(`purchase_id` NULL)는 막지 않는다.
- **보내기와 환불 처리는 같은 결제 건 행을 잠근다** — 보내기는 보낸 사람의 결제 건 전부(`DiamondBundlePurchaseRepository.findByUserIdForUpdate`, ID 오름차순), 환불 처리는 그 결제 건 한 건(`findByIdForUpdate`·`findByStoreTransactionIdForUpdate`)을 `PESSIMISTIC_WRITE` 로 읽은 뒤 판정한다. 환불이 먼저면 보내기는 기다렸다가 `REFUNDED` 를 읽어 `121019`, 보내기가 먼저면 환불은 기다렸다가 커밋된 출처를 보고 회수한다. 잠그지 않으면 보내기가 `PAID` 로 읽은 사이 환불이 "걸린 선물 없음" 으로 끝나 그 선물이 회수에서 빠진다(로컬 PostgreSQL 두 세션으로 양쪽 순서와 같은 유저의 보내기 둘(교착 없음)을 확인, 2026-12-02). **결제 건 상태를 보고 선물 가능 여부를 정하는 새 경로는 반드시 이 잠금을 거칠 것.** 가격 0 인 선물은 출처가 없어 잠그지 않는다.
- **환불 → 회수** (`DiamondRefundService` → `ShopGiftRevokeService`): 결제 건이 환불되면 그 결제 건이 funding 에 걸린 `DELIVERED` 선물을 전부 회수한다 — 받는 사람 `user_item` 삭제(장착 중이었으면 `ItemEquippedEvent(false)`, 관리자 회수와 같은 방식), 선물 `REVOKED`·`revoke_reason = REFUND`·`revoked_purchase_id`, 받는 사람에게 `GIFT_REVOKED` 알림. 보내는 사람 추가 차감 없음, 받는 사람은 회수 외 불이익 없음. 선물 하나가 결제 두 건에 걸쳤으면 먼저 환불된 건이 회수하고 나중 건은 건너뛴다(처음 기록 유지).
- **선물 제한** (`ShopGiftRestrictionService` = 규칙, `ShopGiftRestrictionAdminService` = 어드민 조회·요청 — `shop_gift_restriction` 유저당 1행 + `shop_gift_restriction_log` 이력): 보낸 사람의 **선물 관련 환불 건수**(그 사람의 선물 funding 에 걸린 결제 건 중 `REFUNDED`, 중복 없이)가 **2 이상이면 자동 제한**(`AUTO_REFUND`, 이미 제한 중이면 그대로). 운영자 수동 제한·해제는 사유 필수(`ADMIN`). 제한은 **보내기만** 막는다. 운영자가 푼 뒤 환불이 또 생기면 다시 제한된다. 행 생성은 `ON CONFLICT DO NOTHING` 후 재조회(LUT-719 방식). ⚠ **`ShopGiftRestrictionService`·`ShopGiftRevokeService`·`DiamondRefundService` 에 `UserQueryFacade` 를 주입하지 말 것** — 환불 처리가 구독 웹훅·자가 치유를 거쳐 `GamificationQueryFacadeService` 에서 닿는 자리라 빈 순환(유저 파사드 → 프로필 캐시 → 게이미피케이션 파사드 → 구독 → 환불 → 선물 제한 → 유저 파사드)으로 서버가 뜨지 않는다(app 컨텍스트 테스트가 잡는다). 닉네임·유저 존재 확인은 어드민 쪽 빈에서만.
- **알림**: `GIFT_RECEIVED`·`GIFT_REVOKED`(kernel `ShopGiftReceivedEvent`·`ShopGiftRevokedEvent`, ITEM 카테고리 = 항상 발송, 이동 `/mypage/inventory`). `referenceId` 는 아이템이 아니라 **선물 ID**(`reference_type = GIFT`) — 같은 아이템을 다시 선물받아도 알림이 간다. 선물 메시지는 문장 끝에 따옴표로 붙는다(`{2}`).
- **받은 선물 표시**: `GET /shop/gifts/received/unopened`(`opened_at` 이 NULL 인 `DELIVERED`, 최신 20개 — 회수된 선물은 빠진다) → `POST /shop/gifts/{giftId}/open`(받는 사람만, 멱등).
- **완전 삭제 스크립트**(`docs/scripts/delete_user`): `shop_gift`·`shop_gift_funding` 은 결제 기록처럼 **보존**(환불 회수의 근거 — 보낸 사람이 지워져도 환불 시 받는 사람 아이템을 회수해야 한다), `shop_gift_restriction`·`_log` 는 지운다.
- 통합 테스트 app `ShopGiftFlowIntegrationTest`(H2) — 쓴 핑크 합계·출처·환불 건수·내역 검색·행 잠금은 쿼리 안에 있어 Mockito 로 검증되지 않는다.

### 가입 보상 아이템 — 성장의 새싹 (LUT-593 → LUT-607, `experience/application/LevelRewardItemService`)

**회원가입 완료 직후**(`UserSignedUpEventListener`, 가입 트랜잭션 커밋 후 비동기 — 기본 칭호·기본 아이템과 같은 지점) **성장의 새싹**을 미착용으로 지급하고
`ITEM_GRANTED` 알림(딥링크 인벤토리)을 보낸다(LUT-607). 신규 가입 환영 모달의 확인 버튼이 인벤토리로 가므로 가입 직후 보여야 한다. 예전(LUT-593)의
"레벨 4 이하 → 5 이상" 레벨업 트리거와 `sprout-level` 설정은 제거됐다 — 클래스·설정·이벤트 이름의 `LevelReward` 는 그때 이름(플랫폼 이벤트 호환 유지).
`shop_item_id` 는 환경별(dev 6 / prod 15)이라 `app.level-reward.sprout-item-id`(config-repository)로 받고, 비어 있으면 미지급.
보유 중이면(구매·시즌 보상 포함) 지급·알림 모두 없음(`UserItemService.grantItem` null). 지급 실패는 가입을 막지 않는다(리스너가 단계별로 예외를 삼킨다).
기존 유저 보정은 SQL 레포 1.1.4 `V002`(user_db 비탈퇴 유저 → gamification_db, 이름 `'성장의 새싹'` 으로 id 해석·알림 없음) 몫.

## 아바타 아이템 (gamificationservice/avatar)

"내 아바타"는 몸이 있는 새 캐릭터다. 프로필 꾸미기 아이템(`shop_item`·`user_item`)과 **섞지 않는다** — 표가 따로다(`avatar_part` 부위 + `avatar_part_layer` 그림, Flyway gamification `V1_3_0_002`).
어드민 내부 API(`/api/internal/avatar/parts` — 등록·수정·삭제·판매 상태 + 그림 올리기, `/api/internal/avatar/palettes` — 색 목록, `/api/internal/avatar/bundles` — 묶음(한 벌), `/api/internal/avatar/level-rewards` — 레벨 보상 채우기, `/api/internal/avatar/stats`·`/api/internal/avatar/purchases` — 통계·구매 이력)의 요청·응답 필드와 오류 표(`1211xx`)는 [`docs/INTERNAL_API.md`](docs/INTERNAL_API.md) "아바타 아이템".
유저용 API(내 아바타 조회·저장, 남의 아바타 조회)는 아래 "유저의 아바타" 와 [`docs/FEATURES.md`](docs/FEATURES.md) "내 아바타". 다이아로 사는 길(상점 목록·부위 구매·묶음 구매)은 아래 "아바타 상점", 레벨로 받는 길은 아래 "아바타 레벨 보상", 탈퇴한 유저의 아바타는 아래 "아바타 — 탈퇴·완전 삭제". 유저 흐름·어드민 흐름을 한눈에 본 것과 **운영 배포 순서·배포 뒤 할 일**은 [`docs/FEATURES.md`](docs/FEATURES.md) "내 아바타"·"아바타 운영 배포".

- **그림 규격**: 그림 한 장은 **캔버스 전체 크기**(`avatar.part.canvas-width`·`canvas-height`, 기본 391x300)의 투명 배경 PNG 다. 그 부위만 그리고 나머지는 투명하다 — 자리 값이 없고 같은 캔버스를 포개면 맞는다. 그래서 그림 행에는 좌표가 없고 (성별, 방향, 겹치는 자리)마다 한 장이다.
- **그림의 보이는 범위 `content_bounds`** (`avatar_part_layer.content_left·top·right·bottom`, Flyway gamification `V1_3_0_005` — NULL 허용): 그 그림에서 보이는 픽셀(알파 > 0)이 있는 범위(캔버스 좌표, 양끝 포함). 웹이 목록 칸에 그 부위만 잘라 크게 보여 주는 데 쓴다(모자·신발이 점처럼 작게 보이지 않게). **모든 아바타 응답의 그림 객체에 `content_bounds`(`{left, top, right, bottom}` 또는 null — 키는 늘 싣는다)** 가 나간다: 어드민 아이템 응답의 `layers[]`, 내 아바타의 `parts[].layers[]`·`render.*[]`, 남의 아바타의 `render.*[]`, 상점 목록. 요청에서는 받지 않는다.
  채우는 곳은 어드민 등록·수정 하나다(`AvatarLayerBoundsMeasurer.fillMissing`) — **범위가 비어 있는 그림만** 저장소에서 파일을 다시 읽어(`AvatarImageStorageService.read` — 로컬 파일 / S3 getObject) 그림 올리기와 같은 검사기로 잰다. 새 그림·주소가 바뀐 그림(`AvatarPartLayer.changeImageUrl` 이 범위를 비운다)·예전에 재지 못한 그림이 여기에 든다. 범위가 이미 있는 그림은 읽지 않는다.
  **읽기·재기에 실패해도 아이템 저장은 성공한다**(범위는 NULL, warn 로그 — 웹은 캔버스 전체로 본다). 이 칸이 생기기 전에 등록한 그림도 NULL 이다 — 어드민에서 그 아이템을 다시 저장하면 채워진다(백필 API 는 없다).
- **enum 이 규칙을 가진다**: `AvatarSlot`(부위 — 등록할 수 있는가 `open`, 허용하는 자리) · `AvatarLayerPosition`(겹치는 자리 — 선언 순서가 뒤 → 앞, 겹치는 순서 숫자 `zOrder`, 입히는 색 `tint`). 응답의 그림마다 `z_order`(화면은 이 값으로 정렬해 그린다)와 `tint`(피부색을 입히는 `BODY` 만 `"SKIN"`, 아니면 null — **키는 늘 싣는다**, 요청에서는 받지 않는다)가 나간다.
  부위를 열 때는 `open` 만 바꾸고, `zOrder` 숫자는 DB 에 저장하지 않아(자리 이름만) 사이에 자리를 끼워도 마이그레이션이 없다(enum 칸에 CHECK 제약 없음). **부위 값을 더하면 `AvatarPartRepository.SLOT_ORDER`(목록 정렬 CASE 식)에도 같은 순서로 더한다** — 빠지면 오류 없이 그 부위만 목록 맨 뒤로 간다(`AvatarPartRepositorySlotOrderTest`).
- **규칙은 서버가 판정한다** (`AvatarPartRule` 순수 함수 + `AvatarPartAdminService`): 부위는 등록 뒤 못 바꾼다 · 얻는 방법에 쓰이지 않는 값은 NULL 로 저장(`AvatarPart.changeAcquire`) · 판매 상태는 `DRAFT → ON_SALE`, `ON_SALE ↔ ENDED` 만 · 판매한 적 있는 아이템은 무료 → 유료로 못 바꾸고 지울 수도 없다 · `ON_SALE` 로 바꿀 때와 `ON_SALE` 인 아이템을 수정할 때 판매 조건(이름 ko·en, 성별 × 방향 네 조합의 그림, 가격·획득 레벨)을 본다.
  이 판정들은 "지금 상태"를 보므로 **수정·삭제·판매 상태 변경은 그 행을 잠그고 읽는다**(`findByIdForUpdate`) — 아이템을 고치는 새 경로도 이 조회를 쓸 것.
- **그림 목록은 "통째로 바꾸기"지만 지우고 다시 넣지 않는다** (`AvatarPart.replaceLayers`): 같은 (성별, 방향, 자리)는 그 행의 주소만 바꾸고, 빠진 행만 지우고, 새 것만 넣는다. Hibernate 는 flush 때 INSERT 를 DELETE 보다 먼저 보내서, 같은 키를 지우고 새로 넣으면 유니크 제약(`uk_avatar_part_layer`)에 걸린다.
- **그림 올리기** (`AvatarPartImageService` → `AvatarPartImageInspector`): `@ModerateImage` 가 없는 어드민 업로드라 형식을 직접 본다 — 용량 → PNG(파일 헤더) → 캔버스 크기(**헤더만 읽어 견주고, 맞을 때만 픽셀을 푼다** — 용량은 작아도 픽셀 수가 큰 그림으로 메모리를 채우지 못하게) → 알파 채널 → 네 모서리가 투명 → 보이는 픽셀이 있음.
  저장은 prod S3 `avatar/part/{uuid}.png`, 그 외 로컬 `uploads/avatar/part/`(절대 주소는 `app.upload.avatar-image.public-base-url` — 기본값이 탑 이미지의 값을 따라가 config 추가 없음). 아이템에는 **발급한 주소만** 붙일 수 있고, 판정은 접두어 + `{uuid}.png` 한 단계까지 본다(`AvatarImageFiles.isIssued` — 접두어만 보면 `…/part/../x.png` 가 통과한다).
- **안 쓰게 된 그림 파일은 커밋 뒤에 지운다** (`AvatarStoredFileCleaner`, 탑 `TowerStoredFileCleaner` 와 같은 방식): 어느 아이템도 쓰지 않게 된 파일만, 롤백되면 지우지 않고, 정리 중의 오류는 요청을 실패시키지 않는다. 올리고 아이템에 붙이지 않은 파일은 남는다.
- **거절은 4xx** (`AvatarException`·`AvatarError` → `AvatarExceptionHandler`, 아바타 패키지 한정 `HIGHEST_PRECEDENCE` — 선물 `ShopGiftExceptionHandler` 와 같은 구조). 요청 검증·본문 형식·쿼리/경로 값의 형식 오류·파일 파트 없음도 이 핸들러가 400 으로 낸다(플랫폼은 뒤 둘을 500 으로 낸다 — `AvatarExceptionHandlerPrecedenceTest` 가 플랫폼 핸들러와 함께 올려 확인).
  어드민 화면은 넘겨받은 문구를 그대로 보여 주므로 값(틀린 필드·기대 크기·모자란 항목)을 문구 안에 넣고 인자는 **문자열**로 넘긴다(app `AvatarErrorMessageTest` — 모든 코드 × 5개 언어).
- 목록·상세는 캐시에 담지 않는다. 목록 JPQL·그림 목록 바꾸기·커밋 뒤 파일 삭제·실제 컨텍스트의 4xx 는 app `AvatarPartAdminIntegrationTest`(H2, 실제 파일)가 본다.
- **색 목록** (`avatar_palette`, Flyway gamification `V1_3_0_003` — `/api/internal/avatar/palettes`, `AvatarPaletteAdminService`): 유저가 아바타에 고를 수 있는 색을 종류(`AvatarPaletteType` — 지금 쓰는 것은 피부색 `SKIN`, `HAIR`·`EYE` 는 값만 잡아 둔 것이라 저장하면 400)마다 순서대로 둔다. 부위·그림과 묶지 않는다. 유저의 아바타는 색을 **행 ID** 로 가리키므로 색을 고칠 때는 행을 두고 값만 바꾼다.
  - 저장은 그 종류의 목록을 **통째로 바꾼다**(목록 순서 = `sort_order`, `id` 있음 = 고침·없음 = 새 색·빠짐 = 삭제). `(palette_type, color)` 유니크 제약은 문장마다 바로 검사되고 Hibernate 는 flush 한 번에 INSERT → UPDATE → DELETE 순으로 보내므로, 서비스가 **① 삭제 ② (다른 행의 색으로 가는 수정이 있으면) 색이 바뀌는 행을 임시 값 `~0`·`~1`… 으로 ③ 색·순서 수정 ④ 추가**를 따로 flush 한다 — 안 그러면 두 색 맞바꾸기·지운 색 다시 쓰기·비운 색을 새 행이 쓰기가 제약에 걸린다. 그래서 `color` 칸에 형식 CHECK 제약을 두지 않았다. **이 순서를 한 flush 로 합치지 말 것**(app `AvatarPaletteAdminIntegrationTest` 가 그냥 맞바꾸면 제약에 걸리는 것까지 대조로 본다).
  - **"그 색을 쓰는 유저 수"는 `AvatarPaletteUsageReader` 하나가 답한다**(응답 `in_use_count` 와 "쓰는 유저가 있는 색은 지울 수 없다" 409 `121136`). 구현 `UserAvatarPaletteUsageReader` 가 유저의 아바타 표에서 그 색을 피부색으로 고른 유저를 센다(`user_avatar.skin_palette_id`). 색을 가리키는 표를 더하면 이 구현에 더한다(구현은 하나만 둔다, 색 목록 서비스는 그대로).
    운영 DB 는 외래 키(`ON DELETE SET NULL`)가 한 번 더 받친다 — 검사를 비켜 지워진 색은 그 색을 고른 유저의 피부색만 비운다(색 없이 그린다).
  - 오류는 같은 `AvatarError` 의 `12113x`. 목록은 캐시에 담지 않고, 저장은 그 종류의 행을 잠그고 읽는다(`findByPaletteTypeForUpdate` — 목록이 비어 있을 때는 잠글 행이 없어 겹친 두 저장 중 하나가 유니크 제약으로 실패할 수 있다).

### 유저의 아바타 (`UserAvatarService`·`UserAvatarReader`)

표 셋(Flyway gamification `V1_3_0_004`): `user_avatar`(유저당 1행 — 성별·피부색·`version`) · `user_avatar_slot`(지금 입은 부위, 슬롯마다 한 행) · `user_avatar_part`(가진 부위 — 얻은 길 `AvatarAcquireSource` PURCHASE·BUNDLE·LEVEL·ADMIN. 구매·묶음 구매·레벨 보상이 넣는다). 응답 모양·오류 표는 `docs/FEATURES.md` "내 아바타".

- **API**: `GET /api/v1/avatar/me`·`PUT /api/v1/avatar/me`(로그인) · `GET /api/v1/avatars/{userId}`(**비로그인 허용** — `SecurityConfig` GET permitAll + `@CurrentUser(required = false)`, `SecurityConfigPublicEndpointTest` 등록). 응답은 **키를 늘 모두 싣는다**(값이 null·빈 배열이어도 — 웹이 이 모양으로 화면을 만들었다. 응답 DTO 에 NON_NULL 을 걸지 말 것, `UserAvatarResponseJsonTest` 가 막는다). 캐시에 담지 않는다.
- **누가 무엇을 가졌는가**: 기본 제공 부위(`acquire_type = DEFAULT`)는 판매 중·판매 끝이면 **모든 유저가 가진 것**으로 보고 보유 행을 만들지 않는다(`AvatarOutfitRule.ownedByEveryone`). 그 밖의 부위는 `user_avatar_part` 행이 있어야 가진 것이다. 준비 중(`DRAFT`) 부위는 유저에게 없는 부위다.
- **기본 구성·`available`** (`AvatarOutfitRule.defaults`·`available` — 순수 함수 한 곳): 성별마다 슬롯별로 **기본 제공 + 판매 중** 부위 중 `sort_order` 가 가장 작은 것(같으면 ID, 그 성별의 정면·옆모습 그림이 있는 것만 — 그 성별 그림 또는 공용). 응답 `defaults{MALE, FEMALE}` 가 이것이다.
  `available` = 남·녀 **각각**의 기본 구성에 몸·상의·하의가 모두 있다. **뜻은 "새로 만들 수 있는가" 하나뿐이다** — 어드민이 기본 부위를 등록하기 전에는 false 이고 웹이 아바타 입구를 보여 주지 않는다. 이미 만든 아바타를 보여 주는 것(내 것·남의 것)과 저장할 때의 검사는 이 값을 보지 않는다(서버는 보낸 구성만 검사한다).
- **저장은 통째로** (`PUT` — 부분 저장 없음, 보낸 것이 전부): 상의·하의는 꼭 있어야 하고, 몸·머리카락은 보내면 다른 슬롯처럼 검사해 저장하고 안 보내면 저장하지 않는다(웹은 처음 만들 때 `defaults[성별]` 을 몸·머리카락까지 보낸다). 성공하면 `version` 이 1 오르고 응답은 조회와 같은 모양이다.
  검사 순서(`AvatarOutfitRule.parseGender`·`validateOutfit` → 피부색): 성별 `121141` → 같은 슬롯 두 번 `121143` → 아직 쓰지 않는 슬롯 `121144` → 상의·하의 비움 `121145` → 슬롯마다 없는 부위·준비 중 `121146`(404) → 그 슬롯용이 아님 `121147` → 가지지 않음 `121148`(403) → 그 성별 그림 없음 `121149` → 피부색 목록에 없는 색 `121142`. 하나라도 걸리면 아무것도 바꾸지 않고 `value` 에 걸린 슬롯·부위를 싣는다. 판매가 끝났어도 가진 부위·기본 제공 부위는 입을 수 있다.
  성별을 바꿀 때 서버는 입은 부위를 고쳐 주지 않는다 — 새 성별의 그림이 없는 부위가 섞여 있으면 `121149` 로 거절하고, 그런 부위를 기본 부위로 바꿔 보내는 것은 웹이 한다.
- **그릴 그림 `render`** (`AvatarRenderer.render` — 순수 함수): 입은 부위마다 그 방향의 그림 중 그 성별 그림을, 같은 자리에 그 성별 그림이 없을 때만 공용 그림을 골라 `z_order` 오름차순(같으면 부위 ID)으로 준다. 화면은 받은 순서대로 포갠다. `tint: "SKIN"` 인 그림에는 피부색을 곱하기(multiply)로 입힌다(피부색이 null 이면 입히지 않는다).
  **만든 아바타가 색을 고르지 않았으면(또는 고른 색이 색 목록에서 빠졌으면) 응답의 `skin_color` 를 색 목록의 첫 색으로 채운다**(`UserAvatarReader.skinColorOf`·`publicSkinColorOf` — 내 아바타 조회·저장 응답·남의 아바타 모두. 몸 그림은 색을 입히는 전제의 회색조 그림이라 색이 없으면 회색 몸이 그대로 보인다). 응답에서만 채우고 저장된 값(`skin_palette_id` NULL)은 바꾸지 않는다 — 그래서 색 목록의 "쓰는 유저 수"에는 세지 않는다. 색 목록이 비었으면 null, 만들지 않은 사람의 `skin_color` 도 null.
  **고르지 않은 몸·머리카락은 채워서 그린다**(`AvatarOutfitRule.fills`): 그 성별 그림이 있는 기본 제공 부위 중 **판매 중을 먼저**, 없으면 판매 끝난 것에서 `sort_order` 가 가장 작은 것. 채울 부위가 없으면 그 슬롯만 빼고 그린다. `defaults`(판매 중만)와 다르다 — 기본 몸의 판매가 끝나도 이미 만든 아바타가 몸 없이 그려지면 안 된다. 응답 `slots` 는 저장한 그대로라 채운 부위가 없다.
- **행 만들기와 겹친 저장**: `user_avatar` 행은 처음 저장할 때 `UserAvatarCreator`(별도 트랜잭션 + `ON CONFLICT DO NOTHING`)가 **빈 채로(`version 0`)** 만들고, 같은 요청이 그 행을 잠근 뒤(`findByUserIdForUpdate`) 채운다 — 같은 유저의 첫 저장이 겹쳐도 예외 없이 차례로 반영된다. 그래서 **`version 0` 인 행은 "만들지 않은 유저"** 다(`UserAvatar.isConfigured` — 조회는 늘 이 판정을 거친다. 저장이 중간에 실패하면 빈 행만 남고, 다음 저장이 채운다). 행은 검사를 모두 통과한 뒤에 만든다(거절된 요청은 빈 행도 남기지 않는다).
  입은 부위는 지우고 다시 넣지 않는다(`UserAvatar.save` — 같은 슬롯은 그 행의 부위만 바꾸고, 빠진 슬롯만 지우고, 새 슬롯만 넣는다. 그림 목록과 같은 까닭으로 `uk_user_avatar_slot` 에 걸린다).
  고른 피부색은 **함께 쓰는 잠금**으로 읽는다(`AvatarPaletteRepository.findByIdForShare`) — 어드민의 색 목록 저장(그 종류의 행을 잠근다)과 차례가 맞아, 어드민이 먼저면 유저는 "없는 색" `121142`, 유저가 먼저면 어드민은 "쓰는 색" `121136` 으로 끝난다. 잠그지 않으면 검사와 저장 사이에 색이 지워져 유저의 저장이 외래 키 오류(500)로 끝난다.
- **남의 아바타**: 그릴 것만 준다(가진 부위·색 목록 없음). `configured: false`(200)로 답하는 경우 = 아바타 행이 없는 유저(없는 유저 포함)·빈 행뿐인 유저 · **로그인한 내가 차단한 유저**(`UserQueryFacade.getBlockedUserIds` — 내가 차단한 경우만, 차단당한 쪽에는 그대로 보인다. 차단 목록을 읽지 못하면 아바타를 주지 않는다). 탈퇴한 유저도 `configured: false` 다 — 탈퇴 때 아바타 구성을 지운다(아래 "아바타 — 탈퇴·완전 삭제").
  쿼리는 아바타+입은 부위 1번, 부위+그림 1번(`AvatarPartRepository.findWearableWithLayers` — 기본 제공 부위 + 요청한 ID 를 그림과 함께), 피부색 1번(고른 색, 고르지 않았으면 첫 색).
- 테스트: 규칙 `AvatarOutfitRuleTest`·`AvatarRendererTest`, JSON 모양 `UserAvatarResponseJsonTest`, 실제 DB app `UserAvatarFlowIntegrationTest`(H2 — 처음 저장 → 다시 저장 → 성별 바꾸기 → 남의 아바타·차단 → 쓰는 색 삭제 409 → 겹친 첫 저장 → 실제 컨텍스트의 4xx·요청 언어 문구).

### 아바타 상점 (`AvatarShopService`·`AvatarCatalogReader`·`AvatarPurchaseService`·`AvatarPurchaseTxService`)

다이아로 아바타 부위를 한 개씩, 또는 묶음(한 벌)으로 산다. 선물 대상이 아니고 산 것은 되돌릴 수 없다. 응답 모양·오류 표는 `docs/FEATURES.md` "아바타 상점". 묶음은 아래 "아바타 묶음".

- **API**: `GET /api/v1/avatar/catalog?slot=`(**비로그인 허용** — `SecurityConfig` GET permitAll + `@CurrentUser(required = false)`, `SecurityConfigPublicEndpointTest` 등록) · `POST /api/v1/avatar/parts/{partId}/purchase`·`POST /api/v1/avatar/bundles/{bundleId}/purchase`(로그인, 본문 없음, 헤더 `Idempotency-Key` 선택). 목록은 `AvatarShopService.getCatalog` 가 빠진 레벨 보상을 채운 뒤(로그인한 사람만 — 아래 "아바타 레벨 보상") 읽기 전용 `AvatarCatalogReader` 에 맡긴다. 캐시하지 않는다(쿼리: 부위+그림 1번 `AvatarPartRepository.findCatalogWithLayers`, 피부색 목록 1번, 로그인했으면 가진 부위 1번·레벨 1번). 응답의 `palettes`(`{SKIN: [{id, color}]}` — 내 아바타 응답과 같은 모양·같은 순서)는 입혀 보기용이다: 비로그인·아바타를 만들지 않은 사람은 첫 색으로 몸을 물들인다.
- **규칙은 한 곳** (`AvatarShopRule` 순수 함수 — 목록의 표시와 구매의 판정이 같은 함수를 쓴다): `owned`(기본 제공 부위는 모두가 가졌고 그 밖은 `user_avatar_part` 행) · `listed`(판매 중인 부위 전부 + 가진 부위는 판매가 끝났어도, 준비 중은 없음) · `locked`(`PURCHASE` 이고 내 레벨 < `required_level`, 비로그인은 레벨 1) · `purchasable`(로그인·`PURCHASE`·판매 중·가지지 않음·잠기지 않음 — 다이아가 모자란지는 넣지 않는다, 웹이 잔액과 견준다). 레벨은 `UserExperienceService.getUserLevel`.
  응답의 `price`·`required_level` 은 `PURCHASE` 부위만, `acquire_level` 은 `LEVEL` 부위만 싣고 그 밖은 null 이다(키는 늘 있다). 레벨 획득 부위의 레벨은 잠금이 아니다("그 레벨이 되면 받는다").
- **구매의 확인은 전부 차감 전**이고 순서가 곧 화면에 먼저 보이는 사유다(`AvatarPurchaseTxService.purchasePart`): 키 형식 `121150` → (같은 키의 저장된 구매가 있으면 차감 없이 그 값과 **지금** 잔액으로 응답) → 없는 부위·준비 중 `121152`(404) → 판매 끝 `121153` → 다이아로 사는 종류가 아님 `121154` → 이미 가짐 `121155`(409, `value.owned`) → 레벨 부족 `121156`(403, `value.required_level`·`level`) → 다이아 부족 `121157`(400, `value.shortage`·`price`·`balance`). **웹은 코드 번호가 아니라 `value` 의 키로 화면을 가른다** — 이 키를 바꾸지 말 것.
  문구에 들어가는 숫자(필요한 레벨·모자란 개수)는 문자열 인자로 넘긴다.
- **한 트랜잭션**: 구매 기록(`avatar_purchase` — 먼저 넣어 ID 를 얻는다) → 다이아 차감 + 원장(`DiamondService.spendForAvatar` — **블루 먼저, 모자란 만큼 핑크**. 프로필 상점 구매와 같은 `UserDiamond.spendCombined`. 원장 타입 `AVATAR_SHOP`, `source_id` = **구매 기록 ID**, `pink_amount` = −핑크에서 나간 양) → 구매 기록에 블루·핑크에서 나간 양 적기 → 보유 행(`user_avatar_part`, `PURCHASE`·`paid_price`). 하나라도 실패하면 전부 되돌아간다.
- **두 번 결제되지 않게 하는 것은 유니크 제약 둘**이고, 진 쪽은 500 이 아니라 409 다: 같은 키가 겹치면 `avatar_purchase (user_id, idempotency_key)` 가 한 건만 통과시키고 진 쪽은 `121151`(`value.in_progress`), 키 없이 두 번 누르면 `uk_user_avatar_part` 가 한 건만 통과시키고 진 쪽은 `121155`. 같은 유저의 다이아 지출이 겹쳐 `UserDiamond` 낙관적 락이 충돌하면 `AvatarPurchaseService` 가 처음 시도를 포함해 3번까지 처음부터 다시 돌린다(선물하기와 같은 구조 — 다시 돌 때는 확인부터 다시 한다).
  다른 것을 살 때 쓴 키를 다시 쓰면 저장된 구매를 그 부위의 결과로 돌려주지 않고 `121150` 으로 거절한다.
- **구매 기록 `avatar_purchase`**(Flyway gamification `V1_3_0_005`): 한 번 결제에 한 행 — `part_id`(묶음 구매면 NULL)·`bundle_id`(부위 하나를 샀으면 NULL)·`price`(낸 값)·`blue_spent`·`pink_spent`·`idempotency_key`. 구매로 얻은 보유 행은 `user_avatar_part.purchase_id` 로 이 행을 가리킨다(낱개·묶음 모두 — 같은 키의 재요청에 "그때 새로 받은 부위"를 돌려주는 데 쓴다). 구매 이력·통계가 읽는 표다. 탈퇴 때는 남기고, 완전 삭제 스크립트는 보유 행(`user_avatar_part`)을 구매 기록보다 먼저 지운다(`purchase_id` 외래 키 — 아래 "아바타 — 탈퇴·완전 삭제").
- **구매 알림** `AVATAR_PART_PURCHASED`(ITEM 카테고리 — 항상 발송): 커밋 뒤 kernel `AvatarPartPurchasedEvent`(이름 5개 언어) → `NotificationEventListener.handleAvatarPartPurchased` 가 받는 사람 언어의 등록된 이름으로 문장을 만든다. `referenceId` = 구매 기록 ID. **누르면 받는 사람 프로필의 '내 아바타' 탭** `/profile/{받는 사람 userId}?tab=avatar` — 링크 패턴이 `/profile/{1}?tab=avatar` 라 문구 인자의 두 번째(`{1}`)로 받는 사람 유저 ID 를 넘긴다(문구에는 쓰지 않는다). 사지 않고 받은 부위의 알림 `AVATAR_PART_GRANTED` 는 레벨 보상이 낸다(아래 "아바타 레벨 보상"). 부위 하나를 받았을 때의 kernel `AvatarPartGrantedEvent`(`referenceId` = 부위 ID, 리스너는 `fallbackExecution`)는 이벤트·리스너만 있고 아직 내는 곳이 없다(운영 지급이 쓴다).
- **두 구매는 뼈대가 같다** (`AvatarPurchaseTxService` 의 `begin`·`pay`·`grant` — 부위 구매와 묶음 구매가 함께 쓴다): 구매 기록 → 차감 + 원장 → 보유 행 → 알림 이벤트. 새 구매 종류를 더하면 이 셋을 다시 쓸 것(구매 기록·원장·보유 행을 따로 쓰는 길을 새로 만들지 않는다).
- 테스트: 규칙 `AvatarShopRuleTest`, 구매 `AvatarPurchaseTxServiceTest`·`AvatarPurchaseServiceTest`, 실제 DB app `AvatarShopFlowIntegrationTest`(H2 — 구매 → 보유·잔액·원장·구매 기록 → 입고 저장 → 같은 키 재요청 → 키 없이 다시 사면 409 → 레벨 잠금·다이아 부족 → 겹친 구매 세 가지 → 구매 알림).

### 아바타 묶음 — 한 벌 (`AvatarBundleAdminService`·`AvatarBundleRule`)

묶음은 부위 여러 개를 한 번에 사는 상품이다. 표 둘(Flyway gamification `V1_3_0_006`): `avatar_bundle`(이름·설명 5개 언어, `price` = 묶음 가격, 판매 상태, 정렬 순서) · `avatar_bundle_part`(든 부위, 유니크 `(bundle_id, part_id)`). 어드민 API 의 요청·응답·오류 표는 `docs/INTERNAL_API.md` "아바타 묶음", 유저 쪽은 `docs/FEATURES.md` "아바타 상점".

- **어드민** `/api/internal/avatar/bundles`(목록·등록·상세·수정·삭제·판매 상태 — 아바타 아이템과 같은 틀): 판매 상태 전환과 "준비 중만 지울 수 있다"는 부위와 같다. 수정·삭제·판매 상태 변경은 그 행을 잠그고 읽는다(`findByIdForUpdate`).
  - **담을 수 있는 부위**(`AvatarBundleRule.validateParts`, 저장할 때): 10개까지 `121161` · 같은 부위 두 번 `121162` · 없는 부위 `121163` · 다이아 구매(`PURCHASE`) 부위만 `121164` · 슬롯마다 하나 `121165`(`value.part_ids`). 준비 중인 부위도 준비 중인 묶음에는 담을 수 있다.
  - **든 부위가 2개 미만인 것은 저장을 막지 않는다** — 판매 조건이다. `ON_SALE` 로 바꿀 때와 판매 중인 묶음을 수정할 때 `missingForSale` 을 본다(400 `121167`, `value.missing`: `NAME_KO`·`NAME_EN`·`PRICE`·`PARTS`·`PARTS_ON_SALE` — 뒤의 것은 `value.part_ids` 에 그 부위들).
  - 든 부위는 지우고 다시 넣지 않는다(`AvatarBundle.replaceParts` — 그대로인 부위의 행은 두고, 빠진 것만 지우고, 새 것만 넣는다. 그림 목록과 같은 까닭으로 `uk_avatar_bundle_part` 에 걸린다).
  - **묶음에 든 부위는 지울 수 없다**(`AvatarPartAdminService.delete` — 409 `121169`, `value.bundle_ids`. 먼저 묶음에서 뺀다). 판매 중인 묶음에 든 부위를 판매 끝으로 바꾸는 것은 막지 않는다.
- **"팔 수 있는 부위"는 한 곳** (`AvatarBundleRule.sellable` — 판매 중인 다이아 구매 부위): 어드민의 판매 조건·상점 목록·묶음 구매가 같은 함수를 쓴다. **든 부위 중 하나라도 팔 수 없으면**(판매가 끝남, 묶음에 담은 뒤 얻는 방법이 바뀜) 그 묶음은 상점 목록에서 빠지고 살 수 없다(400 `121171`) — 묶음의 판매 상태 값은 그대로라 어드민 응답의 `parts[].sale_status` 로 까닭을 본다.
- **상점 목록의 `bundles[]`** (`AvatarCatalogReader`): 판매 중인 묶음 중 든 부위가 모두 팔 수 있는 것만, `sort_order` → `id` 순. `my_price` = 묶음 가격 − **이미 가진 부위의 낱개 가격**(0 아래로는 안 내려간다, `AvatarBundleRule.myPrice` — 비로그인은 묶음 가격). `locked` = 든 부위 중 하나라도 내 레벨이 모자람, `purchasable` = 로그인·다 가지지 않음·잠기지 않음. **묶음에 든 부위는 `slot` 필터와 상관없이 `parts` 에 실린다**(웹이 `part_id` 로 그림을 찾는다). 쿼리는 묶음+든 부위 1번이 더해진다.
- **묶음 구매** (`AvatarPurchaseTxService.purchaseBundle`): 확인 순서 — 키 형식 `121150` → (같은 키의 저장된 구매) → 없는 묶음·준비 중 `121170`(404) → 판매 중이 아님·든 부위 중 팔 수 없는 것이 있음 `121171` → 모두 가졌다 `121172`(409, `value.owned`) → 든 부위 중 레벨 부족 `121156`(`value.required_level` = 가장 높은 것) → 다이아 부족 `121157`(`value.price` = 내가 낼 값). 낼 값은 그 순간 다시 계산한 `my_price` 이고, **0 이면 잔액과 상관없이 지급한다**(원장에는 0 인 행이 남는다 — 프로필 상점·선물의 "가격 0" 과 같은 관례).
  아직 안 가진 부위만 보유 행을 만든다(`acquire_source = BUNDLE`, `paid_price` NULL — 값은 구매 기록에, `purchase_id` = 그 구매 기록). 응답 `granted_part_ids` = 이번에 새로 받은 부위. 알림은 `AvatarPartPurchasedEvent` 를 묶음 이름으로 한 번(`partId` null).
- **묶음과 그 안의 낱개를 동시에 사는 경우**: 보유 행의 유니크 제약(`uk_user_avatar_part`)이 한 부위를 두 번 사는 것을 막는다. 낱개 구매가 진 쪽이면 "이미 보유" 409, **묶음 구매가 진 쪽이면 "이미 보유"로 끝내지 않고 처음부터 다시 돈다**(`AvatarPurchaseConflictException` → `AvatarPurchaseService.withRetry` — 그사이 갖게 된 부위를 뺀 값으로 다시 계산해 나머지만 산다. 트랜잭션이 통째로 되돌아가 이중 차감이 없다). 세 번 모두 겹치면 "처리 중" 409 `121151`.
- 테스트: 규칙 `AvatarBundleRuleTest`, 어드민 `AvatarBundleAdminServiceTest`, 실제 DB app `AvatarBundleFlowIntegrationTest`(H2 — 등록 → 판매 → 목록 → 낱개 하나 구매 → 낼 값 줄어듦 → 묶음 구매 → 다시 사면 409 → 든 부위 판매 끝 → 묶음에 든 부위 삭제 409 → 묶음과 낱개 동시 구매).

### 아바타 레벨 보상 (`AvatarLevelRewardTxService`·`AvatarLevelRewardService`·`AvatarLevelRewardBackfillService`)

부위에 "획득 레벨"(`acquire_type = LEVEL`·`acquire_level`)을 적으면 그 레벨이 된 유저는 그 부위를 무료로 받는다. 레벨은 내려가지 않으므로 준 부위를 거두는 길은 없다. 새 표·새 칸은 없다(보유 행 `user_avatar_part` 에 `acquire_source = LEVEL`, `paid_price`·`purchase_id` NULL). 응답·운영 절차는 `docs/FEATURES.md` "아바타 레벨 보상".

- **지급 규칙은 한 곳** `AvatarLevelRewardTxService.grantMissing(userId, level, notify)`: **판매 중(`ON_SALE`)인 레벨 획득 부위 중 `acquire_level ≤ 유저 레벨`이고 아직 안 가진 것을 모두** 준다(준비 중·판매 끝 부위는 주지 않는다). 보유 행은 `ON CONFLICT DO NOTHING` 으로 넣고(`UserAvatarPartRepository.insertIfAbsent`) **실제로 새로 들어간 부위만** 돌려준다 — 몇 번 불러도 결과가 같고, 같은 지급이 겹치면 한쪽만 그 부위를 받은 것으로 돌려받는다. 대상을 고르는 조건은 `AvatarPartRepository.MISSING_LEVEL_REWARD` 하나를 두 쿼리가 함께 쓴다. **레벨 보상을 주는 새 경로를 만들면 이 메서드를 부를 것.**
- ⚠ **늘 새 트랜잭션(`REQUIRES_NEW`)으로 돈다.** 레벨업 리스너는 경험치 트랜잭션의 **커밋 뒤 콜백 안**에서 부르는데, 거기서 그냥 `@Transactional` 로 쓰면 이미 끝난 트랜잭션에 합류해 **오류 없이 저장되지 않는다**(커밋이 다시 일어나지 않는다). 읽기 전용 트랜잭션에 합류해도 같다. 커밋 뒤 콜백 안에서 DB 에 쓰는 리스너를 새로 만들 때도 같다. 대가: 레벨업 한 번이 잠깐 gamification 연결을 둘 쓴다(끝난 트랜잭션의 연결은 콜백이 끝나야 돌아간다 — 풀 10). 리스너를 `@Async` 로 바꾸면 연결은 하나지만, 지급이 응답 뒤로 밀려 그사이 "읽을 때 채우기"가 먼저 넣으면 알림이 나가지 않는다 — 그래서 동기로 뒀다.
- **세 경로**
  - **레벨업 때** — `AvatarLevelRewardListener`(`UserLevelUpEvent`, AFTER_COMMIT · **동기** · `fallbackExecution = true`) → `AvatarLevelRewardService.grantOnLevelUp(userId, newLevel)`. "그 레벨 이하 전부"라 한 번에 여러 레벨이 올라도 빠뜨리지 않는다. 동기라 레벨업 응답이 나가기 전에 부위가 들어가 있다. 지급 실패는 삼킨다(error 로그 — 레벨업은 그대로, 놓친 보상은 아래 "읽을 때"에 채워진다).
  - **읽을 때 채우기**(알림 없음) — 로그인한 사람의 `GET /api/v1/avatar/me`·`GET /api/v1/avatar/catalog` 가 읽기 전에 `AvatarLevelRewardService.fillOnRead(userId)` 를 부른다(`UserAvatarService.getMine`·`AvatarShopService.getCatalog`). 레벨업 처리를 놓쳤거나 어드민이 레벨 획득 부위를 나중에 판매 중으로 바꾼 경우를 메운다 — 이미 레벨 5 인 사람에게 상점이 "레벨 3 에 받아요"를 보여 주지 않는다. **빠진 것이 없으면 조회 한 번으로 끝난다**(`countMissingLevelRewardsAtCurrentLevel` — 레벨은 같은 쿼리가 경험치 행에서 읽는다, 행이 없으면 레벨 1). 실패해도 조회는 응답한다(warn 로그). ⚠ **읽기 전용 트랜잭션이 시작되기 전에 부를 것** — 그래서 두 서비스 메서드에는 트랜잭션이 없고 읽는 일은 `UserAvatarReader`·`AvatarCatalogReader`(읽기 전용)가 따로 한다. 읽기 전용 트랜잭션 안에서 부르면 채우기의 조회 실패가 그 트랜잭션을 되돌리기 전용으로 만들어 조회까지 실패한다.
  - **이미 그 레벨을 넘은 유저 채우기**(알림 없음) — 내부 API `POST /api/internal/avatar/level-rewards/backfill`(`AvatarLevelRewardBackfillService`). 판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 이상인 유저를 경험치 표에서 유저 ID 순으로 500명씩 끝까지 읽어(커서) 유저마다 같은 규칙으로 준다. 탈퇴·정지 유저는 건너뛴다(`UserQueryFacade.getActiveUserIds`). 요청 한 번에 끝까지 돌고 유저마다 따로 커밋한다 — 도중에 실패하면 다시 부른다(다시 부르면 받은 유저·부위 수 0). 응답 `{lowest_acquire_level, scanned_users, skipped_users, granted_users, granted_parts}`. **서버 기동 때 자동 실행 없음.**
- ⚠ **배포 뒤 할 일**: 레벨 획득 부위를 판매 중으로 바꾼 뒤 운영자가 `POST /api/internal/avatar/level-rewards/backfill` 을 **한 번** 부른다(운영은 서버에 들어가 `https://localhost:8443` + 내부 API 키 — "Internal API" 절). 부르지 않아도 유저가 내 아바타·상점 목록을 열 때 자기 것은 채워진다 — 이 API 는 열지 않은 유저까지 미리 채워 둔다(보유 행 기준의 집계가 맞는다). 레벨 획득 부위를 나중에 더 판매 중으로 바꾼 때에도 다시 부르면 된다.
- **알림은 한 번의 레벨업에 한 건** — `AVATAR_PART_GRANTED`(ITEM 카테고리 — 항상 발송, 이동 `/profile/{받는 사람 userId}?tab=avatar`). 지급 트랜잭션 안에서 product 의 `io.pinkspider.global.avatar.event.AvatarLevelRewardGrantedEvent`(대표 부위의 이름 5개 언어 + 함께 받은 다른 부위 수)를 내고, 커밋 뒤 `NotificationEventListener.handleAvatarLevelRewardGranted` 가 받는다. 대표 부위 = 받은 것 중 획득 레벨이 가장 높은 부위. `referenceId` = **대표 부위의 ID**(유저는 같은 부위를 한 번만 받으므로 같은 지급이 두 건이 되지 않고, 부위 ID 를 쓰는 운영 지급 알림과 겹치지 않는다 — 레벨 번호를 쓰면 부위 ID 와 겹칠 수 있다). kernel 의 `AvatarPartGrantedEvent` 에는 "나머지 개수"가 없어 이벤트를 product 쪽에 따로 뒀다.
  - **문구가 개수에 따라 달라진다**: `notification.avatar_part_granted.message` 는 MessageFormat 의 choice 를 쓴다 — `''{0}''{2,choice,0#|1# 외 {3}개} 아이템을 받았어요…`. 인자는 `{0}` 부위 이름 · `{1}` 받는 사람 유저 ID(이동 링크용) · `{2}` 함께 받은 다른 부위 수(**숫자** — choice 가 고른다) · `{3}` 같은 수의 **글자**(문장에 찍는 값 — 숫자로 찍으면 아랍어에서 다른 숫자 글자가 된다). **이 알림을 보내는 곳은 네 인자를 모두 넘길 것**(`NotificationEventListener.avatarGrantedArgs`) — 빠지면 `{2}` 가 그대로 찍힌다. 5개 언어 문장은 app `AvatarNotificationMessageTest`.
- **알림 설정 행**: 레벨업 한 번에 `LEVEL_UP` 과 `AVATAR_PART_GRANTED` 가 다른 스레드에서 함께 만들어진다. 유저의 알림 설정 행(`notification_preference`, 유저당 하나)은 첫 알림 때 "없으면" 만드는데, 예전에는 알림 트랜잭션 안에서 만들어 겹친 두 알림 중 늦은 쪽이 유니크 제약에 걸려 **그 알림이 통째로 사라졌다**(error 로그 `Transaction silently rolled back` 만 남는다 — 이 기능의 통합 테스트에서 드러났다). 지금은 `NotificationPreferenceCreator`(`REQUIRES_NEW`)가 따로 만들고 진 쪽은 다시 읽어 이어 간다(app `NotificationPreferenceCreateRaceIntegrationTest`).
- 테스트: 규칙 `AvatarLevelRewardTxServiceTest`, 두 경로 `AvatarLevelRewardServiceTest`, 리스너 `AvatarLevelRewardListenerTest`, 채우기 `AvatarLevelRewardBackfillServiceTest`, 실제 DB app `AvatarLevelRewardFlowIntegrationTest`(H2 — **경험치를 실제 서비스로 올려** 레벨업 → 커밋 뒤 부위·알림 한 건 → 다음 레벨업 → 받을 것 없는 레벨업, 겹친 지급, 읽을 때 채우기, 채우기 두 번). 발행자를 가짜로 바꾼 단위 테스트는 "커밋 뒤 콜백 안의 쓰기가 저장되지 않는다"를 잡지 못한다.

### 아바타 통계 · 구매 이력 (`AvatarStatsService`·`AvatarPurchaseHistoryService`)

어드민 화면용 읽기 전용 내부 API 셋 — `GET /api/internal/avatar/stats/summary?from&to`(기간 합계 + 날짜별 줄) · `GET /api/internal/avatar/stats/parts?from&to&slot`(아이템별 판매 수·보유 유저 수·지금 착용한 유저 수) · `GET /api/internal/avatar/purchases?user_id&part_id&bundle_id&from&to&page&size`(구매 이력). 응답 모양·오류 표는 `docs/INTERNAL_API.md` "아바타 통계·구매 이력", KPI 스냅샷과 다른 점은 `docs/KPI_STATS.md` §3.12.

- **스냅샷 표 없이 요청 때 집계한다**(아바타 표들은 작다). 그래서 다시 계산할 것이 없다 — 통계 제외 목록을 바꾸면 재기동 뒤의 조회부터 그대로 반영된다. "보유 유저 수"·"지금 착용한 유저 수"·"아바타를 만든 유저 수(전체)"는 조회하는 순간의 값이고 지난 날짜의 값은 남기지 않는다.
- **날짜 경계는 한국 시간** (`AvatarStatsPeriod` — KST 날짜 → UTC 구간 `[D-1 15:00, D 15:00)`). KPI 의 `KpiDates`(statsservice)와 **같은 규칙을 gamification 에 따로 뒀다**(다른 서비스 클래스를 가져다 쓰지 않는다). `AvatarStatsPeriodTest` 가 두 곳의 결과를 견준다 — 한쪽을 바꾸면 다른 쪽도 함께 바꿀 것.
  - ⚠ **DB 의 날짜 함수·시간대 변환을 쓰지 않는다**: UTC 구간을 자바에서 계산해 파라미터로 넘기고, 날짜별 묶기도 자바에서 한다(`kstDateOf`). 쿼리는 모두 JPQL 이라 테스트(H2)와 운영(PostgreSQL)에서 결과가 같다 — KPI 원천 리더들이 H2 통합 테스트를 두지 못하는 까닭이 날짜 함수다. 날짜별 줄을 SQL 의 `GROUP BY 날짜` 로 바꾸지 말 것(바꿔야 할 만큼 표가 커지면 두 DB 에서 모두 확인한다).
  - 기간: `from`·`to` 를 둘 다 비우면 전체 기간(넓은 구간 `ALL_START`~`ALL_END` 를 넘긴다 — 쿼리에 "기간이 없으면" 분기가 없다), 하나만 주면 400 `121180`, 뒤바뀌었으면 바꿔 받는다. 요약은 날짜별 줄을 내므로 기간이 꼭 있어야 하고(없으면 400 `121181`) 최대 400일(넘으면 400 `121182`). 날짜·숫자 형식 오류와 모르는 부위는 400 `121102`.
- **통계 제외 유저는 KPI 와 같은 목록** — 설정 `app.stats.activity.excluded-user-ids` 를 KPI(`UserActivityProperties`)와 **같은 키로** 읽는 작은 설정 클래스 `AvatarStatsExcludedUsers`(다른 서비스의 빈을 주입하지 않는다, 같은 키를 읽는지는 `AvatarStatsExcludedUsersTest`). 모든 수의 쿼리에 `NOT IN (:excluded)` 로 넘기고, 빈 목록이면 아무와도 맞지 않는 값 하나를 넘긴다(`sqlValues` — `NOT IN ()` 문법 오류 방지). **통계 쿼리를 더하면 이 값을 넘길 것.** 구매 이력 목록에는 제외 유저도 그대로 나오고 `excluded: true` 로 표시만 한다.
- **테스트 결제로 산 핑크는 "판매 다이아 합계"의 핑크에서 뺀다** (`AvatarTestPinkCalculator`): 선물하기의 핑크 출처 계산(`PinkFundingAllocator`)과 같은 방식 — 유저의 다이아 결제 건을 결제한 순서로 늘어놓고(= 핑크가 들어온 순서) 먼저 들어온 핑크부터 쓴 것으로 보아, 아바타 구매 한 건이 차지한 구간이 테스트 결제 건(`diamond_bundle_purchase.test_purchase`)과 겹친 만큼을 뺀다. 실결제와 테스트 결제를 섞은 유저도 구매마다 정확히 가려진다. 결제 건으로 추적되지 않는 핑크(운영 지급)는 빼지 않는다. 읽기는 두 번(핑크로 산 유저들의 결제 건 → 그중 테스트 결제가 있는 유저들의 핑크 지출 원장)이고 핑크로 아바타를 산 유저 수에 비례한다. **구매 건수·구매 유저 수에는 그대로 센다**(뺀 양은 응답 `notes` 에 나온다). 구매 이력의 `pink_spent` 는 기록 그대로다(빼지 않는다).
  - ⚠ 이 계산도 선물하기처럼 **원장의 음수 `pink_amount`** 에 기댄다 — 핑크를 차감하는 새 경로가 원장을 남기지 않으면 둘 다 어긋난다("선물하기" 절).
- **무엇을 세는가**: 요약의 구매 건수·다이아 합계·구매 유저 수는 구매 기록(`avatar_purchase.created_at`), 레벨 보상 수는 보유 행(`user_avatar_part` — `acquire_source = LEVEL`, `acquired_at`), 아바타를 만든 유저는 `user_avatar.created_at`(첫 저장 때 행이 생긴다 — 저장을 끝내지 못한 빈 행 `version 0` 은 세지 않는다. 탈퇴하면 그 행이 지워져 지난 기간의 수에서도 빠진다). 아이템별 판매 수는 **보유 행**으로 센다(`PURCHASE` + `BUNDLE` — 묶음으로 받은 부위도 그 부위의 판매 수다). 기본 제공 부위는 보유 행이 없어 `owner_count` 가 null 이다. 착용률 = 입은 유저 ÷ 가진 유저(소수 넷째 자리, 가진 유저가 0·null 이면 null).
- **구매 이력의 `part_id` 는 "그 부위가 지급된 구매"** — 낱개로 산 구매와 그 부위를 받은 묶음 구매를 함께 준다(`user_avatar_part.purchase_id`). 받은 부위(`granted_parts`)도 같은 칸으로 읽는다. 닉네임은 `UserQueryFacade.getUserProfiles` 로 한 번에 읽고 실패하면 null 로 둔 채 목록을 응답한다(값은 유저 서비스가 주는 그대로 — 탈퇴 유저는 익명 닉네임).
- **안내 문구 `notes`** 는 요청 언어의 문장이다(`messages_*.properties` 의 `avatar.stats.note.*` — 날짜 기준·제외 유저 수, 테스트 결제 핑크를 뺀 방법과 양, 조회 시점의 값).
- 테스트: 기간 `AvatarStatsPeriodTest`, 테스트 결제 핑크 `AvatarTestPinkCalculatorTest`, 집계 `AvatarStatsServiceTest`·`AvatarPurchaseHistoryServiceTest`, 실제 DB app `AvatarStatsFlowIntegrationTest`(H2 — 구매·묶음 구매·레벨 보상·아바타 저장을 실제 서비스로 만든 뒤 세 API 의 수, 어제 23:59:59 의 구매가 어제 줄에 드는지, 제외 유저, 테스트 결제 핑크).

### 아바타 — 탈퇴·완전 삭제 (`UserAvatarRemover`·`AvatarUserWithdrawnListener`)

| | 아바타 구성 `user_avatar`·`user_avatar_slot` | 가진 부위 `user_avatar_part` | 구매 기록 `avatar_purchase` | 다이아 원장 `diamond_history` |
|---|---|---|---|---|
| **회원 탈퇴**(본인·어드민 즉시 탈퇴) | **지운다** | 남긴다 | 남긴다 | 남긴다 |
| **완전 삭제 스크립트**(`docs/scripts/delete_user`) | 지운다 | 지운다 | 지운다 | 지운다(예전부터) |

- **탈퇴 때**: `UserWithdrawnEvent` → `AvatarUserWithdrawnListener`(AFTER_COMMIT · 동기 · `fallbackExecution = true` — 채팅 정리 리스너와 같은 방식) → `UserAvatarRemover.removeConfiguration`(입은 부위 → 아바타 행 순으로 지운다, `REQUIRES_NEW`). 실패는 삼킨다(error 로그 — 탈퇴는 그대로). 몇 번 불러도 같다(이미 없으면 아무 일 없음).
  - 그 결과 탈퇴한 유저는: 남의 아바타 조회(`GET /api/v1/avatars/{userId}`)가 `configured: false` · 색 목록의 "쓰는 유저 수"(`in_use_count`)에서 빠진다(그 색을 지울 수 있게 된다) · 통계의 "지금 착용한 유저 수"와 "아바타를 만든 유저 수"(전체·지난 기간 모두 — 요청 때 집계라)에서 빠진다.
  - ⚠ **가진 부위는 남으므로 통계의 "보유 유저 수"·판매 수·구매 이력에는 탈퇴한 유저가 그대로 든다**(착용률의 분모에도). 다이아를 쓴 근거라 남긴 것이다 — 탈퇴는 다른 기록도 익명으로 남긴다.
  - **재가입은 새 유저 ID 다**: 탈퇴한 행은 로그인에서 건너뛰고(`findActiveByEncryptedEmailAndProvider` — `status <> 'WITHDRAWN'`) 가입 절차로 보내 새 `users` 행(새 UUID)을 만든다(`Oauth2Service.findExistingUser`). 그래서 남은 가진 부위가 새 계정에 붙지 않는다. 같은 ID 로 돌아오는 길은 둘뿐이고 둘 다 같은 사람이다 — ① 운영자가 SQL 로 탈퇴 계정을 되살린 경우 ② 탈퇴한 유저에게 활성 블랙리스트 행이 남아 있을 때 어드민이 블랙리스트를 풀면 그 행으로 다시 로그인된다(`UserAdminInternalService.removeFromBlacklist` 가 탈퇴 여부를 보지 않고 상태를 `ACTIVE` 로 돌린다 — 닉네임은 익명화된 채다). 이때 가진 부위·구매 기록은 그대로이고 아바타는 다시 만들어야 한다.
- **완전 삭제 스크립트**: gamification_db 의 `count`·`delete` 에 아바타 4표가 들어 있다. **모두 지운다** — 아바타 구매는 다이아를 쓴 기록이지 실결제가 아니라, 프로필 상점의 보유(`user_item`)·다이아 원장(`diamond_history`)을 지우는 것과 같은 쪽에 뒀다(실결제 3표와 선물 원장 2표만 보존이다. 아바타 구매 기록에 기대는 환불·회수 처리는 없다). 지우는 순서는 외래 키를 따른다: 입은 부위 → 아바타 행, **가진 부위 → 구매 기록**(`user_avatar_part.purchase_id` 가 구매 기록을 가리킨다 — 순서를 바꾸면 23503). 지우면 어드민 아바타 통계의 지난 기간 수에서도 빠진다.
- 유저 ID 가 든 아바타 표를 더하면 탈퇴 때 지울지(구성인가, 근거 기록인가)와 완전 삭제 스크립트를 함께 정할 것.
- 테스트: `UserAvatarRemoverTest`·`AvatarUserWithdrawnListenerTest`, 실제 DB app `AvatarWithdrawalFlowIntegrationTest`(H2 — **실제 `MyPageService.withdrawUser`** 를 불러 커밋 뒤 구성이 지워지고 가진 부위·구매 기록·원장은 남는지, 남의 아바타 조회·색을 쓰는 유저 수·통계).

## 구독 (gamificationservice/subscription)

상세 레퍼런스(흐름·에러 코드·config 키·운영 점검): [`docs/SUBSCRIPTION_IAP.md`](docs/SUBSCRIPTION_IAP.md).

`user_subscription`(유저당 1행) + `subscription_payment_history`(원장). 상태의 **진실은 항상 스토어 재조회**
(Android `subscriptionsv2`, iOS App Store Server API) — 웹훅 payload·클라이언트 값은 트리거일 뿐이다.

- **스토어 서버 알림**: `POST /api/v1/webhooks/subscriptions/{apple|google}` permitAll. Android RTDN은 **GCP Pub/Sub push**로만
  온다 — 토픽 `lut-rtdn-{dev|prod}` + push 구독 → 웹훅 URL, Play Console 수익 창출 설정에 토픽 연결. iOS는 ASC 앱 정보에 Sandbox/Production
  URL 등록. dev는 2026-09-16 등록 완료. prod config `iap:`(검증 on·스토어 자격증명)도 LUT-499(2026-09-16)로 추가됐다.
  ⚠ **Pub/Sub push 구독은 반드시 `--expiration-period=never` 로 만든다** (LUT-617): 기본 만료 정책은 "31일 비활성 시 삭제"이고 삭제는 알림도
  감사 로그도 없다. dev 구독이 2026-10-17 쯤 사라져 10/26 테스트 갱신 RTDN 9건이 구독 없는 토픽으로 발행돼 전부 폐기됐다. 2026-10-26 `lut-rtdn-dev-push`
  재생성(만료 없음·재시도 10s~600s). 운영 push 구독 `lut-rtdn-prod-push` 는 2026-10-28 v1.1.3 릴리스 때 같은 방식(만료 없음)으로 생성했다. 수신 여부는 `lut_rtdn_received_total`
  (`RtdnMetrics`, kind 라벨) 카운터로 본다 — 0 이 계속되면 전달 경로부터 의심.
- **Android 원장 일일 정합** (`SubscriptionLedgerReconcileScheduler` 00:30 UTC): 활성·최근 만료(7일) Android 구독을 한 명씩 Play 재조회 → `syncRenewals(full=false, source="daily")` 로 빠진 연번을 채우고, 초회 주문(접미사 없는 `GPA.xxxx`, verify 가 정가 LIST 로 기록)도 `orders.get` 으로 STORE 정정한다(이미 STORE·무료 체험 행은 조회 안 함). RTDN 이 끊겨도 다음 날이면 원장이 맞는다. `lut_subscription_ledger_rows_written_total{source="daily"}` 는 **0 이 정상** — 양수면 RTDN 전달 경로(Pub/Sub push 구독) 점검, Grafana 알람 "Android 원장 일일 백필".
- **Android 갱신 원장은 Play 주문 연번으로 완결한다** (`GoogleOrderLedgerSync`): RTDN·자가 치유·verify 는 "처리 시점의 `latestOrderId`
  1건"만 알지만 갱신 주문 ID 는 `GPA.xxxx..N` 연번이다. 만료가 늘어날 때 원장의 마지막 N 다음부터 최신 N 까지 **Orders API**(`orders.get`,
  `SubscriptionVerificationService.fetchGoogleOrder`)로 되짚어 실제 결제 시각(`createTime`)·금액(`total` → `price_source=STORE`)·이용 기간(`servicePeriodEnd`
  = expires_at)으로 채운다. 주문 조회는 best-effort(권한 동기화를 막지 않음; 최신 주문만은 조회 실패 시 RTDN `eventTimeMillis`/now 로라도 기록, 중간 주문은
  다음 호출 때 재시도). 같은 주문 ID 행은 주문 기준으로 정정(append-only 의 유일한 예외, `correctFromStoreOrder`). 수동 전수 대조는
  `POST /api/internal/subscription-payments/reconcile?user_id=` (구독 권한은 안 바꿈, Android 만 — 120803/120804).
- **Android 원장의 세 가지 함정** (LUT-965 — 운영의 첫 실사용 Android 체험 구독자 원장에 0원 "갱신" 3행이 생겼다):
  ① **갱신 연번은 `..0` 부터다**(초회 주문 `GPA.xxxx` → 첫 갱신 `..0` → `..1`). 예전엔 `..1` 부터 대조해 첫 갱신 — 무료 체험 뒤 첫 유료 결제 포함 — 이
  원장에 적히지 않았다. 초회 주문의 연번은 -1(`INITIAL_ORDER`)로 센다. `..1` 이상이 이미 있는 구독의 빠진 `..0` 은 수동 전수 대조만 채운다.
  ② **"만료가 늘었다" 는 결제의 증거가 아니다.** Google 은 체험이 끝난 뒤 결제를 기다리는 동안(운영 관측 2건 — 만료가 조회 시각 + 24시간이었다)과 유예 기간에 결제 없이
  만료만 뒤로 민다. 그래서 **거래(주문) 하나는 결제 행 하나** — `SubscriptionPaymentHistoryRecorder.record` 가 같은 거래 ID 의 `PURCHASE`·`RENEWAL` 행이
  있으면 건너뛴다(적었으면 true. verify·RTDN·자가 치유·일일 정합·iOS 공통, `REFUND` 는 원 결제와 같은 거래 ID 라 제외).
  ③ **결제가 끝난 주문만 적는다.** 유예 기간의 `latestOrderId` 는 결제 대기·실패 주문일 수 있다 — `orders.get` 의 `state` 가 `PENDING`·`CANCELED` 면 건너뛰고,
  호출자가 넘기는 `latestUnpaid`(`GoogleSubscriptionState.isPaymentUnsettled()` = 결제 대기·유예 기간·계정 보류)가 true 면 주문 조회 실패 때의 폴백 기록도 하지 않는다
  (낸 적 없는 결제가 정가로 매출에 잡힌다). **원장에 행을 쓰는 새 경로는 기록기를 거치고, `syncRenewals` 를 부르는 새 곳은 `latestUnpaid` 를 넘길 것.**
  실제 DB 검증은 app `SubscriptionLedgerFlowIntegrationTest`(H2 — 체험 구매 → 일일 정합 → 만료만 밀림 → 유예 기간 → 결제 성공).
- **스토어 API 실패는 일시/영구를 가른다** (LUT-617): `fetchGoogleSubscription`/`fetchGoogleOrder` 는 5xx·네트워크·토큰 발급 지연을
  `StoreTransientException` 으로 던지고 웹훅은 이를 잡지 않아 5xx → Pub/Sub 백오프 재시도. 4xx(잘못된 토큰·권한)·파싱 실패만 `120702`(폐기). 매핑 없는 상품(`120801`)도 웹훅에서는 폐기(200, RTDN 은 `dropped{unknown_product}`) — 잡지 않으면 500 으로 스토어가 계속 재전송한다(LUT-661). 클라이언트
  verify·내부 reconcile 은 transient 를 120702 로 감싸 응답 계약 유지. 액세스 토큰은 50분 캐시(백필이 주문을 여러 번 조회).
- **자가 치유** (`SubscriptionSelfHealService`): `/subscriptions/me`가 `expires_at` 경과 + `auto_renew` 상태를 보면 응답 전 스토어를
  재조회해 웹훅과 같은 경로(`SubscriptionWebhookTxService.applyGoogleState` / `applyAppleSnapshot`)로 덮어쓴다. 실패는 삼키고 DB 값 응답.
  `getMyEntitlement`는 클래스 readOnly 트랜잭션 밖(`NOT_SUPPORTED`)에서 돈다 — readOnly 안에서 쓰기를 부르면 flush 되지 않는다.
- **구독 연속성 키**: Android 재구독·플랜 변경은 새 `purchase_token`을 발급하고 옛 토큰을 `linkedPurchaseToken`으로 가리킨다.
  새 토큰이 행에 매칭되지 않으면 옛 토큰 행에 이어 붙이고 토큰을 교체한다(이력 분리 방지). 교차 계정 가드(120802)도 옛 토큰 소유자를 본다.
  iOS는 `original_transaction_id`가 갱신·플랜 변경에도 유지된다. 원장 거래 ID: iOS=transactionId, Android=`latestOrderId`(가격은 Google이 안 줌).
- **플랜 변경**: RN `subscribeMembership`이 활성 구매의 `currentPlanId`와 다르면 `purchaseToken`(옛 토큰) + `subscriptionProductReplacementParams`
  (업그레이드 `with-time-proration`, 다운그레이드 `deferred`)를 전달. 같은 플랜 재구매는 교체 아님.
- **소유권 정책**: 스토어 구독은 **한 번에 한 앱 계정**만 쓰고 주인은 **마지막으로 결제한 계정**. RN이 결제 직전
  `GET /api/v1/subscriptions/app-account-token`(= 유저 UUID, `SubscriptionAccountToken`)을 받아 iOS `appAccountToken` /
  Android `obfuscatedAccountIdAndroid`로 싣고, 서버는 거래의 토큰(iOS JWS `appAccountToken` / Google
  `externalAccountIdentifiers.obfuscatedExternalAccountId`)을 요청 유저와 대조한다. `SubscriptionGrantTxService.resolveOwnership`:
  ① 토큰 불일치 → 120802 ② 다른 계정 보유 + 그 계정이 활성·유예 → 120802(구매·복원 모두) ③ 다른 계정 보유 + 만료 + 더 늦은 만료의
  새 결제 → 옛 행에서 스토어 키를 떼고(유니크 제약, flush 선행) 결제 계정으로 **이전**. 웹훅(ASSN SUBSCRIBED/DID_RENEW/OFFER_REDEEMED,
  RTDN)도 거래 토큰이 현재 주인이 아니면 같은 upsert로 이전을 시도하고 거절(120802)되면 기존 행에 적용한다. 토큰 없는 예전 거래는
  스토어 키 소유자 기준. 웹 안내 문구: 스토어 해지가 아니라 "기존 이용 기간 종료 후 재구독".
- **결제 이력 금액 출처 `price_source`** (LUT-600): Google `subscriptionsv2` 는 금액을 주지 않아 Android 원장 `price_amount` 가 null 이었다. `SubscriptionPriceResolver` 가 기록 시 결정 — 스토어 금액 있음 → `STORE` / 무료 체험 → 0원 `TRIAL` / 아니면 `plan_list_price`(플랜×플랫폼×통화, 결제일 이전 최신 `effective_from`) 정가로 채워 `LIST` / 정가도 없으면 null(warn). 정가 변경은 행 추가(삭제 금지). 캐시 없음(건수 적음). 어드민 응답 `price_source` 필드 추가(admin DTO 는 P3-a). ⚠ Play 라이선스 테스터 결제는 실매출이 아니다 — 운영 Android 17건(2026-09-20 하루 생성)은 null 유지(백필 안 함). 테스터 결제는 아래 `test_purchase`(LUT-666)로 표시·제외한다. **환불(`REFUND`) 행 금액**은 `SubscriptionRefundAmountResolver`(LUT-663): iOS 거래 price/currency · Android voided 주문 ID 로 Orders API total → 없으면 원 결제 행 → 최신 결제 행 → 정가. 예전엔 세 환불 경로가 전부 null 을 넘겨 다른 통화 결제도 KRW 정가로 빠졌다.
- **스토어 테스트 결제 `test_purchase`** (LUT-666): `user_subscription`·`subscription_payment_history`·`diamond_bundle_purchase` 컬럼. iOS 는 JWS `environment` 가 Production 이 아니면(Sandbox=TestFlight·샌드박스 계정, Xcode), Google 구독은 subscriptionsv2 에 `testPurchase` 가 있으면, Google 다이아는 `purchaseType=0` 이면 true. 결제 단위가 아니라 **구매(스토어 키)의 성질**이라 구독 행에 두고 verify·웹훅·자가 치유·reconcile 이 최신 값으로 맞춘 뒤, 원장 기록기(`SubscriptionPaymentHistoryRecorder`·`GoogleOrderLedgerSync`)가 복사한다. 환경을 모르면 실결제로 본다. KPI 는 이 값이 true 인 행을 전부 뺀다 — 2026-10-29 운영 원장의 금액 있는 결제 19건이 전부 TestFlight(24h)·테스터(5분) 갱신이라 KPI 매출이 테스트 결제로 채워져 있었다. 기존 행 표시는 SQL 레포 `hotfix-LUT-666`(주기 2일 미만 = 테스트) + KPI rebuild.
- **verify 응답 `trial`**: 이번 결제 건이 무료 체험으로 시작됐는지(원장 `subscription_payment_history.trial`과 동일). `trial_used`는
  **유저 평생 이력**이라 체험 소진 후 정가 재구독에도 true — 성공 문구 판정은 반드시 `trial`로. `/me` 응답의 `trial`은 null.
- **결제가 밀린 상태 안내 `payment_issue`·`platform`** (`/me`·`/verify` 응답의 추가 필드 — 기존 필드의 값·뜻은 그대로, `status` 에 값을 더하지 않는다): 화면의 "결제 수단을 확인해 주세요" 안내용.
  `payment_issue` = `"GRACE_PERIOD"`(유예 기간 — `grace_period_expires_at` 이 있고 아직 안 지남, 혜택 유지) / `"ON_HOLD"`(결제 보류 — 위가 아니고·권한이 없고·`user_subscription.payment_hold` 가 true 이고·`expires_at` 뒤 60일 안) / `null`. **키는 늘 싣는다**(구독 이력 없음 `NONE` 포함 — 웹이 키의 유무로 서버 지원 여부를 가린다, `@JsonInclude(ALWAYS)`. NON_NULL 로 빼지 말 것).
  `platform` = 구독한 스토어 `"ios"`·`"android"`(이력 없으면 null — 웹이 지금 기기와 다르면 결제 수단 변경 버튼을 숨긴다). 판정은 한 곳 `UserSubscription.resolvePaymentIssue(now)`.
  - ⚠ **Android 유예 기간은 `status` 가 `ACTIVE` 로 나간다**(`GRACE_PERIOD` 가 아니다) — Google 이 유예 끝 시각을 만료로 주어 `applyGoogleState` 가 `expires_at`·`grace_period_expires_at` 에 같은 미래 값을 넣는다. `status: GRACE_PERIOD` 는 iOS 에서만 나온다. 유예 여부는 `status` 가 아니라 `payment_issue` 로 볼 것.
  - **`payment_hold`**(BOOLEAN NOT NULL DEFAULT FALSE, Flyway gamification `V1_2_2_001`) = 스토어가 결제 실패로 혜택을 멈춘 채 결제를 기다리는 중(Google 계정 보류 `ON_HOLD` / iOS 결제 재시도). **안내용 표시일 뿐** — 권한(`isEntitled`)·원장·KPI·스티펜드는 보지 않는다. 예전엔 이 상태가 그냥 `EXPIRED` 와 구분되지 않았다 — 운영 Android 사용자의 체험 뒤 첫 연간 결제가 거절돼 유예 14일 뒤 계정 보류가 됐는데 앱이 아무 안내도 하지 않아 "구독이 취소됐다"고 느꼈다(LUT-1013).
  - **iOS 거래 동기화(`SubscriptionWebhookTxService.syncFromTransaction` — `SUBSCRIBED`·`DID_RENEW`·`OFFER_REDEEMED`·`DID_CHANGE_RENEWAL_PREF`·자가 치유 스냅샷)는 만료가 늘 때(갱신 성공)만 유예 종료 시각을 지운다.** 만료가 같거나 더 이른 거래는 만료만 스토어 값으로 맞추고 유예는 그대로 둔다. 예전엔 거래에 만료가 있으면 늘 `renew()` 를 불러, 유예 중에 플랜 변경(`DID_CHANGE_RENEWAL_PREF`)이나 다시 온 예전 알림이 오면 결제가 된 것도 아닌데 유예가 사라졌다 — 권한이 끊기고 안내도 유예 대신 `ON_HOLD`(LUT-1020). **`UserSubscription.renew()` 는 "갱신 성공"일 때만 부를 것**(만료가 늘지 않는 동기화에서 부르면 유예가 지워진다). 운영 앱은 App Store Connect 의 청구 유예 기간을 켜지 않아(2026-12-23) 지금 iOS 에는 유예 상태가 나오지 않는다 — 켜도 되게 고쳐 둔 것이고 실제 알림으로는 확인하지 못했다. iOS 가 유예에 들어가는 길은 `DID_FAIL_TO_RENEW` 알림뿐이라, 그 알림을 놓치면 자가 치유로도 유예가 채워지지 않는다(`ON_HOLD` 로 보인다).
  - 값을 맞추는 길: Google `applyGoogleState`(RTDN·자가 치유) = `state.isOnHold()` · Apple `DID_FAIL_TO_RENEW`·`GRACE_PERIOD_EXPIRED` = 갱신 정보의 `isInBillingRetryPeriod`, 없으면 true(두 알림 모두 결제 재시도가 이어진다는 뜻 — 유예 중에는 유예로 보이고, 유예가 끝나면 알림 없이도 시각만으로 `ON_HOLD`) · Apple 거래 동기화(구매·갱신·자가 치유 스냅샷)·`DID_CHANGE_RENEWAL_STATUS` = 값이 있으면 그 값, 없으면 만료가 늘었을 때만 false · `EXPIRED`·환불·회수·구매 `upsert`(새 행, 더 늦은 만료, 소유권 이전의 옛 주인) = false. **스토어 상태를 구독 행에 반영하는 새 길을 만들면 `payment_hold` 도 맞출 것.**
  - **배포 때 모든 행이 false 다(백필 없음)** — 이미 보류 중인 사용자는 앱을 열 때 자가 치유(만료 지남 + `auto_renew=true` → 스토어 재조회)가 맞춘다. `auto_renew=false` 인 만료 행(iOS 는 `GRACE_PERIOD_EXPIRED` 가 끈다)은 스토어를 다시 읽지 않아, 복구·종료 알림을 놓치면 값이 남는다 — 60일 상한(`PAYMENT_HOLD_NOTICE_DAYS`)이 안내를 끝낸다. 일일 원장 정합은 `payment_hold`·유예를 맞추지 않는다.
  - 판정 `UserSubscriptionTest`, JSON 모양 `SubscriptionEntitlementResponseTest`, 조회 → 자가 치유 → 응답 `SubscriptionPaymentHoldSelfHealTest`, 실제 DB app `SubscriptionLedgerFlowIntegrationTest`. 상세 `docs/SUBSCRIPTION_IAP.md` §3.1.
- **썸네일의 구독자 표시 `is_subscriber`**: 유저 썸네일이 나오는 응답에 구독 권한 여부(활성·체험·유예 기간 — `isSubscriptionEntitled` 와 같은 기준)를 싣는다. 웹이 구독자 썸네일에 테두리를 그리는 값이다.
  - 필드 이름: 피드 `ActivityFeedResponse`·피드 댓글 `FeedCommentResponse`·공개 프로필 `PublicProfileResponse`·레벨 랭킹 `LevelRankingResponse`(전체·실시간·주간·월간·친구·내 랭킹)·홈 MVP `TodayPlayerResponse`·길드원 `GuildMemberResponse` 는 `is_subscriber`, DM 대화 상대 `DirectConversationResponse` 는 `other_user_is_subscriber`, 친구·차단 목록 `FriendResponse` 는 `friend_is_subscriber`(닉네임 필드의 접두사를 따른다). 길드 채팅 메시지에는 없다(웹이 길드원 목록 값을 쓴다).
  - **목록 하나에 조회는 한 번**: 다른 서비스는 `GamificationQueryFacade.getSubscribedUserIds`, gamification 안(`RankingService`)은 `SubscriptionService.getEntitledUserIds`. 유저마다 `isSubscriptionEntitled` 를 부르지 않는다. 조회가 실패하면 warn 로그만 남기고 `false`, 구독자가 아니어도 필드는 `false` 로 나간다(삭제된 댓글도 `false`).
  - 반영 시간: 홈 MVP 만 응답과 함께 `todayPlayers`·`todayPlayersByCategory` 캐시(2분)에 들어간다. 나머지는 요청마다 지금 값이다.
  - **시즌 랭킹은 BFF 가 붙인다**: 홈 MVP BFF 의 `season_mvp_players[]`·시즌 상세 BFF 의 `player_rankings[]` 는 platform kernel `SeasonMvpPlayerDto` 를 `BffSeasonPlayerResponse`(같은 필드 + `is_subscriber`)로 옮겨 내린다(`BffSeasonPlayers.withSubscriberFlags` — 시즌 캐시 `seasonMvpData` 밖이라 요청마다 지금 값). **kernel 레코드에 칸을 더하면 `BffSeasonPlayerResponse` 에도 더할 것** — 빠뜨리면 오류 없이 그 값만 응답에서 사라진다(`SubscriberFlagJsonContractTest` 가 두 JSON 의 키를 견준다). `GET /api/v1/home/season`·`SeasonMvpPlayerResponse`·`RankingResponse` 에는 이 값이 없다(웹이 쓰지 않는다).
  - Lombok `boolean isSubscriber` 는 getter 가 `isSubscriber()` 라 JSON 이름이 `subscriber` 가 된다 — `Boolean`(wrapper) 또는 `@JsonProperty` 로 이름을 고정하고, 새 응답에 넣을 때는 `SubscriberFlagJsonContractTest` 에 그 DTO 를 더한다.
- 테스트 환경 갱신 주기: Play 테스터 체험 3분·월 5분·연 30분(정상 갱신 6회 후 자동 취소) / iOS 샌드박스 1개월=5분 / TestFlight는 24시간 고정.

## 기록 통계 · 랭킹 · UI 환경설정

- **기록 통계**: `GET /api/v1/statistics/summary`(gamification, 누적 달성·최장 스트릭·등급 도달 이력) +
  `GET /api/v1/missions/statistics/monthly`(mission, 월간 리포트). 무료 유저는 **최근 30일 범위의 월만**, 과거 월은 구독 필요 → `050301`.
  구독 여부는 파사드 `isSubscriptionEntitled`로 판정한다(같은 판정으로 가리는 다른 읽기: 탑 구독자 전용 NPC 대사). 게이팅은 "조회 월 말일 ≥ 오늘−30일"이라 **매월 31일엔 전월도 잠긴다**.
  월간 리포트 `scheduled_count`(예정) = 기간 내 `mission_execution`(전 상태) + `daily_mission_instance` 중 **1회차(seq 1) 전 상태 + 2회차 이상은 COMPLETED만**
  (완료 직후 자동 생성되는 seq+1 PENDING이 자정에 MISSED가 되어 완료 1건당 미완료 1건이 붙던 것을 제외). 달성률·완료 수는 **예정일**
  기준, 카테고리·요일·시간 분포는 **완료 시각 + `X-Timezone`** 기준이라 자정 넘김에서 1~2건 어긋날 수 있다. 종료된 고정 미션의 잔존 MISSED는
  쿼리가 아니라 **데이터 정리(sql V009)** 로 제거 — 미션 상태로 소급 제외하면 활성이던 달의 정당한 미수행까지 빠진다.
- **시즌 상세 BFF** `GET /api/v1/bff/season/current`·`/{seasonId}` 는 **비로그인 허용**(GET 한정 permitAll + `@CurrentUser(required = false)`,
  `SecurityConfigPublicEndpointTest`) — 웹 서버가 방문자·검색엔진에게 `/season` 을 미리 그려 준다. 비로그인이면 `my_ranking` 은 조회하지 않고 빈 값
  (`SeasonMyRankingDto.empty()`, 필드는 유지). 시즌이 없으면 **404**(`NO_ACTIVE_SEASON`·`SEASON_NOT_FOUND`, `bffservice/api/exception/BffSeasonExceptionHandler`
  — 예전엔 플랫폼 `CustomException` 이라 500 + error 로그였다. 웹 서버가 방문자 요청·사이트맵 요청마다 부르므로 "시즌 없음"을 오류로 두지 않는다. `code`·문구는 그대로).
- **랭킹** `/api/v1/rankings` 16개: 전체·`/missions`·`/streaks`·`/achievements`·`/realtime`·`/level`·`/level/**`는 **비로그인 허용**(
  `SecurityConfig` permitAll + `SecurityConfigPublicEndpointTest`), `/my*`·`/nearby`·`/friends`는 인증 필요.
  **친구 랭킹** `GET /rankings/friends?period=WEEKLY|MONTHLY`(기본 WEEKLY — 모르는 값도 WEEKLY): 나 + 수락된 친구(`UserQueryFacade.getFriendIds`, 내가 차단한 유저·탈퇴 유저 제외)를
  기간 획득 경험치 순으로. 응답은 주간 랭킹과 같은 페이지 모양이고 `rank` 는 친구 안에서의 순위, 얻은 것이 없는 친구도 `period_exp` 0 으로 든다(전체 주간 랭킹과 다른 점).
  **보여 줄 친구가 없으면 빈 목록**(나 혼자만 든 목록은 주지 않는다 — 웹이 빈 상태를 보여 준다). 집계는 전체 유저를 훑지 않고 `findUserExpByPeriodAndUserIdIn` 으로 그 유저들만.
- **출석 응답 `bonus_reasons`**: 연속 출석 보너스 한 건에 한 줄 — 요청 언어(`Accept-Language`: ko·en·ja·ar·zh, 없거나 그 밖이면 en)로 만든 문장 `연속 출석 보너스 +N EXP`(N = 그 보너스의 경험치, `messages_*.properties` 의 `attendance.bonus.streak`). 보너스가 없으면 빈 배열이고, 웹 출석 모달이 그대로 붙인다.
  예전엔 서버가 한국어 문장("3일 연속 출석 보너스!")을 코드에 박아 내려서 다른 언어 화면의 모달에 한국어가 섞였고, 화면의 "n일 연속 출석" 줄과 같은 말을 두 번 했다. 경험치는 **문자열**로 넘긴다 — 숫자로 넘기면 MessageFormat 이 언어에 따라 아랍 숫자·자릿수 구분 기호로 바꾼다(app `AttendanceBonusMessageTest` 가 5개 언어 문장을 확인한다). 보너스 설정의 경험치가 0 이면 줄을 만들지 않는다.
- **출석 응답 `store_review_due`** (LUT-708, 2026-11-02): 체크인 응답에 "이번 연속 일수가 어드민 설정 마일스톤(meta `app_setting.store_review_milestone_days`, 기본 `7,14,30`)과 같은가" 를 서버가 판정해 싣는다. 웹은 그 값이 true 일 때만 OS 인앱 평가 팝업을 요청(LUT-609)하고, 값이 없으면(구 서버) 7·14·30 으로 폴백한다. "평가했는지" 는 OS 가 알려 주지 않으므로 목록의 각 시점에 1회씩 요청하고 끝낸다. 설정 조회 실패는 출석을 막지 않는다(false). 어드민은 `/api/admin/attendance-reward-configs/store-review-milestones`(권한 `attendance-config:*`).
- **출석은 가입 당일부터 1일차** (LUT-597): 예전 `AttendanceController` 의 "가입 첫날 출석 제외" 규칙(2025-12-25, 이유 미기재)은 폐지됐다. `isNewUserToday` 가 UTC 날짜(JVM 기본)를 비교해 차단 창이 KST 09:00~다음날 09:00 로 어긋났고, 웹은 `already_checked_in` 응답을 조용히 삼켜 유저에게 아무 안내도 없었다. IR 리텐션 D1 정의(가입 다음 날 재방문)와 맞추기 위해 제거 — **배포 전 가입 코호트의 가입 당일 출석 행은 구조적으로 0건**이라 출석 기반 D0 는 그 구간에서 측정 불가. kernel `UserQueryFacade.isNewUserToday` 는 호환 위해 남아 있다(호출처 없음).
- **총 출석**: 마이페이지 `user_info.total_attendance_days` = 지금까지 출석한 날의 누적 수(`attendance_record` 행 수, `GamificationQueryFacade.countAttendanceDays`). 연속이 끊겨도 줄지 않는다. `days_since_joined`(프로필 "함께한 일수")와 같은 값이다 — 그쪽은 이름과 달리 가입 후 경과일이 아니라 실제 출석한 날 수다. 웹 마이페이지 통계는 연속 출석 대신 이 값을 보여 주고, 필드가 없는 구 서버에서는 `days_since_joined` 로 대신한다.
- **스트릭 소스는 3종이고 섞으면 안 된다**: ① **연속 출석** = `attendance_record.consecutive_days` 체인
  (`AttendanceService.getCurrentStreak`, 유저 타임존, 오늘·어제 출석 없으면 0) — 업적 화면 "현재 n일 출석중"·공개 프로필
  `consecutive_days`(파사드 `getCurrentAttendanceStreak`) ② **활동 스트릭** = `user_stats.current_streak/max_streak`
  (출석+미션 완료 날짜 기준, `UserStats.updateStreak`) — USER_STATS 업적·스트릭 랭킹(`/rankings/streaks`는 max_streak) ③ **연속 실천** = `user_stats.practice_streak/max_practice_streak/last_practice_date`(하루 **미션 1개 이상 완료**한 날의 연속, 유저 로컬 자정·**완료 시각** 기준, 출석 무관; saga `UpdateUserStatsStep` + saga 우회 자동 종료 2곳이 `GamificationQueryFacade.recordMissionPractice(userId, completedAtUtc)` 로 적립, 조회 `getPracticeStreak` 은 마지막 실천일이 오늘·어제일 때만 현재값, `last_practice_date` 가 NULL 인 기존 유저는 첫 조회 때 `MissionQueryFacade.findMissionCompletedLocalDates` 로 재계산) — 마이페이지 `user_info.practice_streak_days`·공개 프로필 `practice_streak_days`(+`max_…`). 세 값은 서로 다르다. **구독자 방어권**: 매달(유저 로컬) 2개, 이월 없음 — 놓친 날이 연속 최대 2일이고 그날 끝까지 구독 중(체험·유예 포함, `UserStatsService.entitledOn`)이면 방어권으로 연속을 잇되 일수에는 더하지 않는다(3일 + 2일 방어 + 실천 = 4일). 저장은 방어권 배치(아래 LUT-924)와 실천 반영 때(`user_stats.practice_shield_month`·`practice_shields_used`·`last_practice_shield_date`, Flyway gamification V1_1_5_003), 조회는 어제까지 놓친 날을 가상으로 방어해 현재값·이번 달 남은 방어권을 낸다(`UserStats.practiceViewAsOf`). 마이페이지 `user_info.practice_shields_remaining`·`last_practice_shield_date`. 최장·월간 리포트·업적의 실천 일수는 방어일을 세지 않는다.
- **연속 실천 저장·재계산 규칙**: ① 이력으로 다시 셀 때(`UserStats.rebuildPracticeStreak(dates, entitledOn)` — `last_practice_date` 가 NULL 인 유저의 첫 조회·첫 완료)도
  하루씩 반영할 때와 **같은 방어권 규칙**을 쓴다(이력 사이의 놓친 날도 그날 구독 중이었으면 잇고 쓴 방어권을 남긴다 — 예전엔 붙어 있는 날만 세어 구독자가 하루를 놓친 이력은 끊긴 것으로 나왔다).
  ② `recordMissionPractice` 는 `last_practice_date` 가 NULL 이면 **이력부터 채운 뒤** 반영한다 — 조회보다 완료가 먼저 오면(자동 종료 스케줄러 등) 1 로 저장돼 예전 연속을 다시 셀 기회가 사라진다.
  이력을 못 읽으면 저장하지 않고 비워 둔다(다음 조회·완료 때 다시 센다). ③ `UserStats` 는 `@DynamicUpdate`(바뀐 칸만 UPDATE) — 버전 칸이 없는 행을 여러 경로가 따로 고쳐,
  모든 칸을 다시 쓰면 먼저 읽고 나중에 커밋한 쪽(받은 좋아요 등)이 그날의 실천을 옛 값으로 지운다. ④ app 테스트 JVM 은 `user.timezone=UTC`(`app/build.gradle`) — 운영·CI 와 같게.
  개발 PC 시간대로 뜨면 H2 에서 DATE 칸이 저장 뒤 다시 읽을 때 하루 밀린다(`hibernate.jdbc.time_zone=UTC` 와 어긋남, 운영 PostgreSQL 은 해당 없음).
- **방어권이 쓰이는 시점·기록·알림** (LUT-924, `gamificationservice/stats/{application,scheduler}/PracticeShield*`): 예전(LUT-723)에는 방어권을 미리 쓰지 않았다(조회는 계산만, 다음 완료 때 차감) —
  "쓰인 순간"이 없어 알릴 수도 캘린더에 표시할 수도 없었다. 이제 **놓친 날이 끝난 직후 배치가 실제로 쓴다.**
  - **배치** `PracticeShieldScheduler`(10분마다, ShedLock) → `PracticeShieldBatchService.run`: ① 최근 3일 안에 권한이 있던 구독자 중 연속이 이어진 마지막 날이 며칠 전인 유저(`UserStatsRepository.findPracticeShieldCandidateUserIds` — 거친 조건)를 골라
    유저마다 `UserStatsService.shieldMissedPracticeDays` — 유저 로컬 자정 + `app.practice-shield.day-end-grace-minutes`(기본 30, 자정 자동 완료·자동 종료가 먼저 반영되게) 뒤에 어제까지의 놓친 날을 덮는다(`UserStats.shieldMissedDays`).
    규칙은 그대로(연속 최대 2일·그날 끝에 구독 중·한 달 2개). 덮을 수 없으면 아무것도 바꾸지 않는다(연속은 끊긴 것). 몇 번 돌려도 같다.
    ② 알림 대기 기록을 **방어된 다음 날, 유저 로컬 `app.practice-shield.notify-hour`(기본 9)시 이후**에 알린다(`PracticeShieldNotifyTxService` — 자정 직후 푸시를 피하고 문구가 "어제 …" 다). 그날을 넘긴 기록은 알리지 않고 닫는다.
    끄기 `app.practice-shield.batch.enabled=false`(test 프로필은 꺼 둠).
  - **연속이 이어진 마지막 날** `UserStats.practiceCoveredThrough()` = 마지막 실천일, 그 뒤 방어된 날이 있으면 마지막 방어일. 방어권은 마지막 실천 다음 날부터 차례로만 쓰이므로 그 사이는 모두 방어된 날이다.
    `planShields`·`recordPractice`·`practiceViewAsOf` 가 이 날 다음부터 본다 — **`lastPracticeDate` 만 보고 "어제 실천했는가"를 판단하는 코드를 새로 쓰지 말 것**(이미 방어된 날을 다시 세어 방어권을 두 번 쓴다).
    배치보다 실천이 먼저 오면 완료 반영이 남은 날만 같은 규칙으로 덮는다. 이미 방어된 날에 늦게 도착한 완료는 무시한다.
  - **기록 `practice_shield_log`**(gamification, Flyway `V1_2_0_004` — 유저·날짜당 1행, `notified_at` NULL = 알림 대기): 배치·완료 반영·이력 재계산이 덮은 날을 `ON CONFLICT DO NOTHING` 으로 넣는다. 미션 취소로 방어가 되돌려지면(`undoMissionPractice`) 그 뒤 날짜의 기록을 지운다.
    마이그레이션은 표가 생기기 전의 방어를 `user_stats.last_practice_shield_date` 하루만 옮긴다(알림 없음). 완전 삭제 스크립트에 포함.
  - **알림 `PRACTICE_SHIELD_USED`**(kernel `PracticeShieldUsedEvent` → `NotificationEventListener`): MISSION 카테고리(끌 수 없음, 방해금지 시간엔 푸시만 빠짐), referenceId = 방어된 날 epochDay(같은 날 한 번), `{0}` = 알리는 시점의 이번 달 남은 방어권, 이동 `/mission`. 알림 목록에도 쌓인다.
  - **화면 값**: 마이페이지 `user_info.practice_shields_remaining`(원래 있던 값 — 웹이 구독자에게만 행으로 보여 준다) · 월별 캘린더 `GET /missions/executions/monthly` 의 `shielded_dates[]`("yyyy-MM-dd", 그 달 1일~말일, `GamificationQueryFacade.findPracticeShieldDates` — 조회 실패는 빈 목록).
    날짜는 유저 `preferred_timezone` 로컬 날짜다(캘린더의 다른 값은 `X-Timezone` 기준이라 기기 시간대가 다르면 하루 어긋나 보일 수 있다).
  - 통합 테스트 app `PracticeShieldFlowIntegrationTest`(H2).
- **UI 환경설정**: `GET/PUT /api/v1/users/me/preferences` — 기기 간 동기화되는 화면 토글(완료 미션 접기 등). 알림 설정
  (`/api/v1/notifications/preferences`)과 별개 테이블(`user_ui_preference`). **홈 피드 카테고리 필터**:
  `home_feed_category_ids: number[]` — **빈 배열 = 전체**, null = 변경 없음(부분 업데이트). 쉼표 구분 VARCHAR(500) 컬럼을
  `LongListConverter`로 변환하며 빈 목록은 NULL 저장. 저장 시 **존재하지 않는 카테고리 ID는 400이 아니라 조용히 제거**(클라이언트
  카테고리 캐시 30분 지연 대비), 비활성은 저장하고 클라이언트가 적용 시 걸러낸다. 카테고리 조회(meta_db) 실패 시 검증 없이 저장.
- **자동 번역**: UI 환경설정 `auto_translate: boolean`(`user_ui_preference.auto_translate` BOOLEAN NOT NULL DEFAULT TRUE, Flyway user `V1_2_0_003`) — 사용자 글(피드·댓글·길드 글)에 번역문을 **기본으로** 보여 줄지. 행이 없는 유저는 `true`, null = 변경 없음. **화면의 기본 표시만 바꾼다** — 서버는 이 값과 상관없이 응답에 `translation` 을 싣는다(끈 유저의 번역 생략은 아직 없음).
- **레벨업 구독 권유 기록**: UI 환경설정에 계정 기준 값 3개 — `subscription_offer_dismiss_count`(구독 화면의 "나중에" 를 누른 횟수, 기본 0) · `subscription_offer_last_auto_at`(구독 화면에 마지막으로 자동 이동한 시각, UTC, 없으면 null) · `subscription_offer_shown_levels: number[]`(이미 권유한 레벨, 오름차순, 기본 빈 배열). `user_ui_preference` 칸 3개(INTEGER NOT NULL DEFAULT 0 · TIMESTAMP · 쉼표 구분 VARCHAR(2000)), Flyway user `V1_2_2_001`. 기기에만 저장하면 재설치·다른 기기에서 다시 권유하므로 계정에 둔다.
  **권유를 띄울지(자동 이동·버튼·30일 간격·"나중에" 2번)는 웹이 판정하고, 서버는 저장하고 돌려주기만 한다.**
  - **GET·PUT 응답에 세 필드를 늘 싣는다** — 값이 기본값이어도, 시각이 null 이어도 키가 있다. 웹(`level-up-offer-state.ts`)은 세 필드 중 하나라도 있으면 이 값을 아는 서버로 보고, 하나도 없으면 구 서버로 보아 PUT 을 보내지 않고 기기 저장만 쓴다. **응답 DTO 에 NON_NULL 을 걸지 말 것.**
  - PUT 은 다른 필드처럼 부분 수정 — null(또는 보내지 않음) = 변경 없음(시각은 지울 수 없다). 횟수·시각은 **보낸 값으로 바꾸고**(더하지 않는다), 목록은 **통째로** 바꾼다(빈 배열 = 비움). 합치는 일(기기 값과 서버 값 중 큰 쪽·합집합)은 웹이 하고 보낸다.
  - 범위 밖 값은 **거절하지 않고 다듬는다**(이 저장은 화면 흐름 뒤에서 조용히 돌아, 값 하나로 저장 전체를 끊지 않는다): 횟수는 0~9,999 로 맞추고, 레벨은 null·1~99,999 밖·중복을 빼고 오름차순으로, 300개를 넘으면 **높은 레벨 쪽**을 남긴다(레벨은 올라가기만 한다. 다섯 자리 × 300개 = 1,799자라 칸 안에 든다). 시각은 초 아래를 버린다.
  - 시각은 `LocalDateTime` — UTC 를 시간대 표시 없이 받고(`2026-12-18T01:23:45`, 끝의 `Z` 는 받는다) 응답은 다른 시각 필드처럼 `2026-12-18T01:23:45Z` 로 나간다. 읽을 수 없는 시각(`+09:00` 같은 오프셋 포함)·숫자가 아닌 횟수는 형식 오류 400.
  - 실제 저장·부분 수정은 app `UserUiPreferenceSubscriptionOfferIntegrationTest`(H2).
- **나의 미션 길드별 묶음** (LUT-877): 웹 나의 미션이 길드 미션을 길드별 접이식 묶음으로 나눈다. 서버는 두 값만 준다 — ① UI 환경설정 `mission_collapsed_guild_ids: number[]`(접어 둔 길드 ID, `user_ui_preference.mission_collapsed_guild_ids` 쉼표 구분 VARCHAR(1000), Flyway user `V1_2_0_002`): **빈 배열 = 모두 펼침**, null = 변경 없음, 통째로 바꾼다. null·0 이하·중복은 빼고 50개까지, **길드가 지금 있는지는 검사하지 않는다**(탈퇴·해체된 길드 ID 가 남아도 화면이 무시 — 저장이 길드 DB 에 끌려가지 않게). ② `GET /api/v1/bff/mission/today` 의 `joined_guild_ids: number[]` = 내가 가입한 길드 ID, **가입한 순서**(`GuildMemberRepository.findActiveGuildIdsByUserIdOrderByJoined` — `joined_at` 오름차순, 활성 멤버·활성 길드만; JPQL 은 app `GuildJoinedOrderQueryIntegrationTest`). 묶음 순서로 쓰며 조회 실패는 빈 목록(오늘의 미션은 그대로 내려간다). 길드 ID·이름은 원래 `my_missions[].guild_id`(문자열)·`guild_name` 으로 온다.
- **홈 피드 카테고리 멀티셀렉트**: `GET /api/v1/feeds/public`·`GET /api/v1/bff/home`에 `categoryIds`(쉼표 구분 또는 반복,
  OR 조건) 추가. 비어 있으면 전체, 있으면 구버전 단일 `categoryId`는 무시(앱 호환용 유지). Featured 피드는 선택 카테고리 순서대로
  합쳐 첫 페이지에만 붙인다. BFF 공개 길드 섹션은 카테고리가 **정확히 1개**일 때만 카테고리별 조회. **MVP(`/bff/home/mvp`)는 항상
  전체 카테고리** — 프론트가 카테고리를 넘기지 않는다. 웹은 로그인 유저의 저장값을 RSC 프리페치(`bff-home-server.ts`)가 먼저 읽어
  첫 피드를 그 카테고리로 받아와 "전체→필터" 플리커를 없앤다.

## 좋아요 주기 업적 (`gamificationservice/stats/application/LikeGivenService`)

업적 판정 필드 **`givenLikeCount`**(표준 이름 `totalLikesGiven`, 데이터 소스 `USER_STATS`, 어드민 선택지 "준 좋아요 수") = 좋아요를 누른 **서로 다른 게시물 수 + 서로 다른 댓글 수** — `user_stats.total_likes_given`(Flyway gamification `V1_2_0_002`).
받은 좋아요(`receivedLikeCount` = `total_likes_received`)와 달리 **취소해도 줄지 않는다**.

- **세는 규칙**: 좋아요를 **켤 때** `like_given_log`(`user_id, target_type FEED|COMMENT, target_id` 유니크)에 `ON CONFLICT DO NOTHING` 으로 넣어 1행이면 +1(원자적 `UPDATE … + 1` — `UserStats` 에 `@Version` 이 없어 엔티티로 올리면 동시 요청에서 한 건을 잃는다).
  같은 대상의 취소·재클릭은 다시 세지 않고, 취소는 기록을 지우지도 수를 줄이지도 않는다. 게시물·댓글이 지워져도 그대로(feed_db 와 FK 없음). 게시물과 댓글은 ID 가 겹쳐도 다른 대상.
  **내 게시물·내 댓글은 세지 않는다** — 판단은 feed(`FeedCommandService`)가 한다(내 피드 좋아요는 원래 `error.feed.self_like` 로 막히고, 내 댓글 좋아요는 눌리지만 파사드에 기록을 넘기지 않는다).
- **누적 수 컬럼은 엔티티로 쓰지 않는다**: `UserStats.totalLikesGiven` 은 `insertable/updatable = false`·setter 없음 — 같은 유저의 다른 통계 갱신(받은 좋아요·미션 완료)이 먼저 읽은 옛 값으로 덮어쓰지 못하게 한다(app `LikeGivenFlowIntegrationTest` 가 확인. 지금은 `UserStats` 가 `@DynamicUpdate` 라 바뀐 칸만 쓰지만, 엔티티로 +1 하면 동시 요청에서 한 건을 잃는 것은 그대로다).
  **이 컬럼을 바꾸는 새 경로는 `UserStatsRepository` 의 네이티브 UPDATE 로만** 만들 것.
- **업적 판정**: +1 됐을 때만 `AchievementCheckRequestedEvent(USER_STATS)` → 커밋 뒤 비동기 판정 → 달성하면 보상 칭호 자동 수령(받은 좋아요·출석과 같은 경로, 웹 칭호 획득 모달). feed 트랜잭션 안에서 불려도 **gamification 커밋 뒤**에 돈다(다른 트랜잭션 매니저가 시작되면 Spring 이 feed 쪽 동기화를 잠시 내려놓는다). feed 쪽이 그 뒤 롤백돼도 기록·+1 은 남는다(같은 대상이라 다시 눌러도 두 번 세지 않는다).
- **응답** `POST /api/v1/feeds/{id}/like`·`/comments/{commentId}/like` 의 `value.given_like{counted, total, next_required, remaining, achieved}`(추가 필드, 웹 토스트):
  `counted` = 이번 요청으로 +1 됐는가(재클릭·취소·내 댓글 false) · `total` = 지금 누적 · `next_required` = **활성** `givenLikeCount`/`totalLikesGiven` 업적의 `required_count` 중 total 보다 큰 가장 작은 값(하드코딩 없음, `GivenLikeMilestoneReader` — 숫자만 인스턴스 로컬 60초 메모 `achievement.given-like.milestone-cache-seconds`) · `remaining` = 그 차 · `achieved` = **이번 +1 로 total 이 단계 값과 정확히 같아졌는가**(`counted` false 면 항상 false, 업적 판정 결과가 아니라 단계 값과의 일치만 본다 — 웹은 true 면 토스트 대신 칭호 모달만).
  전부 달성·업적 없음이면 `next_required`·`remaining` null(마지막 단계를 달성한 요청은 `achieved: true` + 둘 다 null). **게이미피케이션 처리가 실패해도 좋아요는 성공**하고 `given_like` 는 필드는 있되 `null`. 내 통계 응답(`GET /api/v1/achievements/stats/my`)에도 `total_likes_given` 추가.
- **백필**: 배포 뒤 운영자가 `POST /api/internal/feeds/given-likes/backfill` 을 **한 번** 부른다(서버 기동 자동 실행 없음, `FeedGivenLikeBackfillService`) — 지금 켜져 있는 남의 피드·댓글 좋아요로 기록을 채우고 등장한 유저의 누적 수를 기록 수로 맞춘다. **업적 판정·알림 없음**(배포 직후 칭호 알림이 몰리지 않게 — 그 유저의 다음 새 좋아요 때 판정이 돌며 이미 넘은 단계 칭호가 한꺼번에 지급된다, 그 요청의 `achieved` 는 단계와 정확히 같을 때만 true). 멱등. 상세 `docs/INTERNAL_API.md`.
- 파사드 `GamificationQueryFacade.recordLikeGiven`·`getGivenLikeProgress`·`backfillGivenLikes`·`syncGivenLikeTotals`(DTO `GivenLikeProgressDto`·`GivenLikeBackfillItem`, enum `LikeTargetType` — platform kernel). 업적 행(체크로직 `USER_STATS`·`givenLikeCount`·`GTE` + 단계별 업적·칭호)은 어드민 마스터 데이터.

## 홈 화면 위젯

앱 홈 화면 위젯(작은 크기, iOS WidgetKit·안드로이드 Glance — RN LUT-777)이 **연속 실천 일수**와 **시간대·오늘 완료 여부에 따라 바뀌는 문장**을 보여 준다. "지금 n명이 미션 중" 은 없다.

- **API** `GET /api/v1/widget/summary`(로그인, `BffWidgetController`) → `{practice_streak_days, completed_today, server_time(UTC Instant), timezone, messages[{id, start_hour, end_hour, condition, text}], streak_colors[{min_days, max_days, color}]}`.
  `practice_streak_days` = 프로필 값(`GamificationQueryFacade.getPracticeStreak`, 방어권 반영). `completed_today` = 마지막 실천일(유저 `preferred_timezone` 로컬, 없거나 잘못되면 Asia/Seoul)이 오늘 이후인가 — 유저 자정에 false 로 바뀐다.
  연속 실천 조회가 실패하면 0 으로 덮지 않고 오류를 낸다(위젯은 마지막 값 유지). 비로그인 위젯은 서버를 부르지 않는다(앱 고정 문구).
- **문장은 전부 내려 주고 위젯이 고른다** — 위젯은 서버를 자주 못 부르므로 시간대 경계마다 저장된 목록으로 다시 그린다. `text` 는 Accept-Language(ko·en·ja·ar·zh, 없거나 모르면 en) 문장, 비면 en → ko. `{streak}` 는 위젯이 바꾼다.
  같은 시간대·조건에 여러 개면 위젯이 무작위로 하나.
- **문장 `widget_message`**(meta_db, Flyway `meta/V1_1_6_001` — 초기 8개 = 아침 6~12·낮 12~18·저녁 18~22·밤 22~6 × 완료 전·후): 시간대는 유저 로컬 `[start_hour, end_hour)`(0~23 / 1~24, 같으면 400), **start > end 면 자정을 넘는 구간**(`WidgetHourRange`). 조건 컬럼 이름은 `done_condition`(API 는 `condition`: `NOT_DONE`·`DONE`·`ALL`). ko 필수·120자.
  어드민 내부 API `/api/internal/widget-messages`(`docs/INTERNAL_API.md`) — 목록 응답 `gaps` 가 완료 전·후 각각 활성 문장이 안 걸리는 시각(어드민 "빈 시간대" 경고).
- **문장 배경 이미지** (LUT-797, `widget_message.background_image_url`, Flyway `meta/V1_1_6_002`): 어드민이 문장마다 배경 이미지를 첨부하면 `messages[].background_image_url`(절대 URL, 없으면 null = 하얀 배경 — 추가 필드라 구앱 위젯은 무시)로 내려가고, 위젯이 갱신 때 받아 기기에 저장해 그 문장의 배경으로 그린다. 업로드 `POST /api/internal/widget-messages/images`(JPG·PNG 1MB 이하, 확장자가 아니라 내용 헤더로 판정 → `WidgetMessageImageService`) → prod `S3WidgetImageStorageService`(키 `widget/{uuid}.{ext}`, Content-Type 은 확장자에서 정함), 그 외 `LocalWidgetImageStorageService`(`uploads/widget/`, `WidgetImageWebConfig` 정적 서빙, 절대 주소는 `app.upload.widget-image.public-base-url` — 기본값이 탑 이미지의 `app.upload.tower-image.public-base-url` 을 따라가 config 추가 없음). 문장에는 **업로드 API 가 발급한 주소만**(아니면 400 `080205` — 위젯이 임의 외부 주소를 받아 가지 않게), 수정 요청의 null = 그대로·빈 문자열 = 지움. 바꾸거나 지워 어느 문장도 안 쓰는 파일은 커밋 뒤 삭제한다(올리고 저장하지 않은 파일은 남는다). 오류 `080203`(형식·크기)·`080204`(저장 실패).
- **'N일' 숫자 색 구간** (LUT-816, `widget_streak_color`, Flyway `meta/V1_1_6_003` — 초기 1~7 `#1dec06`·8~30 `#00f9ff`): 위젯의 연속 실천 일수 숫자 색을 어드민이 구간으로 정한다. **문장마다가 아니라 구간 한 벌을 모든 문장에** 쓴다. 구간은 `[min_days, max_days]` 양끝 포함, `max_days` null = 끝 없음(이상). 위젯 요약의 `streak_colors`(전체, 시작 일수 순 — 추가 필드라 구앱 위젯은 무시)를 받은 위젯이 N 이 드는 구간의 색으로 숫자를 그리고, **드는 구간이 없으면(빈 목록·0일·끝이 있는 마지막 구간 뒤) 지금 색**(배경 없음 = 보라색 계열, 배경 이미지 위 = 흰색). 어드민 내부 API `GET/PUT /api/internal/widget-messages/streak-colors` — PUT 은 **보낸 목록으로 통째로 바꾼다**(빈 목록 = 모두 지움, 최대 20개, 색 `#rrggbb`). 규칙은 `WidgetStreakColorRule`: 겹치면 400 `080206`(끝 없는 구간은 마지막에만), 구간 사이가 비면 400 `080207`(다음 구간은 앞 구간 끝 + 1 에서 시작), 항목 형식 오류는 Bean Validation 400. 조회는 문장과 같은 60초 로컬 메모(`WidgetStreakColorService`)이고 **조회 실패는 위젯 요약을 막지 않는다**(마지막 메모, 없으면 빈 목록 = 기본 색).
- **운영 초기 데이터는 Flyway 가 아니라 SQL 레포 스크립트가 한 번 옮긴다** (LUT-817): dev 어드민에서 다듬은 위젯 문장·'N일' 색 구간·첫 미션 추천(`recommended_mission`)은 v1.1.6 운영 배포 때 `level-up-together-sql/done/migration/1.1.6/apply_prod_v116.sh`(`seed-dump` → `seed-assets` → `seed-rehearse` → `seed-apply` → `seed-verify`)로 넣는다 — 배포 직전에 dev 에서 다시 뽑아야 하고 배경 이미지를 S3 `widget/` 로 복사해야 하며, Flyway 파일은 dev 에도 적용돼 한 번 적용되면 고칠 수 없기 때문이다. 스크립트는 표마다 **운영 표가 Flyway 초기 데이터 그대로일 때만**(행 수 8·2·6, 수정된 행 없음, 추천은 그 추천으로 만든 미션 0) 바꾸고 다시 돌리면 건너뛴다. 그래서 **이 세 표의 Flyway 시드 행 수를 바꾸는 마이그레이션을 더하면 스크립트의 `SEED_COUNT_*` 도 같이 고칠 것**(안 고치면 "초기 상태가 아니다" 로 건너뛴다 — 안전한 쪽으로 실패). `seed-apply` 는 product 배포 뒤·웹 배포 전에 돌린다.
- **캐시는 Redis 가 아니라 인스턴스 로컬 메모**(`WidgetMessageService`, `widget.message.cache-seconds` 기본 60초, 쓰기 때와 커밋 뒤 비움, 조회 실패는 마지막 메모) — Redis 캐시 직렬화(`NON_FINAL` 타입 정보)가 record 를 되살리지 못하고, 엔티티 캐시는 컬럼 추가 뒤 옛 값이 남는다(LUT-534).
- 웹은 미션 완료·취소·로그인·로그아웃 때 브릿지 `widgetRefresh` 로 앱에 즉시 갱신을 알린다.
- **위젯 호출은 DAU 가 아니다**: 위젯이 30분마다 부르므로 활동 수집에서 `/api/v1/widget/**` 를 뺀다 — 세면 위젯을 둔 유저가 매일 활동으로 잡혀 DAU·리텐션이 부풀려진다.

## 길드 활동 포인트

길드 **랭킹·레벨의 기준은 누적 EXP 가 아니라 활동 포인트**다 (EXP 는 표기용 잔존).
유저 1명 하루 점수 = `floor(min(하루 길드미션 EXP, 60) / 10)` (상한 6점, `guild.point.*` 설정값,
기본 10/60). 적립은 건별이 아니라 **유저×일자 누적 차분**(`GuildPointService` + `guild_member_daily_point`
uk 멱등) — 쪼개서 수행해도 몰아서 한 것과 같은 점수. "하루" 경계는 **KST**. 포인트는 단조 증가만
(회수·리셋 없음, saga 보상도 EXP 만 차감 — 유일한 예외는 완료한 길드 미션 수행 취소 LUT-860: 그 수행으로 쌓인 포인트를 뺀다. 길드 레벨은 그대로). 레벨 판정은 `guild_level_config.cumulative_point`
(자동계산 `required_point(L)=30×(L-1)`), 랭킹은 `GET /api/v1/guilds/ranking` (비로그인 허용,
포인트 DESC → lastPointAt ASC → id) — **프론트 클라이언트 재정렬 금지**.

## 길드 정원 — 레벨 정원 + 추가 정원

크루 하나를 길드 하나에 담으려면 레벨 정원(운영 길드 10~13명)으로는 모자라, 어드민이 길드마다 추가 정원을 얹는다.

- **정원 = 레벨 정원 + 추가 정원**: 레벨 정원 = `10 + (길드 레벨 − 1)`(`Guild.maxMembersForLevel`), 추가 정원 = `guild.extra_max_members`(기본 0 — Flyway guild `V1_2_2_001`, NOT NULL DEFAULT 0·0 이상 CHECK).
  `guild.max_members` 는 지금처럼 **실제 정원**을 담는다 — 가입·초대·초대 링크의 정원 검사와 사용자 응답의 `max_members` 가 모두 이 칸을 읽는다(사용자 응답에 새 필드는 없고 값만 커진다).
- **정원을 다시 계산하는 곳은 둘**(`Guild.recalculateMaxMembers()`): ① 추가 정원을 바꿀 때(`Guild.changeExtraMaxMembers` — 추가 정원에는 setter 가 없다) ② 길드 레벨을 다시 판정할 때(`GuildExperienceService.processLevelUp`, 길드 경험치를 적립할 때마다).
  레벨을 내리지 않는 두 경로(다시 판정한 레벨이 지금보다 낮음 — "Redis Caching" 절)는 레벨이 그대로라 정원도 손대지 않는다(낮게 나온 레벨의 정원으로 줄이지 않는다).
  **`max_members` 를 직접 고치는 새 경로를 만들지 말 것** — 다음 경험치 적립 때 공식값으로 덮인다. 정원을 늘리려면 추가 정원을 바꾼다.
- **어드민 내부 API** `PATCH /api/internal/guilds/{id}/extra-max-members` 본문 `{extra_max_members}` → 길드 상세와 같은 응답. 어드민 길드 응답(상세·목록·활성 토글)에 `extra_max_members`·`level_max_members`(레벨 정원)가 붙는다. 범위는 0 ~ `guild.extra-max-members.max`(기본 500, `GuildExtraMaxMembersProperties`). 비활성·차단 길드에도 정할 수 있다.
- **거절은 4xx** (`GuildCapacityException` → `GuildExceptionHandler`, guildservice 패키지 한정 `HIGHEST_PRECEDENCE` — 탑 `TowerExceptionHandler` 와 같은 구조): 404 `040101` 길드 없음(`error.guild.not_found`) · 400 `040102` 값이 비었거나 범위 밖(`error.guild.extra_max_members.out_of_range`, `value{min_extra_max_members, max_extra_max_members}`) ·
  400 `040103` 새 정원이 지금 활성 길드원 수보다 작음(`error.guild.extra_max_members.below_member_count`, `value{current_member_count, level_max_members, requested_max_members, min_extra_max_members}`). `040103` 은 늘리든 줄이든 같다 — 저장한 뒤에는 늘 "정원 ≥ 길드원 수"이고, 받아들이는 가장 작은 값은 `max(0, 길드원 수 − 레벨 정원)`.
  어드민 화면은 admin-service 가 넘겨준 문구를 그대로 보여 주므로 **숫자(범위·지금 길드원 수)를 문구 안에** 넣는다 — 인자는 문자열로 넘긴다(app `GuildExtraMaxMembersMessageTest` 가 5개 언어를 확인).
  이 핸들러는 `GuildException` 만 받는다 — 길드 서비스의 예전 오류는 지금처럼 플랫폼이 처리한다(`CustomException("404", …)` = 500, `IllegalStateException`·`IllegalArgumentException` = 400 `000710`). 길드 코드 `04` 의 가운데 두 자리 `01` = 정원.
- **정원이 차서 가입·초대를 거절할 때는 400 `040104`** (`GuildCapacityException.guildFull()`, `error.guild.full`, `value` 없음): 사용자 API 여섯 곳 — 가입 신청·가입 승인·멤버 직접 초대(`GuildMemberService.requestJoin`·`approveJoinRequest`·`inviteMember`), 초대 발송·초대 수락(`GuildInvitationService.sendInvitation`·`acceptInvitation`), 초대 링크 참여(`GuildMemberService.joinByInviteLink` — 바로 가입 `addActiveMember` 와 승인 대기 신청을 새로 만들 때 둘 다).
  문구는 요청 언어(`Accept-Language`, 5개 언어)이고 웹은 이 `message` 를 전역 오류 모달에 그대로 띄운다. 예전엔 한국어 문구를 박은 `IllegalStateException` 이라 플랫폼이 그 문구를 그대로 내보냈고(400 `000710`, MessageSource 를 거치지 않는다) 다른 언어 화면에도 한국어가 보였다(LUT-1005) — 상태 코드 400 과 한국어 문구는 예전 그대로다.
  **400 인 것은 guildservice 패키지 컨트롤러에서 나갈 때뿐이다**(핸들러가 그 패키지 한정) — 지금 이 여섯 메서드를 부르는 곳은 길드 컨트롤러 셋(`GuildController`·`GuildInvitationController`·`GuildInviteLinkController`)뿐이고, 다른 패키지(BFF 등)의 컨트롤러가 부르게 되면 플랫폼이 500 으로 낸다. 길드 서비스의 다른 한국어 고정 문구(`IllegalStateException`·`IllegalArgumentException`)는 그대로 남아 있다 — 옮길 때는 이 예외처럼 `GuildException` 을 상속하고 5개 번들에 키를 넣는다.
  슬라이스 테스트(service)에는 문구 번들이 없어(`i18n` 은 app 모듈, `MessageConfig` 는 `@WebMvcTest` 에 안 올라온다) `GuildErrorMessageTestConfig` 가 같은 키의 문구를 따로 넣어 "요청 언어 문구가 나가는 길"만 보고, 실제 번들의 5개 언어 문구는 app `GuildFullMessageTest` 가 본다.
- **`Guild` 는 `@DynamicUpdate`(바뀐 칸만 UPDATE)**: 길드 행은 버전 칸이 없고 길드 미션 완료(경험치·포인트 적립)·어드민 저장·마스터 변경이 따로 고친다. 모든 칸을 다시 쓰면 먼저 읽고 나중에 커밋한 쪽이 그사이 커밋된 다른 칸을 옛 값으로 덮는다 —
  `@DynamicUpdate` 가 없으면 경험치 적립이 어드민이 방금 정한 추가 정원을 0 으로 되돌리고, 반대로 어드민 저장이 그사이 적립된 경험치를 지운다(오류 없음 — 추가 정원을 만들며 테스트로 확인했다, LUT-962. app `GuildExtraMaxMembersConcurrentWriteIntegrationTest` 가 두 방향을 막는다). `UserStats` 와 같은 까닭이다.
  남는 경우: 레벨이 오르는 적립과 어드민 저장이 겹치면 둘 다 `max_members` 를 써서 정원이 한쪽 계산으로 남을 수 있다 — 그 뒤의 경험치 적립이 정원을 다시 계산할 때(위 ②) 맞춰진다.
- 통합 테스트 app `GuildExtraMaxMembersFlowIntegrationTest`(H2 — 추가 정원 저장 → 가입이 열림 → 길드원 수보다 작은 값 거절 → 경험치 적립 뒤에도 유지).

## 길드 초대 링크 — 승인 가입 길드는 승인 대기 (`guildservice/application/GuildInviteLinkService`)

엔드포인트 표·응답 상세: [`docs/FEATURES.md`](docs/FEATURES.md) "초대 링크" 절.

- **링크로 참여했을 때 바로 가입되는지는 길드 종류로 갈린다** — 판정은 한 곳 `Guild.inviteLinkRequiresApproval()` = 공개 길드이고 승인 가입(`APPROVAL_REQUIRED`).
  공개 + 자유 가입 길드와 **비공개 길드(초대 전용 — 가입 방식 값과 상관없이)는 바로 가입**되고, 공개 + 승인 가입 길드는 가입시키지 않고 승인 대기 신청을 만든다(마스터·부길드마스터에게 가입 신청 알림 → 승인하면 가입).
  예전에는 어떤 길드든 링크로 바로 가입됐다 — 승인 가입 길드도 링크만 있으면 마스터 승인을 건너뛸 수 있었다(LUT-1027). **초대 링크에 응답·화면을 더할 때 "승인을 거치는가"를 따로 계산하지 말고 이 메서드를 쓸 것.**
- **응답** (웹과 약속한 이름 — 바꾸지 않는다, 모두 추가 필드): 참여 `POST /api/v1/guild-invite-links/{code}/join` 의 `value{guild_id, status, join_request_id}` — `status` 는 `JOINED`(바로 가입됐거나 이미 길드원)·`PENDING`(승인 대기)이고 **늘 싣는다**(`GuildInviteJoinResponse` 생성자가 null 을 받지 않는다), `join_request_id` 는 `PENDING` 일 때만.
  미리보기 `GET /api/v1/guild-invite-links/{code}` 의 `requires_approval`(길드 기준 — 누가 봐도 같다)·`join_request_pending`(승인을 거치는 길드에서 로그인한 내가 대기 중인가 — 비로그인·길드원은 false, 바로 가입되는 길드는 옛 대기 신청이 남아 있어도 false), 발급 `GET /api/v1/guilds/{guildId}/invite-link` 의 `requires_approval`. 세 값 모두 false 여도 키가 있다.
- **다시 눌러도 같다**: 이미 길드원이면 어떤 길드든 `JOINED`(신청을 만들지 않는다). 이미 대기 중인 신청이 있으면 새 신청도 알림도 만들지 않고 그 신청으로 `PENDING` — 가입 신청 API(`requestJoin`)가 이때 내는 오류("이미 가입 신청이 진행 중입니다")와 다르다(그쪽은 그대로다).
  정원이 차 있으면 새 신청을 만들지 않고 400 `040104`. 이미 낸 대기 신청은 정원이 찬 뒤에도 그대로 돌려준다(정원은 승인할 때 다시 본다).
- **신청 저장·알림은 가입 신청과 같은 코드**(`GuildMemberService.createPendingJoinRequest` — `requestJoin` 의 승인 가입 가지와 `joinByInviteLink` 가 함께 쓴다, 링크 쪽은 메시지 없음). 승인·거절도 기존 길(`approveJoinRequest`·`rejectJoinRequest`)이라 마스터 화면에는 구분 없이 보인다.
  **가입 신청을 만드는 새 길을 더하면 이 메서드를 쓸 것** — 따로 저장하면 알림·승인 처리가 갈라진다.
- ⚠ **`guild_join_request` 에는 (길드, 신청자) 유니크 제약이 없다** — 같은 사람의 요청 두 개가 동시에 오면 "대기 신청이 있는가"를 둘 다 없다고 읽고 두 줄을 만들 수 있다(가입 신청 API 도 같다).
  그래서 대기 신청을 다시 돌려주는 조회는 한 건을 기대하는 `findByGuildIdAndRequesterIdAndStatus`(두 줄이면 예외)가 아니라 `findFirst…OrderByIdAsc` 다. 두 줄 중 하나를 승인한 뒤 남은 줄을 또 승인하면 멤버 유니크 제약에 걸린다(`approveJoinRequest` 는 이미 길드원인 신청자를 가리지 않는다).
- 통합 테스트 app `GuildInviteLinkApprovalFlowIntegrationTest`(H2 — 참여 → 대기 신청 1행 → 다시 참여해도 1행·알림 1번 → 승인 → 길드원, 거절 뒤 재신청, 탈퇴·추방 이력, 정원, 바로 가입 길드).

## 길드 홈 목록 순서 · 활동 표시

길드 홈(`GET /api/v1/bff/guild/list`)의 **나의 길드**(`my_guilds`)·**추천 길드**(`recommended_guilds`)는 **서버가 순서를 정해** 내린다 — 프론트 재정렬 금지.

- **순서** (`guildservice/domain/policy/GuildHomeOrderPolicy`, 두 목록 공통): 최근 활동한 길드 → 레벨 높은 순 → 누적 활동 포인트 높은 순 → ID.
  나의 길드는 그 앞에 **내가 마스터인 길드**. 최근 활동은 **여부만** 본다(활동 시각으로 줄 세우지 않고, 대화와 미션은 같은 순위).
- **최근 활동** (`GuildRecentActivity`, 길드마다 `recent_chat`·`recent_mission` — 이 목록에서만 채움, 다른 길드 응답엔 없음 NON_NULL):
  - 방금 대화 = 단체채팅에 사람이 쓴 메시지(TEXT·IMAGE, 삭제·시스템 메시지 제외)가 `guild.home.recent-chat-minutes`(기본 30) 안에 있음 → `GuildChatActivityQueryService`
  - 방금 길드 미션 = 길드 미션(일반 `mission_execution` + 고정 `daily_mission_instance`)을 `guild.home.recent-mission-minutes`(기본 30) 안에 시작했거나 직접 완료함(4시간 자동 종료 제외) → `GuildMissionActivityQueryService`
  - 화면은 태그 줄에 하나만 보인다 — 둘 다 true 면 '미션'(웹 판정).
- **길드 서비스는 채팅·미션을 모른다**: BFF(`BffGuildService.loadRecentActivity`)가 두 서비스에서 길드 ID 집합을 모아 `GuildQueryService.getMyGuildsForHome`·`getRecommendedGuilds` 에 넘긴다.
  한쪽 조회가 실패하면 그쪽만 비운다(목록은 그대로). 캐시 없음 — 두 표 모두 작고 인덱스를 탄다.
- **추천 길드는 정렬한 뒤 페이지를 나눈다**: 공개·활성 길드의 정렬 값(`GuildOrderKey` — id·마스터·레벨·포인트)만 읽어 메모리에서 정렬하고, 그 페이지의 길드만 `findAllById` 로 조립한다.
  공개 길드가 수만 개로 늘면 DB 정렬로 바꿀 것. `/api/v1/guilds/my`·`/guilds/public`(지도·프로필 초대 등 다른 화면)은 그대로다.
- JPQL 4개(정렬 값 `findPublicGuildOrderKeys`·방금 대화 `findGuildIdsWithMessagesSince`·방금 길드 미션 `findGuildIdsWithActivitySince` 일반·고정)는 Mockito 로 검증되지 않아 app `GuildHomeListQueryIntegrationTest`(H2)가 실제 실행한다.

## 길드 마스터 자동 승계 (`guildservice/application/GuildMasterSuccession*`)

마스터가 오래 접속하지 않으면 가입 승인·길드 미션 관리가 멈춘다. 그래서 활동하는 길드원에게 마스터를 자동으로 넘긴다. 마스터가 회원 탈퇴할 때의 승계도 같은 기준이다.

- **"접속" = 출석**: 웹이 로그인한 사용자가 앱을 열 때 자동으로 출석을 찍으므로(`AutoAttendanceChecker`) 출석 행(`attendance_record`)이 곧 접속 기록이다. 날짜가 아니라 **출석 행이 만들어진 시각**(`created_at`, UTC)으로 본다 — 출석 날짜는 유저 시간대 날짜라 UTC 와 하루까지 어긋난다(`GamificationQueryFacade.findUserIdsAttendedSince`).
- **규칙 A — 3개월 미출석** (`GuildMasterSuccessionScheduler` 매일 10:00 KST → `GuildMasterSuccessionBatchService.run`): ① 활성 길드(신고로 정지된 길드 제외)의 마스터가 최근 `guild.master-succession.inactive-months`(3)개월 동안 한 번도 출석하지 않았으면 그 마스터에게 **예고**(`GUILD_MASTER_CHANGE_NOTICE`)하고 `guild_master_succession` 에 `NOTICED` 행을 남긴다. **넘겨받을 길드원이 없으면 예고하지 않는다**(다음 날 다시 본다). ② 예고한 뒤 `notice-days`(7)일이 지나도 마스터가 출석하지 않으면 넘긴다 — 앞선 마스터는 일반 길드원으로 남는다. 그사이 마스터가 출석했거나(`MASTER_ATTENDED`) 마스터가 바뀌었거나(`MASTER_CHANGED` — 직접 위임·회원 탈퇴) 길드가 해체·정지됐으면(`GUILD_CLOSED`) 예고를 거둔다. 기한에 넘겨받을 길드원이 없으면 `NOTICED` 로 둔 채 매일 다시 본다. 취소 판정은 출석 순간이 아니라 **다음 배치 때** 한다.
- **규칙 B — 마스터 회원 탈퇴** (`GuildMemberService.cleanupMembershipsForWithdrawnUser` → `GuildMasterSuccessionService.succeedOnWithdrawal`): 예고 없이 바로 넘긴다. 같은 기준으로 고를 길드원이 없으면(최근 출석한 길드원 없음) **예전 순서**(부길드마스터 → 먼저 가입한 순)로 넘기고(`selection = SENIORITY`), 길드원이 마스터뿐이면 예전처럼 길드를 해체한다.
  **회원 탈퇴로 길드에서 빠질 때는 단체채팅에 '길드를 떠났습니다' 메시지를 남기지 않는다**(일반 길드원·승계 뒤 빠지는 마스터 모두 — `cleanupMembershipsForWithdrawnUser` 는 `GuildMemberLeftChatNotifyEvent` 를 내지 않는다). 탈퇴한 유저의 정보는 길드원에게 알리지 않는다 — 예전에는 이 이벤트를 냈고, 정리가 도는 시점의 닉네임은 이미 익명화돼 있어 `탈퇴한 사용자님이 길드를 떠났습니다.` 가 쌓였다(LUT-972). 직접 나가기(`leaveGuild`)·추방(`kickMember`)의 메시지는 그대로다. 승계 알림(`GUILD_MASTER_ASSIGNED`·`GUILD_MASTER_CHANGED`) 문구에는 앞선 마스터의 이름도 바뀐 까닭도 없다.
- **대상자 고르기는 한 곳** `GuildMasterSuccessorSelector.select` (A·B 공용): 후보에서 빼는 사람 = 지금의 마스터 · 정지·탈퇴 계정(`UserQueryFacade.getActiveUserIds`) · 최근 3개월에 한 번도 출석하지 않은 길드원. 순서 = **그 길드의 길드 미션 참여 횟수**(많은 순) → **그 참여로 얻은 경험치**(많은 순) → 먼저 가입한 순 → 멤버 행 ID. 참여 = 수행을 시작했거나 직접 완료한 것(길드 홈 "방금 길드 미션"과 같은 기준 — `MissionQueryFacade.getGuildMissionParticipation`, 일반 + 고정 미션). **다른 길드의 마스터여도 넘겨받는다** — "한 사람은 길드 하나만 마스터" 제한은 길드를 새로 만들 때(`GuildService.createGuild`)만 본다. 그래서 한 사람이 여러 길드의 마스터일 수 있다: `GuildMemberRepository.findGuildMastership`(Optional 반환, 지금 호출처 없음)을 새로 쓰면 결과가 둘 이상일 때 예외가 난다.
- **마스터 변경 경로도 한 곳** `GuildMasterSuccessionService.changeMaster`: 멤버 역할·`guild.master_id`·승계 기록이 한 트랜잭션에서 바뀌고, 커밋 뒤 `GuildMasterAssignedEvent`(길드 마스터 업적 다시 보기)와 `GuildMasterSucceededEvent` 가 나간다 → 새 마스터 `GUILD_MASTER_ASSIGNED` 1건 + 나머지 길드원 `GUILD_MASTER_CHANGED` 1건씩(오래 출석하지 않아 넘어간 경우에는 앞선 마스터에게도, 탈퇴한 마스터에게는 안 보낸다). 세 알림 모두 GUILD 카테고리(유저가 끌 수 있음)·이동 `/guild/{id}`. 길드 이름은 받는 사람 언어로 번역하고(예고는 자기 길드라 원문), 새 마스터 닉네임을 못 읽으면 길드원 알림만 빠진다. 사용자가 직접 하는 마스터 위임(`transferMaster`)은 이 경로를 타지 않는다(알림·기록 없음 — 예고해 둔 행은 다음 배치가 `MASTER_CHANGED` 로 닫는다).
- **기록 `guild_master_succession`**(guild_db, Flyway `V1_2_1_001`): 예고 상태(`NOTICED`)와 이력(`TRANSFERRED`·`CANCELED`)을 한 표에 둔다. `reason` = `INACTIVE`/`WITHDRAWAL`, 새 마스터를 고른 근거(`selection`·`participation_count`·`participation_exp`)를 함께 남긴다. `NOTICED` 는 길드마다 하나(부분 유니크 인덱스 `uk_guild_master_succession_noticed`) — 배치가 겹쳐도 예고가 두 번 나가지 않는다. 완전 삭제 스크립트에 포함.
- **출석 조회 이상 방어**: 마스터가 5명 이상인데 출석한 마스터가 한 명도 없다고 나오면 조회가 잘못된 것으로 보고 새 예고를 하지 않는다(error 로그) — 조회 이상 하나로 모든 마스터에게 예고가 나가는 것을 막는다. 그래서 `GamificationQueryFacade.findUserIdsAttendedSince` 는 기본 구현이 없는 추상 메서드다(빈 집합을 돌려주는 기본 구현은 "아무도 출석하지 않았다"가 된다).
- 설정 `guild.master-succession.enabled`(배치만 끈다 — 탈퇴 승계는 늘 한다, test 프로필은 꺼 둠)·`inactive-months`·`notice-days`·`cron`. dev 에서 확인할 때는 config 로 `cron` 을 자주 돌게, `notice-days` 를 0 으로 둔다.
- **첫 배포 때**: 그날 10:00 KST 배치가 마스터가 3개월 넘게 출석하지 않은 모든 길드에 한꺼번에 예고하고, 7일 뒤 한꺼번에 넘긴다.
- 통합 테스트 app `GuildMasterSuccessionFlowIntegrationTest`(H2 — 출석 시각·참여 합계 JPQL, 예고 → 대기 → 승계 → 알림, 출석으로 취소, 탈퇴 승계).

## 닉네임 옆 국기

상세(엔드포인트 표·반영 경로): [`docs/FEATURES.md`](docs/FEATURES.md) "닉네임 옆 국기" 절(2단계 표 포함).

- **필드**: `users.country_code`(ISO 3166-1 alpha-2 대문자, NULL = 안 고름) · `users.show_country_flag`(기본 false) — Flyway user `V1_2_0_004`(CHECK 두 개: 대문자 두 글자 · 국가 없이 표시 금지). 로그인 IP 국가(`last_login_country_code`)와 다르다. 탈퇴 익명화 때 지운다.
- **설정** `PUT /api/v1/mypage/country {country_code, show_country_flag}` → 저장한 내 값. 국가는 공백 제거·대문자로 받고 `Locale.getISOCountries()` 밖이면 400 `030201`, null·빈 값이면 국가를 지우고 표시도 끈다, 국가 없이 표시를 켜면 400 `030202`, 표시 값이 빠지면 false (`CountrySettingExceptionHandler` — 마이페이지 패키지 한정 400). 마이페이지 `user_info.country_code`·`show_country_flag` = 내 값(표시를 꺼도 국가는 내려간다).
- **공개 값 `country_code`** = 표시를 켠 경우에만 코드, 아니면 null — `Users.getPublicCountryCode()`. **공개 응답·스냅샷·이벤트에는 반드시 이 값**(숨긴 국가가 어떤 응답에도 나가면 안 된다). 프로필(`PublicProfileResponse`)·피드 글·댓글(`ActivityFeedResponse`·`FeedCommentResponse`, 스냅샷 `user_country_code`)·레벨 랭킹(`LevelRankingResponse` — `RankingResponse` 는 닉네임이 없어 붙이지 않았다)·길드원(`GuildMemberResponse`)·탑 presence/`ENTER`(`TowerPresence`/`TowerPresenceView`, NON_NULL).
- **반영 경로**: 저장 → `userProfile` evict(지금 + 커밋 뒤) → `UserProfileChangedEvent.countryCode`(platform kernel, **공개 값**) → 피드 글·댓글 스냅샷 일괄 UPDATE(`FeedProfileSnapshotEventListener`, 닉네임과 같은 경로) + 탑에 있으면 presence 다시 채우고 `ENTER`(`TowerAvatarChangeListener.onProfileChanged`, `fallbackExecution`). 받는 쪽은 이벤트 값으로 **덮어쓰므로 `UserProfileChangedEvent` 를 내는 모든 곳은 지금 공개 국가를 실어야 한다**(닉네임·사진 변경·레벨업 재발행 모두 싣는다 — 4값 생성자는 `@Deprecated`, 국가 null).
  새 피드는 만들 때 찍는다 — 직접 작성·댓글은 프로필, 시스템 피드·미션 공유 피드는 `UserQueryFacade.getPublicCountryCode`(users 한 행).
- **캐시**: `UserProfileInfo.countryCode`(공개 값)가 `userProfile`(5분)에 들어간다. 배포 시점엔 모두 null 이라 옛 캐시 JSON 의 빈 값이 맞는 값 — 키 버전 불필요. 참고로 이 캐시는 record 를 되살리지 못해(`NON_FINAL` 타입 정보) 실제로는 매번 원본 조회로 떨어진다(기존 동작).
- **2단계**: 채팅·DM·친구·차단·받은 요청·통합 검색·길드 게시판/댓글·미션 댓글·가입 신청·길드 초대·받은 선물·홈/시즌 MVP·탑 채팅·NPC 쪽지. **필드 이름 = 그 객체의 닉네임 필드에서 `nickname` → `country_code`**(`sender_country_code`·`user_country_code`·`other_user_country_code`·`friend_country_code`·`requester_country_code`·`author_country_code`·`inviter/invitee_country_code`, `author_name` 옆은 `author_country_code`) — 웹과 약속한 규칙이라 새 곳도 따를 것.
  작성자가 여럿인 목록은 **스냅샷 컬럼 없이 조회 때 묶음**으로 읽는다 — `global/country/PublicCountryCodes.load(userQueryFacade, ids)` → `UserQueryFacade.getPublicCountryCodes`(platform kernel, product 는 `users` PK IN 한 번·500개씩, 켠 유저만 맵에). 실패하면 국기 없이 응답. 탑 채팅 이력(Redis)은 조회 때 다시 채운다. 홈·시즌 MVP 캐시는 `UserProfileChangedEvent` 에 비운다(`HomeCacheEvictListener.handleProfileChanged`). 알림 목록은 보낸 사람 필드가 없어 대상 아님.

## 고객 문의 — 비로그인 접수 (supportservice)

문의는 product 가 저장하지 않는다 — admin-service 로 넘겨 `admin_db.customer_inquiry` 에 쌓고, 답변도 어드민에서 한다(`AdminInquiryFeignClient`).

- **비로그인도 접수한다**: 계정 문제(로그인 불가·탈퇴·결제)로 문의하는 사람은 로그인하지 못하는 경우가 많다. 문의 유형 `GET /api/v1/support/inquiries/types` 와 접수 `POST /api/v1/support/inquiries`
  두 개만 비로그인 허용(`SecurityConfigPublicEndpointTest`), 내 문의 목록·상세(`GET /support/inquiries`·`/{id}`)는 로그인 전용.
- **비로그인 접수** (`CustomerInquiryService.createGuestInquiry`): 요청 본문의 `email`(답변 받을 주소, 선택 필드)이 **필수**다. 순서 = 이메일 형식(254자 이하·주소 모양) 400 `000301` →
  내용 5000자 초과 400 `000303` → 접수 횟수 429 `000302` → 어드민에 `X-User-Id` 없이 전달(어드민은 유저 ID 없이 저장, `guest: true`). 거절은 `GuestInquiryException` →
  `GuestInquiryExceptionHandler`(이 컨트롤러 한정 `HIGHEST_PRECEDENCE` — 플랫폼은 `CustomException` 을 500 으로 낸다). 로그인 접수는 예전 그대로이고 본문 `email` 은 무시한다(계정 이메일 사용).
- **접수 횟수 제한** (`GuestInquiryRateLimiter`, Redis 고정 창 — 로그인 없이 열린 쓰기 경로라 네 겹, 앞 단계를 통과한 요청만 다음 단계에서 센다):
  ① 같은 IP 1시간 5건·하루 20건 — **IPv6 는 앞 64비트(/64)가 같으면 같은 IP**(한 회선이 뒷자리를 마음대로 바꾼다) ② 같은 망(IPv4 /24·IPv6 /48) 1시간 15건·하루 60건 — 한 곳에서 주소만 바꿔 가며 보내는 경우
  ③ 같은 이메일 1시간 3건·하루 10건(키에 원문 대신 SHA-256 앞 32자리, 소문자·공백 제거 후) ④ **비로그인 접수 전체** 1시간 300건·하루 1500건. 설정 `app.support.guest-inquiry.{ip,network,email,total}-per-{hour,day}`·`fallback-per-hour`, IP 는 `ClientIpResolver` 값.
  ④ 는 여러 망에 흩어진 주소로 쏟아붓는 경우의 차단기다 — 넘으면 그 창 동안 **비로그인 창구 전체가 429**(로그인 접수는 그대로). 창구가 잠시 닫히는 쪽과 어드민 문의함·DB 가 끝없이 차는 쪽 중 앞쪽을 골랐고,
  그래서 평소 접수량(하루 몇 건)보다 훨씬 크게 잡는다. ② 가 있어 한 망이 혼자서 ④ 를 채우지 못한다. 한도를 줄일 때는 ④ 가 ② 보다 충분히 큰지 볼 것.
  **Redis 가 실패하면 무제한으로 열지 않는다** — 이 서버 안에서만 세는 따로 둔 작은 상한(`fallback-per-hour` 기본 1시간 30건, 서버마다 따로)으로 받고, 그 안에서도 같은 IP 는 ① 의 1시간 한도까지만 쓴다.
  ④ 의 값을 다시 쓰지 않는다(④ 를 키우면 장애 때 열리는 폭도 같이 커진다). 탑 방문객 제한(통과)과 다르다: 이쪽은 어드민 DB 에 행이 쌓이는 쓰기다.
- **답변은 이메일로**: 비로그인 문의는 알림을 받을 유저가 없어 답변을 등록해도 푸시(`INQUIRY_REPLIED`)가 나가지 않는다. **서버는 메일을 보내지 않는다**(메일 발송 기능이 없다) —
  어드민 화면의 "메일로 보내기"(mailto)로 운영자가 자기 메일 앱에서 보낸다.

## 유저 차단

차단은 `friendship.status = BLOCKED` 행(방향 있음: userId=차단자)으로 표현. API는 `/api/v1/friends/block/{targetId}`
(POST/DELETE) + `/blocked`(목록, 닉네임·레벨·칭호 포함). 차단 시 반대방향 친구/요청 행은 정리된다(잔존 시 차단 후에도
친구로 집계되는 엣지). 파사드: `UserQueryFacade.getBlockedUserIds`(단방향, 피드·댓글 필터) / `isBlockedBetween`(양방향, 알림·길드 초대·선물·탑).

- **피드/댓글**: viewer 기준 차단 유저 콘텐츠를 쿼리 레벨에서 제외 (`excludedUserIds` NOT IN — 빈 리스트 오동작
  방지용 `__none__` 센티널). 친구 기반 피드는 차단=친구해제라 필터 불필요.
- **DM**: 전송/방 생성·사진 업로드는 **보내는 사람이 상대를 차단한 경우만** 거절한다(`error.dm.blocked_user`). 차단당한 쪽이 보내면 정상처럼 저장하고
  상대에게는 실시간·알림·푸시를 보내지 않는다(조용한 차단, LUT-383). 차단한 쪽의 대화방 목록·미읽음 수에서도 빠지고 읽음 처리도 하지 않는다.
- **친구요청**: 내가 차단한 상대에게는 거절. 상대가 나를 차단했으면 요청은 저장하되 상대의 받은 요청 목록에서 숨기고 알림도 내지 않는다.
- **알림**: 상호작용성(댓글·대댓글·댓글좋아요·길드초대·길드 단체채팅·DM)은 리스너에서 양방향 차단 스킵.
- **프로필**: 내가 차단한 경우만 `friendship_status=BLOCKED`(피차단자에겐 NONE — 차단 사실 비노출),
  웹은 주간캘린더/피드 탭 숨김 + '차단한 유저입니다'. 유저 피드 API도 서버에서 빈 목록.
- **웹**: 프로필 ⋯ 바텀시트 차단하기/해제(extraActions), 설정 > 차단 목록(유저별 해제).

## 약관 관리 (userservice/terms)

`terms`(약관) → `term_versions`(버전, content) → `user_term_agreements`(유저×버전 동의). user_db 소속,
어드민은 admin-service가 `/api/internal/terms`로 패스스루한다.

- **버전 상태 머신**: 생성 = `DRAFT`(임시저장) → `POST .../versions/{id}/publish` = `PUBLISHED`(단방향, 철회 불가).
  DRAFT만 수정/삭제 가능, PUBLISHED는 불변(동의 이력의 증적). 게시된 버전이 있는 약관은 삭제 불가.
- **재동의는 게시가 트리거**: 공개 목록(`/terms/list`)과 pending 판정(`/terms/pending/{userId}`)은 PUBLISHED만
  대상이므로, 게시 순간 전 유저에게 미동의로 잡히고 웹 `PendingTermsChecker`가 동의 화면으로 보낸다.
  별도 알림/이벤트 없음.
- **최신 버전 판정은 `published_at DESC`로 통일** — 과거엔 `version::NUMERIC`(semver 입력 시 SQL 캐스팅
  에러)/`created_at`/`id` 3기준이 혼재했다. 어드민 응답의 `latest_version`만 id 최대값(DRAFT 포함, 작업 중 버전 노출용).
- 유저 동의 저장(`agreementTermsByUser`)은 미게시 버전을 거부한다 (`error.terms.version.not_published`).
- **다국어** (Flyway user `V1_2_1_001`, 설계 Notion "약관 다국어 지원 설계"): 한국어(`terms.title`·`term_versions.content`)가 **정본**, 번역은
  `terms.title_en/ja/ar/zh`·`term_versions.content_en/ja/ar/zh`(NULL = 없음) — 본문 번역은 같은 버전의 사본이라 게시 뒤 고정(제목 번역은 약관 행에 있어 한국어 제목처럼 언제든 수정). **게시에는 영어 제목·본문 필수**
  (`error.terms.version.english_required`), ja·ar·zh 는 선택. 공개 API `GET /terms/list`·pending·agreements 는 `lang` 쿼리(스토어 링크용) → `Accept-Language`
  언어로 `localized_title`(+ list 는 `localized_content`·`content_locale`·`is_translation`)을 싣는다 — 그 언어가 없으면 **영어 → 한국어**
  (`TermsLocalePolicy`, 공용 `LocaleUtils` 는 바로 한국어라 쓰지 않음). 기존 `term_title`·`content` 는 한국어 정본 그대로(의미 변경 없음).
  동의 요청·가입 완료 요청의 약관 항목에 선택 `locale`(보여 준 `content_locale`) → `user_term_agreements.agreed_locale`(5개 밖·없음 = NULL).
  어드민 수정 요청의 번역 null = 그대로(구 어드민 호환), 빈 문자열 = 지움. 네이티브 SQL 의 번역 칸은 기존 칸 **뒤에** 붙였다(인덱스 9~16 / 7~10) — app `TermsLocalizationQueryIntegrationTest`(H2, TEXT 가 CLOB 으로 와서 `TermsService.text` 가 읽는다).

## HTTP API 테스트

`http/` 폴더에 IntelliJ HTTP Client 형식 테스트 파일 (도메인별 분리). 환경 설정: `http/http-client.env.json` (`dev` / `local` / `test`).

## Configuration Profiles

설정 파일은 `app/src/main/resources/config/` (root가 아님). `application-{test,unit-test,push-test,local,dev,prod}.yml`.
`security-guard`는 파일 없는 테스트 전용 프로필(`SecurityConfigPublicEndpointTest`가 실제 `SecurityConfig`만 올리기 위해 사용).

## 관련 프로젝트

| 프로젝트              | 경로                                                                                  |
|-------------------|-------------------------------------------------------------------------------------|
| Admin Backend     | `/Users/pink-spider/Code/github/Level-Up-Together/admin-service`                    |
| Admin Frontend    | `/Users/pink-spider/Code/github/Level-Up-Together/level-up-together-admin-frontend` |
| Product Backend   | `/Users/pink-spider/Code/github/Level-Up-Together/product-service`                  |
| Product Frontend  | `/Users/pink-spider/Code/github/Level-Up-Together/level-up-together-frontend`       |
| SQL Scripts       | `/Users/pink-spider/Code/github/Level-Up-Together/level-up-together-sql/queries`    |
| Config Server     | `/Users/pink-spider/Code/github/Level-Up-Together/config-server`                    |
| Config Repo       | `/Users/pink-spider/Code/github/Level-Up-Together/config-repository`                |
| React Native App  | `/Users/pink-spider/Code/github/Level-Up-Together/LevelUpTogetherReactNative`       |

## 자주 발생하는 이슈

- **QueryDSL 빌드 오류** (`Attempt to recreate a file for type Q*`): `./gradlew clean compileJava`
- **Feign 전용 설정 클래스에 `@Configuration` 금지** (LUT-571): `@FeignClient(configuration = X.class)`의 X는 참조만으로 클라이언트별
  자식 컨텍스트에 로드된다. `@Configuration`을 붙이면 컴포넌트 스캔으로 부모 컨텍스트에도 올라가 그 안의 `RequestInterceptor`·`Client`·
  `Retryer`가 **모든 Feign 클라이언트에 전역 적용**된다 — 어드민 패스스루의 Authorization 전달 인터셉터가 Google Translation 호출에
  섞여 prod에서 유저 JWT가 Google로 나가 401이 났다. `FeignClientConfigIsolationTest`(어노테이션)·`FeignClientConfigScopeIntegrationTest`
  (실제 컨텍스트)가 회귀를 막는다. 새 Feign 설정 클래스는 두 테스트 목록에 추가할 것. LUT-648: `AdminInternalFeignConfig` 도 `@Configuration` 이라 인증서·호스트 검증을 끈 `Client` 와 `Retryer`(3회)가 카카오·애플·구글 번역 호출에 새고 있었다 — 떼고, trust-all Client 는 `@Profile("local")` 전용(dev·prod 어드민은 정식 인증서). user-service `FeignRetryConfig`(전역 `Retryer`, 시도 1회 = 재시도 없음)는 의도된 전역 설정이다.
- **브라우저에서만 "CORS error"로 실패 (커스텀 헤더 추가 시)** (LUT-587): `SecurityConfig.corsConfigurationSource()` 의
  `setAllowedHeaders(...)` 는 와일드카드가 아닌 **명시적 허용목록**이다. 목록에 없는 커스텀 헤더를 클라이언트가 붙이면 preflight(OPTIONS)가
  그 헤더를 돌려주지 않아 **브라우저가 본 요청을 아예 보내지 않는다** — 서버 로그엔 아무것도 안 남고 "그 API 만 실패"로 보인다.
  LUT-577/578 이 `Idempotency-Key` 를 빼먹어 미션 생성이 dev 에서 전부 CORS error 였고, 같이 점검하다 `X-Device-Type`(웹 로그아웃 직접
  호출)도 누락된 것을 발견했다(실패를 try/catch 로 삼켜 증상이 안 보였다). **프론트·RN 에 커스텀 헤더를 추가하면 이 목록과
  `SecurityConfigCorsTest.ALLOWED_CLIENT_HEADERS` 에 함께 추가할 것.** 지금 클라이언트 커스텀 헤더: `X-Timezone`·`X-Signup-Token`·`X-Device-Type`·
  `Idempotency-Key`·`X-Content-Language`(LUT-895 — 기본 언어 밖 기기·브라우저 언어, 빠지면 그 언어 사용자의 모든 조회가 CORS error). 에러 응답(401/409 등)에는 CORS 필터가 인가 필터보다 앞이라
  헤더가 정상 포함된다. `maxAge=3600` 이므로 수정 배포 후에도 브라우저가 최대 1시간 옛 preflight 를 캐시한다 — 검증은 하드 리로드/시크릿 창.
- **어드민·웹이 이미지 픽셀을 못 읽음 (`crossOrigin` + 403 Invalid CORS request)** (LUT-731): `crossOrigin="anonymous"` 로 이미지를 받으면 브라우저가 Origin 을 붙인다. 전역 CORS(`/**`)는 웹 출처(`oauth2.allowed-origins`)만 허용해 어드민의 탑 마스크 읽기가 403 이었다.
  `SecurityConfig` 가 **`/uploads/**` 만 따로** 등록한다 — 우리 도메인 패턴(`app.cors.uploads.allowed-origin-patterns`, 기본 `https://level-up-together.com:[*]`·`https://*.level-up-together.com:[*]`·localhost) + 웹 출처, GET/HEAD, 쿠키 없음(`SecurityConfigCorsTest`). 어드민 출처는 API 경로에는 여전히 거부.
  prod 이미지 CDN(`images.`)은 CloudFront 캐시 키에 Origin 이 없어 첫 요청 출처의 `Access-Control-Allow-Origin` 이 캐시돼 다른 출처에 나갔다 → infra `cloudfront.tf` 응답 헤더 정책 `cors_config` 로 `*` 고정(origin_override).
- **데이터 미저장/미조회**: `@Transactional`의 트랜잭션 매니저 확인
- **파사드에서 바꾼 값이 오류 없이 사라짐 — 읽기 전용 트랜잭션**: `GamificationQueryFacadeService` 등 `*QueryFacadeService` 는 클래스 전체가
  `@Transactional(readOnly = true)` 다. 값을 바꾸는 메서드는 **파사드 메서드에도** 쓰기 `@Transactional(transactionManager = "…")` 을 달 것 — 빠지면 읽기 전용
  트랜잭션이 먼저 열리고 안쪽 서비스의 쓰기 선언은 거기에 합류만 해서(Hibernate flush 모드 MANUAL·엔티티 읽기 전용) 바꾼 값이 저장되지 않는다. 예외도 로그도 없다.
  연속 실천 세 메서드(`recordMissionPractice`·`undoMissionPractice`·`getPracticeStreak`)가 그랬고, 출시(2026-11-09)부터 운영 `user_stats` 의 연속 실천 칸이 한 번도
  저장되지 않았다(조회 때마다 완료 이력으로 다시 세어 숫자는 맞아 보였고, 구독자 방어권만 적용되지 않았다). Mockito 단위 테스트로는 잡히지 않는다 — app
  `PracticeStreakPersistenceIntegrationTest` 처럼 실제 파사드 빈을 부르고 **다른 트랜잭션에서 다시 읽어** 확인한다(테스트에 `@Transactional` 을 붙이면 가려진다).
- **Integration test 실패**: `localhost:6379` Redis 가 떠 있는지(위 "Testing" 절), `@ActiveProfiles("test")` 확인
- **비로그인 API가 401**: 비로그인 허용은 **필터(`SecurityConfig`의 `permitAll`) + resolver(`@CurrentUser(required = false)`)
  두 짝**이 맞아야 완성된다. `@CurrentUser`는 argument resolver라 **필터체인을 통과한 뒤에야** 동작하므로, `required = false`만
  달면 요청이 필터에서 401로 끊긴다. `permitAll`은 메서드까지 명시할 것(`HttpMethod.GET` — 구매 같은 POST는 인증 유지).
  컨트롤러 슬라이스 테스트는 이 누락을 통과시키므로 `SecurityConfigPublicEndpointTest`에 경로를 등록해 검증할 것
- **Race condition** (중복 키, LUT-538): "없으면 생성" insert 는 **반드시 별도 트랜잭션(`REQUIRES_NEW`) 전용 빈**에 두고,
  호출부는 `catch (DataIntegrityViolationException)` 후 **재조회**해 managed 엔티티를 얻는다
  (`UserStatsCreator` / `UserAchievementCreator` 참고).
  같은 트랜잭션에서 `saveAndFlush + catch` 로 흡수하려 하면 **제약 위반이 영속성 컨텍스트를 오염시켜**
  (`don't flush the Session after an exception occurs`) 트랜잭션이 rollback-only 가 되고, 중복을 잡아 재조회해도
  커밋 시 `UnexpectedRollbackException` → 요청 전체가 500 이 된다. 내부 빈에서 예외를 삼키지도 말 것(같은 이유).
  내부 트랜잭션이 반환한 엔티티는 detached 라 이후 `setXxx` 가 flush 되지 않으므로 **반환값을 쓰지 말고 재조회**한다.
  LUT-539 로 `AttendanceRecordCreator` · `GuildMemberDailyPointCreator` · `UserItemCreator` · `NotificationCreator`(dedup) ·
  `NotificationPreferenceCreator`(유저의 알림 설정 행 — "아바타 레벨 보상" 절의 "알림 설정 행") ·
  `DailyMissionInstanceCreator`(`CreateNextPinnedInstanceStep`) 까지 전부 이 구조로 전환됐다 — 새 "없으면 생성" 지점은 같은
  `*Creator` 빈 패턴을 따를 것. **경합이 잦은 지점은 insert 를 `ON CONFLICT DO NOTHING` 네이티브 쿼리로**(LUT-719 `UserAchievementCreator`):
  catch 로 흡수해도 Hibernate `SqlExceptionHelper`·log4jdbc `jdbc.sqltiming` 이 중복 키마다 ERROR 3줄을 남겨 운영 로그를 더럽힌다(홈 BFF 병렬
  섹션이 같은 유저 업적 동기화를 동시에 돌려 하루 수백 줄). 반환 행 수(1/0)로 생성 여부를 알린다. 트레이드오프: 내부 트랜잭션이 먼저 커밋되므로 호출자가 그 뒤에 실패하면 생성된 행은 남는다(빈 행·멱등 행만 둘 것).

## Image Moderation & Storage

- **검증**: `@ModerateImage` 어노테이션 + `ImageModerationAspect` (AOP). `moderation.image.provider` 설정 (`none` / `onnx-nsfw` /
  `aws-rekognition`). 위반 시 `ImageModerationException.blocked()` → **HTTP 400** `000010 error.moderation.inappropriate_image` (LUT-714 — `ImageUploadExceptionHandler`(`HIGHEST_PRECEDENCE`) 가 플랫폼 `RestExceptionHandler` 의 500 보다 먼저 받는다; 본문 `code`·`message` 는 예전과 같아 웹·앱 변경 없음)
  `onnx-nsfw` 모델은 jar 동봉 `app/src/main/resources/models/nsfw.onnx`(Yahoo open_nsfw, NHWC, BSD-2 — 출처·SHA-256 은 그 폴더 README). 레이아웃은 기동 시 자동 감지,
  전처리는 256 리사이즈 → 가운데 224 자르기 → BGR 평균 차감. `app` `OnnxNsfwModelSmokeTest` 가 실제 로드·추론을 검사한다. dev 는 2026-11-02, prod 는 2026-11-03 부터 `provider: onnx-nsfw`(config).
  `List<MultipartFile>`·`MultipartFile[]` 인자도 전부 검사한다(LUT-650 — 예전엔 단일 인자만 봐서 미션 인증 사진이 통과). 검수 실패(파일 못 읽음·추론 예외)는 `moderation.image.fail-open`(기본 true=통과)으로 정책을 정하고, 어느 쪽이든 error 로그 + `lut_image_moderation_fail_open_total` 카운터가 남는다(false 면 **HTTP 503** `000011 error.moderation.unavailable`, LUT-714). **이미지 형식 검증** (LUT-710): 같은 애스펙트가 검수 on/off 와 무관하게 먼저 `ImageContentValidator`(헤더 시그니처 JPEG·PNG·GIF·WebP·BMP·HEIF)로 "진짜 이미지인가" 를 보고 아니면 **400** `000012 error.image.not_image` — 확장자·Content-Type 만 믿던 저장소를 지나 랜덤 바이트 `.png` 가 저장되던 구멍. 어드민 내부 업로드(상점 아이템·다이아 묶음·탑 층 이미지 `TowerFloorImageService`·위젯 문장 배경 `WidgetMessageImageService`)는 `@ModerateImage` 가 없어 서비스에서 직접 호출. 두 응답 모두 `ImageUploadExceptionHandler`. 상세는 `docs/IMAGE_INFRA.md`
- **저장**: `@Profile("prod")`에서 S3 + CloudFront CDN, 그 외 로컬 파일시스템. 서비스별 Strategy (`S3*ImageStorageService` /
  `Local*ImageStorageService`)

- **길드 채팅·DM 이미지** (`chatservice/application/ChatImage*`): 업로드와 전송이 분리된 2단계 — `POST /api/v1/guilds/{id}/chat/images`
  · `POST /api/v1/guilds/{id}/dm/images/{recipientId}`(multipart 파트 `image`, `@ModerateImage`, 권한은 전송과 동일)가 URL 을 주고 클라이언트가 그 URL 을
  기존 전송(WS/REST)의 `image_url` 로 보낸다. 전송은 **업로드 API 가 발급한 URL 만** 받는다(`ChatImageService.validateImageUrl` → 스토리지 `isOwnedBy`, 위반 `error.chat.invalid_image_url`) —
  임의 외부 URL 로 추적 이미지를 박는 것 방지. 저장 `uploads/chats/{guildId}/{userId}/` / S3 `chats/`, 미션처럼 `_thumb`/`_medium` 변형 생성.
  DM 본문은 `@NotBlank` → "본문 또는 사진" `@AssertTrue` 로 완화(구앱 호환). 메시지 삭제 시 `imageUrl=null` + 커밋 후 파일 삭제.
  사진만 보낸 메시지의 푸시 미리보기는 빈 본문 대신 `notification.preview.photo`(수신자 locale).

상세는 [`docs/IMAGE_INFRA.md`](docs/IMAGE_INFRA.md) 참조.

## Feature-Specific Notes

미션(고정/실행 모드/생성 한도/자동완료), 피드(공개범위/필터/동기화), 길드(초대/자동 참가), 인증(Browse-First/Signup Token Flow) 등 도메인별 비즈니스 규칙: [
`docs/FEATURES.md`](docs/FEATURES.md)

**첫 미션 온보딩 추천 미션** (LUT-782): `recommended_mission`(mission_db) — `GET /api/v1/missions/recommended` · `POST .../{id}/start`(내 미션 생성 + 오늘 수행 시작을 한 트랜잭션, 진행 중이면 기존 오류·미션 롤백, `Idempotency-Key` 는 미션 생성과 같은 표). **체크(SIMPLE) 추천은 `POST .../{id}/complete`**(LUT-803 — 생성 + 시작 + 완료를 한 요청에서, 수행 중을 거치지 않는다. 화면은 확인을 누른 뒤에 부른다. 타이머 추천이면 400 `050503`, 완료 Saga 가 실패하면 만든 미션을 지운다). 만든 미션에 `recommended_mission_id`(어드민 성과), 마이페이지 `user_info.has_completed_mission`. 어드민 `/api/internal/recommended-missions`. 상세는 FEATURES.md "첫 미션 온보딩 추천 미션" 절.

**미션 생성 멱등성**: `POST /api/v1/missions` 의 `Idempotency-Key`(UUID) 헤더 — 같은 유저·같은 키 재요청은 저장된 응답(같은 id) 재생,
처리 중이면 409(`050402`), 형식 오류 400(`050401`), 헤더 없으면 기존처럼 매번 생성. 선점/해제는 REQUIRES_NEW, 생성+완료는 한 트랜잭션. 400/409 는
플랫폼 `CustomException`(항상 500)이 아니라 미션 로컬 어드바이스가 낸다. 상세는 FEATURES.md "Mission 생성 멱등성" 절.

**완료한 미션 수행 취소** (`missionservice/application/MissionExecutionCancel*`): `DELETE /api/v1/missions/{missionId}/executions/{executionDate}[?instanceId]` — **오늘 완료한 수행만**
(완료 시각을 `X-Timezone`(없으면 KST) 날짜로 바꿔 오늘인지 본다. 없으면 404 `050701`, 완료가 아니면 400 `050702`, 오늘이 아니면 400 `050703` — `MissionExecutionCancelException`). 수행을 대기(PENDING)로 되돌리고
사진·메모·피드 공유를 지운다(일반 미션은 참여도 진행 중으로, 고정 미션은 같은 날 대기 인스턴스가 둘이 되지 않게 손대지 않은 다음 회차를 지운다). **순서**: `MissionExecutionCancelTxService` 가 mission 트랜잭션 안에서
상태를 바꾸고 flush 한 뒤 유저 경험치를 되돌린다(실패하면 롤백 — 수행은 완료로 남는다). 커밋 뒤 `MissionExecutionCancelService` 가 일일 마일스톤 보너스·길드 경험치/포인트·통계/스트릭·사진 파일을 되돌린다(실패해도 취소는 유지, error 로그).
**경험치는 레벨을 내리지 않는다** — 현재 레벨 경험치에서 빼고 모자란 양은 `user_experience.exp_debt`(누적 마이너스 경험치)에 쌓는다. `addExperience` 가 `MISSION_EXECUTION` 지급 때 그것을 먼저 갚고(완료 응답 `exp_deducted`) 내역에는 원래 금액을 남긴다.
취소는 전체를 음수 행(`ExpSourceType.MISSION_CANCEL`)으로 남기며, **기간 합계 쿼리(주간·친구·시즌 랭킹, MVP, 캘린더 일별)는 `expAmount > 0 OR sourceType IN (MISSION_CANCEL, DAILY_MISSION_MILESTONE)` 로 이 행을 함께 더한다** —
새 합계 쿼리에 `> 0` 만 쓰면 취소한 경험치가 다시 잡힌다. 경험치·마일스톤 보너스·길드 경험치를 되돌릴 때 그 지급의 멱등 키도 "사용 끝"으로 바꾼다("Saga Pattern" 절) — 같은 수행을 다시 완료하면 다시 지급돼야 한다. 되돌리지 않는 것: 레벨·레벨업 보상·업적·칭호·다이아·탑의 완료 흔적. 상세는 FEATURES.md "완료한 미션 수행 취소" 절.

**미션 EXP 공식은 `missionservice/domain/policy/MissionExpPolicy` 한 곳**: 체크 10/회(하루 10회), 타이머 **120분**까지 분당 1 + 초과 5분당 1
(240분 = 144, 산정 상한 240분 — LUT-696 에서 60분/480분 → 120분/240분, 웹 `mission-exp.ts` 상수와 같이 바꾼다), 체크 일일 마일스톤 3·5개째 +20(`GrantDailyMilestoneBonusStep`, `ExpSourceType.DAILY_MISSION_MILESTONE`). 상세·응답 필드는
FEATURES.md "Mission EXP 공식" 절. 공식을 바꿀 때 완료 Step 두 곳·엔티티 `calculateExpByDuration`·스케줄러 자동 종료 클램프가 전부 이 클래스를 참조하는지 확인할 것.

**완료 응답의 레벨업 정보 `leveled_up`·`new_level`** (`MissionExecutionResponse` — `PATCH /missions/{id}/executions/{date}/complete` 의 `value`, 추천 미션 원탭 완료의 `value.execution`): 이번 요청에서 준 경험치 전부(미션 경험치 + 체크 일일 마일스톤 보너스)의 전후 레벨로 판정한다.
완료 응답에는 늘 `leveled_up`(true·false)이 있고 `new_level` 은 true 일 때만(두 레벨 이상이면 최종 레벨), 같은 DTO 를 쓰는 다른 응답에는 둘 다 없다. 일반·고정 미션 같다.
판정은 Saga 컨텍스트의 전후 레벨(`MissionCompletionContext.isLeveledUp`) — 지급 전 레벨은 `GrantUserExperienceStep` 이 읽고, **지급 뒤 레벨은 지급 결과(`addExperience` 반환 값)** 이며 `GrantDailyMilestoneBonusStep` 이 보너스 결과로 한 번 더 고친다.
지급 뒤에 경험치를 다시 조회하지 말 것 — 지급 결과가 이미 레벨을 준다(같은 멱등 키의 재실행도 그 지급 직후의 레벨을 돌려준다. 예전엔 지급 뒤의 조회가 실패하면 Step 재시도가 경험치를 한 번 더 줬다). 판정할 수 없으면(지급 전 조회 실패 등) 완료는 성공하고 false, 누적 마이너스 경험치를 갚느라 실제 레벨이 그대로면 false, 추천 미션 원탭 완료의 멱등 재생도 false.
실제 흐름은 app `MissionCompletionLevelUpIntegrationTest`(H2). 상세는 FEATURES.md "미션 완료 응답의 레벨업 정보" 절.

JWT 발급/만료/슬라이딩 로직의 백엔드·웹·앱별 동작과 환경별 설정값: [`docs/JWT_TOKEN_LIFECYCLE.md`](docs/JWT_TOKEN_LIFECYCLE.md)

소셜 로그인 연동 해제 정합(탈퇴 시 unlink/revoke, 카카오·Apple 수신 웹훅, 콘솔·config 등록 현황): [`docs/SOCIAL_ACCOUNT_LIFECYCLE.md`](docs/SOCIAL_ACCOUNT_LIFECYCLE.md)

**회원 탈퇴에는 유예 기간이 없다** — `MyPageService.withdrawUser` 가 즉시 `WITHDRAWN` + 익명화(soft delete, 행 보존)하고 토큰 무효화·소셜 해제·`UserWithdrawnEvent` 를 낸다. 유일한 "유예"는 **재가입 cool-down**(QA-115, `app.user.withdrawal.cool-down-days` 기본 7일 — 같은 이메일+provider 가 `030001`). 어드민 **즉시 탈퇴**(LUT-584, `POST /api/internal/users/{id}/withdraw` → `withdrawUserByAdmin`)는 같은 정리를 하되 `users.withdrawal_cooldown_exempt=true` 로 cool-down 을 면제해 바로 재가입할 수 있다(`Oauth2Service.findExistingUser` 가 판정). **완전 삭제**(DB 행 제거)는 `docs/scripts/delete_user/`(10개 DB — LUT-691 2026-11-02 현행화, 2026-12-08 tower_db·stats_db 빠진 표 보충) — 결제 기록 3표(`user_subscription`·`subscription_payment_history`·`diamond_bundle_purchase`)와 선물 원장 2표(`shop_gift`·`shop_gift_funding`)는 지우지 않는다(유저 결정, 회계·환불 근거). 신고 이력(`content_report`·탑 신고 2표)도 기본은 남긴다. 길드 마스터 자동 승계 기록 `guild_master_succession` 은 그 유저가 앞선 마스터·새 마스터인 행을 지운다. 아바타 4표(`user_avatar`·`user_avatar_slot`·`user_avatar_part`·`avatar_purchase`)는 모두 지운다(다이아를 쓴 기록이지 실결제가 아니다 — "아바타 — 탈퇴·완전 삭제" 절). 새 유저 표를 만들면 그 스크립트의 `sql/count/`·`sql/delete/` 에도 넣을 것. **탈퇴가 지우는 것은 드물다** — 대부분 익명으로 남기고, 지우는 것은 프로필 사진·자기소개·국가 같은 본인 표시 값과 **아바타 구성**(탈퇴한 유저의 아바타가 남의 화면에 보이지 않게)이다.

**닉네임 중복은 대소문자를 구분하지 않는다** (LUT-873) — `kiki` 가 있으면 `Kiki`·`KIKI` 로 가입·변경할 수 없다. 닉네임을 정하는 모든 경로(가입 `completeSignup`·중복 확인 API·변경 `updateNickname`·공급자 닉네임 제안·테스트 로그인)가 `UserRepository.existsByNicknameIgnoreCase[AndIdNot]`(JPQL `LOWER()` 비교)를 쓴다 — **대소문자를 구분하는 `existsByNickname` 을 다시 만들지 말 것**. 내 닉네임의 대소문자만 바꾸는 것은 허용(자신 제외 검사). 동시에 들어온 두 요청은 DB 부분 유니크 인덱스 `uk_users_nickname_lower`(`lower(nickname)`, 탈퇴 유저·닉네임 없는 행 제외 — Flyway user `V1_2_0_001`)가 막고, 가입·변경은 바로 flush 해 그 위반을 `NICKNAME_001` 로 돌려준다(`NicknameUniqueIndex`). 인덱스를 만들 때 이미 있던 중복(운영 `kiki`/`Kiki`)은 정리하지 않는다 — 같은 닉네임 중 나중에 가입한 유저를 인덱스 조건에서 뺀다(그 두 유저도 서로의 닉네임과 대소문자만 다른 이름으로는 못 바꾼다). JPQL 은 app `UserNicknameIgnoreCaseQueryIntegrationTest`(H2)가 실제로 돌린다.

**세션 키는 `deviceId` 기준** (LUT-336) — `deviceType`은 세션 키의 일부가 아니다. 예전에는 재발급/로그아웃/모바일 로그인이 각각 다른 방식으로
`deviceType`을 해석해(요청 본문 / `X-Device-Type` 헤더 / `"mobile"` 폴백) 같은 기기가 로그인은 `mobile`, 재발급은 `ios`로 기록되며 세션이
갈라졌다. 지금은 `DeviceTypeResolver` 한 곳에서 정규화한다 — **클라이언트가 보낸 값 우선**, 없을 때만 User-Agent 추정, 최종 폴백 `web`.
UA로 덮어쓰지 않는 이유는 RN의 `Platform.OS`가 iPad에서도 `ios`를 주는데 서버가 `ipad`로 판정하면 같은 기기 값이 호출마다 달라지기 때문이다.
알려진 값은 `web` / `ios` / `ipad` / `android` 4개이며, 레거시 `"mobile"`은 미지정으로 취급한다.
UA 추정은 웹뷰·브라우저 UA(iphone/ipad/android) 외에 **RN 네이티브 fetch 기본 UA 도 앱으로 본다**: `okhttp` → android, `CFNetwork`/`Darwin` → ios.
RN 네이티브 호출(푸시 토큰 등록·재발급·구독 검증)은 `X-Device-Type` 를 안 보내는데, web 으로 폴백하면 앱 유저가 매일 web 활동으로도 적립돼 DAU web 이 부풀었다(LUT-667 의 웹 서버 fetch 수정만으로는 절반).

## Internal API (Admin Backend ↔ MVP)

설계 결정: `docs/adr/ADR-010`.

`/api/internal/**` — VPC 내부 접근 + 공유 시크릿 헤더 인증. `InternalApiKeyFilter`가 `X-Internal-Api-Key` 헤더를
`app.security.internal-api.key`와 상수시간 비교 (키 미설정 시 fail-open). **운영은 ALB 에서 한 번 더 막는다**(2026-11-02): `/api/internal/*` 는 **어떤 Host 로 오든** 우리 EC2 EIP 2개(admin 이 도는 lut-ec2-2 포함)에서 온 요청만 호스트별 TG(api→product, admin-api→admin)로 가고 그 외 출발지는 고정 404(infra `alb.tf` 규칙 7·8 허용, 9 차단 — 차단에 host 조건을 두지 않는 건 Host 헤더를 바꿔 기본 액션으로 비켜 가는 걸 막기 위해서). 운영자 수동 호출(KPI 소급·활동 flush·구독 reconcile)은 SSH 로 서버에 들어가 `https://localhost:8443` + 키로 부른다(sql 레포 `kpi_rebuild_prod.sh` 방식) — 노트북에서 공개 도메인으로는 404 가 정상이다. dev(홈서버, ALB 없음)는 키 필터만. 도메인별 베이스 경로, 신고 처리 워크플로우(WARNING/SUSPEND/BAN) 매핑: [
`docs/INTERNAL_API.md`](docs/INTERNAL_API.md)

**product → admin 호출도 같은 키를 보낸다** (2026-10-30): admin 의 product 전용 경로(유저 문의 `/api/v1/inquiries/**`·`/api/internal/**`·신고
등록/`check`/`check-batch`)가 `X-Internal-Api-Key` 를 요구한다(admin `ProductCallKeyFilter`, 키 = admin 의 `app.mvp.internal-api-key` = 이 레포의
`app.security.internal-api.key`). `AdminInternalApiKeyInterceptor` 를 admin 을 부르는 Feign 설정 3개(`AdminFeignConfig`·`ReportFeignConfig`·
`AdminInternalFeignConfig`)가 `@Bean` 으로 등록한다 — 키가 비면(local) 헤더를 생략한다. 예전엔 이 경로들이 admin 의 IP 목록(비면 전체 허용)에만
의존해 누구나 `X-User-Id` 만 바꿔 남의 1:1 문의를 읽고 쓸 수 있었다. **배포 순서는 product(키 전송) → admin(키 요구)**.

**액추에이터도 같은 키로 보호된다**: `InternalApiKeyFilter` 가 `/showmethemoney/**` 중 **`/health`(하위 포함)만 공개**하고 나머지
(`env`·`beans`·`metrics`·`prometheus`·`heapdump`·`threaddump`, base-path 자체)는 `X-Internal-Api-Key` 헤더 **또는 HTTP Basic 의 비밀번호**(사용자명 무관,
Prometheus/Grafana Alloy 스크레이프용 — 플랫폼 `JwtAuthenticationFilter` 는 `Bearer` 만 해석해 충돌 없음)로 키를 받아야 200 이다. 예전엔 SecurityConfig
`permitAll` + exposure `*` 라 prod `api.level-up-together.com/showmethemoney/env` 가 공개돼 있었다. 운영 점검은 `curl -u alloy:$KEY …/prometheus`.
ALB·배포 스크립트(`gradle-*.yml`) 헬스체크는 `/showmethemoney/health` 라 영향 없다. 키 미설정이면 기존처럼 fail-open.
**노출 자체도 줄인다** (dev 2026-10-30 · prod 는 v1.1.4 운영 배포 때): config `product-service-{env}.yml` 의 `management.endpoints.web.exposure.include=health,info,prometheus`
(공용 `actuator/*.yml` 의 `*` 를 덮어씀 — admin LUT-625 와 같은 방식)라 키가 있어도 `env`·`beans`·`heapdump` 등은 404 다. 힙 덤프는 서버에서 `jcmd <pid> GC.heap_dump`.
공용 `actuator-{env}.yml` 의 `health.show-details` 는 `never` — 키 없이 공개되는 `/health` 는 `{"status":"UP"}` 만 준다.

어드민 대시보드용 `GET /api/internal/users/statistics` 의 `total_users` 는 **탈퇴(WITHDRAWN) 제외**(LUT-603 — 예전엔 `count()` 라 익명화된
탈퇴 행까지 세었다), 탈퇴 수는 `withdrawn_users`, 가입경로 분포(`users_by_provider`)도 탈퇴 제외라 합이 `total_users` 와 맞는다.
`daily_new_users` 는 가입 시점 집계라 이후 탈퇴해도 포함된다.

베이스 경로는 코드 기준 65개 — 서비스별 전체 목록·주요 엔드포인트·도입 티켓은 [`docs/INTERNAL_API.md`](docs/INTERNAL_API.md)(2026-11-04 tower 4개 추가, 2026-11-08 LUT-760 NPC 수집함, 2026-11-11 LUT-775 위젯 문장·LUT-779 첫날 리텐션·LUT-782 추천 미션 추가, 2026-11-12 LUT-790 미션 통계, 2026-12-02 LUT-887 선물 내역·제한 `shop-gifts` + 다이아 결제 환불, LUT-890 좋아요 주기 백필 `feeds/given-likes`, LUT-892 원문 언어 백필 `feeds/source-locale`·`guilds/source-locale`, LUT-894 `missions/source-locale`, 2026-12-03 LUT-900 언어별 사용자 수 `kpi/languages`, 2026-12-19 길드 주간 성과 `guild-stats`, 2026-12-31 아바타 6개 — 아이템 `avatar/parts`·색 목록 `avatar/palettes`·묶음 `avatar/bundles`·레벨 보상 채우기 `avatar/level-rewards`·통계 `avatar/stats`·구매 이력 `avatar/purchases`).
README "Internal API" 절도 같은 65개를 서비스별로 요약한다(2026-12-31).
