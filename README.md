# Level Up Together MVP

[![Level Up Together](https://img.shields.io/badge/Level_Up_Together-00E5FF?style=flat-square&logo=github&logoColor=black)](https://github.com/Level-Up-Together)
[![Pink Spider](https://img.shields.io/badge/Pink_Spider-contact@pink--spider.io-D14836?style=flat-square&logo=gmail&logoColor=white)](mailto:contact@pink-spider.io)
[![Last Commit](https://img.shields.io/github/last-commit/Level-Up-Together/product-service/develop?style=flat-square&logo=github&logoColor=white)](https://github.com/Level-Up-Together/product-service/commits/develop)
[![Dev Build](https://img.shields.io/github/actions/workflow/status/Level-Up-Together/product-service/gradle-dev.yml?style=flat-square&label=Dev%20Build&logo=githubactions&logoColor=white&branch=develop)](https://github.com/Level-Up-Together/product-service/actions/workflows/gradle-dev.yml)
[![Java 21](https://img.shields.io/badge/Java-21-007396?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot 3.4.5](https://img.shields.io/badge/Spring_Boot-3.4.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://github.com/spring-projects/spring-boot/releases/tag/v3.4.5)
[![Spring Cloud 2024.0.0](https://img.shields.io/badge/Spring_Cloud-2024.0.0-6DB33F?style=flat-square&logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![GraphQL DGS](https://img.shields.io/badge/GraphQL_DGS-8.0.0-E10098?style=flat-square&logo=graphql&logoColor=white)](https://netflix.github.io/dgs/)
[![QueryDSL](https://img.shields.io/badge/QueryDSL-5.0.0-0769AD?style=flat-square)](http://querydsl.com/)
[![Resilience4j](https://img.shields.io/badge/Resilience4j-1E88E5?style=flat-square)](https://resilience4j.readme.io/)
[![Redis](https://img.shields.io/badge/Redis-DC382D?style=flat-square&logo=redis&logoColor=white)](https://redis.io/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-316192?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Gradle 8.14.3](https://img.shields.io/badge/Gradle-8.14.3-02303A?style=flat-square&logo=gradle&logoColor=white)](https://docs.gradle.org/8.14.3/userguide/userguide.html)

함께 성장하는 미션 기반 커뮤니티 플랫폼의 백엔드 서비스입니다.

## 기술 스택

| 카테고리                 | 기술                                             |
|----------------------|------------------------------------------------|
| **Framework**        | Spring Boot 3.4.5, Spring Cloud 2024.0.0       |
| **Language**         | Java 21                                        |
| **Build**            | Gradle 8.14.3                                  |
| **Database**         | PostgreSQL (Production), H2 (Test)             |
| **Cache**            | Redis (Lettuce)                                |
| **Messaging**        | Redis Streams + Pub/Sub (푸시 발행 / 실시간 릴레이)  |
| **API**              | REST + GraphQL (Netflix DGS)                   |
| **Documentation**    | Spring REST Docs + OpenAPI 3.0                 |
| **Query**            | QueryDSL 5.0.0 (jakarta, 타입 안전 쿼리)             |
| **Resilience**       | Resilience4j (Circuit Breaker)                 |
| **Image Moderation** | ONNX Runtime 1.17.3 (Yahoo open_nsfw 모델) |
| **Image Storage**    | AWS S3 + CloudFront CDN (prod), Local FS (dev) |
| **Scheduling**       | ShedLock 5.16.0 (Redis SETNX 분산 락)              |
| **DB Migration**     | Flyway (Spring Boot BOM, DB별 마이그레이션 빈 10개 — LUT-595·LUT-629 tower_db) |
| **Push**             | Firebase Admin 9.2.0 (FCM)                     |
| **IAP 검증**          | Apple App Store Server Library 5.2.0, Google Play Developer API |
| **Formatting**       | Spotless 6.25.0 + google-java-format (AOSP)     |
| **API Spec**         | restdocs-api-spec 0.17.1 (REST Docs → OpenAPI)  |

## 아키텍처

Gradle Multi-Module 기반 Multi-Service Monolith 구조로, Gradle 모듈 2개(service·app)와 platform composite build(kernel·infra·saga)로 구성됩니다.
단일 배포 단위 내에서 서비스별로 독립된 데이터베이스를 사용하며, MSA 전환을 대비하여 각 서비스가 자체 트랜잭션 매니저를 가지고 있습니다.

### Gradle Multi-Module 구조 (2 modules + composite build)

```
product-service/
├── service/       ← 13 서비스 + global infra 통합 모듈 (multi-srcDirs)
│   ├── src/main/java/         ← Global infra (datasource, security, moderation 등)
│   ├── user-service/src/main/java/
│   ├── guild-service/src/main/java/
│   ├── ... (13 service directories — stats-service·tower-service 포함)
│   └── shared-test/src/test/java/   ← 컨트롤러 테스트 공용 설정 (ControllerTestConfig, MockUtil 등)
└── app/           ← Bootstrap, 설정 파일, DGS codegen, JaCoCo

level-up-together-platform/    ← includeBuild (별도 레포, CI에서는 GitHub Packages)
├── kernel/    ← 순수 타입, events, Facade 인터페이스 + DTO
├── infra/     ← Spring 인프라, security, Redis
└── saga/      ← Saga 프레임워크
```

> **서비스 모듈이 하나인 이유**: user↔guild, user↔gamification 등 서비스 간 순환 의존(ADR-005 작성 시점 2026-02-12 에 4쌍)이 있어 독립 Gradle 모듈로 분리 불가.
> 디렉토리로 논리적 경계를 유지하되 단일 컴파일 단위로 구성.

> **adminservice**(홈 배너, featured content)는 별도 레포 `admin-service`(Admin Backend)로 이전됨.

**주요 아키텍처 특징:**

- **Facade Pattern**: 서비스 간 통신은 Facade 인터페이스 (`UserQueryFacade`, `GuildQueryFacade`, `GamificationQueryFacade`, `MissionQueryFacade`, `TowerQueryFacade`)를 통해 수행
- **Event-Driven**: Spring Events를 활용한 서비스 간 느슨한 결합 + 프로필 스냅샷 동기화
- **Redis Caching**: 자주 조회되는 데이터의 캐싱으로 성능 최적화
- **Redis Streams / Pub-Sub**: `stream:app-push`로 FCM 푸시 비동기 발행(`AppPushMessageProducer/Consumer`), `notification:realtime`·`chat:guild:realtime`·`chat:dm:realtime`·`tower:instance:realtime` Pub/Sub으로 WebSocket 실시간 릴레이(인스턴스 로컬 브로커 보완, ADR-009)
- **Saga Pattern**: 분산 트랜잭션 관리 (MSA 전환 대비)
- **Distributed Lock (ShedLock)**: 멀티 EC2 인스턴스 환경에서 `@Scheduled` 동시 실행 방지 (Redis SETNX)
- **Image Moderation**: ONNX 기반 NSFW 이미지 자동 검증 (AOP)
- **Image Storage**: prod에서 S3 + CloudFront CDN, dev에서 로컬 파일시스템 (`@Profile` 분기)
- **i18n**: MessageSource 기반 다국어 지원 (en/ko/ja/ar/zh — zh 는 간체). 화면 언어는 Accept-Language, 사용자 글 번역 대상은 X-Content-Language
- **Content Translation**: Google Translation API 연동, 3-tier 캐시 (Redis → DB → API)
- **DB Migration (Flyway)**: DB별 `xxxFlywayMigration` 빈이 기동 시 스키마를 맞춘 뒤 Hibernate `validate` (`app.flyway.enabled` — dev·prod 활성,
  prod 는 2026-10-28 config 활성화·baseline `1.1.3.12`). 큰 데이터 보정은 SQL 레포 수동 적용. 상세: [`docs/DB_MIGRATION.md`](docs/DB_MIGRATION.md)
- **Browse-First**: 비로그인 상태에서 홈/피드/길드/상점/프로필 GET 열람 허용 (작성/수정/구매는 인증 필요).
  공개 경로는 `SecurityConfigPublicEndpointTest`가 회귀 가드 (LUT-350)

### 시스템 아키텍처

```mermaid
graph TB
    subgraph Client["클라이언트"]
        APP["모바일 앱<br/>(React Native)"]
        WEB["웹 앱<br/>(Next.js)"]
        ADMIN["어드민<br/>(Next.js)"]
    end

    subgraph Gateway["API Gateway Layer"]
        SSL["HTTPS/SSL<br/>:8443"]
    end

    subgraph Application["Level Up Together MVP (Spring Boot 3.4.5)"]
        subgraph Services["Service Modules"]
            USER["userservice<br/>인증, 프로필<br/>친구·차단, 약관"]
            MISSION["missionservice<br/>미션 관리, Saga<br/>미션북"]
            GUILD["guildservice<br/>길드, 멤버<br/>게시판, 거점"]
            CHAT["chatservice<br/>길드 채팅, DM<br/>읽음 상태"]
            META["metaservice<br/>공통코드, 레벨설정<br/>캘린더"]
            FEED["feedservice<br/>활동 피드<br/>좋아요, 댓글"]
            NOTIF["notificationservice<br/>알림, 푸시<br/>알림 설정"]
            GAMIF["gamificationservice<br/>칭호, 업적, 경험치<br/>출석, 이벤트, 시즌<br/>상점, 인벤토리, 다이아"]
            BFF["bffservice<br/>데이터 집계<br/>통합 검색"]
            NOTICE["noticeservice<br/>공지/안내"]
            SUPPORT["supportservice<br/>1:1 문의, 신고"]
            STATS["statsservice<br/>DAU 수집<br/>KPI 스냅샷"]
            TOWER["towerservice<br/>레벨업 탑<br/>presence·채팅·NPC"]
        end

        subgraph Global["Global Infrastructure"]
            SAGA["Saga Pattern<br/>분산 트랜잭션"]
            SECURITY["JWT/OAuth2<br/>보안 필터"]
            CACHE["Redis Cache<br/>메타데이터 캐싱"]
            MODERATION["Image Moderation<br/>ONNX NSFW 검증"]
            FACADE["Facade Pattern<br/>서비스 간 통신"]
        end
    end

    subgraph Databases["PostgreSQL Databases"]
        USER_DB[("user_db")]
        MISSION_DB[("mission_db")]
        GUILD_DB[("guild_db")]
        CHAT_DB[("chat_db")]
        META_DB[("meta_db")]
        FEED_DB[("feed_db")]
        NOTIF_DB[("notification_db")]
        GAMIF_DB[("gamification_db")]
        STATS_DB[("stats_db")]
        TOWER_DB[("tower_db")]
    end

    subgraph External["External Services"]
        REDIS[("Redis<br/>캐시/스트림")]
    end

    APP --> SSL
    WEB --> SSL
    ADMIN --> SSL

    SSL --> BFF
    SSL --> USER
    SSL --> MISSION
    SSL --> GUILD
    SSL --> FEED
    SSL --> NOTIF

    USER --> USER_DB
    MISSION --> MISSION_DB
    GUILD --> GUILD_DB
    CHAT --> CHAT_DB
    META --> META_DB
    FEED --> FEED_DB
    NOTIF --> NOTIF_DB
    GAMIF --> GAMIF_DB
    STATS --> STATS_DB
    TOWER --> TOWER_DB

    CACHE --> REDIS

    classDef service fill:#4a90d9,stroke:#2c5282,color:#fff
    classDef db fill:#48bb78,stroke:#276749,color:#fff
    classDef external fill:#ed8936,stroke:#c05621,color:#fff
    classDef client fill:#9f7aea,stroke:#6b46c1,color:#fff

    class USER,MISSION,GUILD,CHAT,META,FEED,NOTIF,GAMIF,BFF,NOTICE,SUPPORT,STATS,TOWER service
    class USER_DB,MISSION_DB,GUILD_DB,CHAT_DB,META_DB,FEED_DB,NOTIF_DB,GAMIF_DB,STATS_DB,TOWER_DB db
    class REDIS external
    class APP,WEB,ADMIN client
```

### 아키텍처 결정 기록 (ADR)

`docs/adr/` — ADR-001 Multi-Service Monolith · ADR-002 Event-Driven 통신 · ADR-003 Saga · ADR-004 BFF · ADR-005 Gradle Multi-Module 전환 ·
ADR-006 MSA/Admin Service 전략 · [ADR-007](docs/adr/ADR-007-Flyway%20Per-Database%20Migrations-20261023.md) DB별 Flyway 마이그레이션 ·
[ADR-008](docs/adr/ADR-008-KPI%20Read%20Model%20via%20Direct%20Read-Only%20SQL-20261023.md) KPI 읽기 모델(읽기 전용 직접 SQL) ·
[ADR-009](docs/adr/ADR-009-WebSocket%20Redis%20PubSub%20Relay-20261012.md) WebSocket Redis Pub/Sub 릴레이 ·
[ADR-010](docs/adr/ADR-010-Internal%20API%20Authentication%20with%20Shared%20Secret%20and%20ALB%20Source%20Restriction-20261208.md) 내부 API 인증(공유 시크릿 + ALB 출발지 제한) ·
[ADR-011](docs/adr/ADR-011-User%20Content%20Translation%20On%20Demand%20with%20Layered%20Cache-20261208.md) 사용자 글 번역 ·
[ADR-012](docs/adr/ADR-012-Notification%20and%20Push%20Pipeline%20on%20Redis%20Streams%20without%20Kafka-20261208.md) 알림·푸시 파이프라인(Kafka 없이 Redis Stream) ·
[ADR-013](docs/adr/ADR-013-Distributed%20Scheduler%20Lock%20with%20ShedLock%20on%20Redis-20261208.md) 스케줄러 분산 락(ShedLock) ·
[ADR-014](docs/adr/ADR-014-Backward%20Compatible%20API%20and%20Deploy%20Order%20for%20App%20Store%20Releases-20261208.md) API 하위호환·배포 순서 ·
[ADR-015](docs/adr/ADR-015-Mission%20Completion%20Saga%20State%20Persistence%20and%20Idempotent%20Steps-20261227.md) 미션 완료 Saga 상태 저장·멱등 단계(1단계 멱등 키만 구현).
ADR-010~014 는 이미 구현된 결정을 2026-12-08 에 사후 기록한 것이다.

도메인 문서: [`FEATURES`](docs/FEATURES.md)(도메인별 비즈니스 규칙) · [`EVENT_FLOWS`](docs/EVENT_FLOWS.md) · [`INTERNAL_API`](docs/INTERNAL_API.md) ·
[`SUBSCRIPTION_IAP`](docs/SUBSCRIPTION_IAP.md)(인앱결제·구독) · [`KPI_STATS`](docs/KPI_STATS.md)(DAU·KPI 스냅샷) · [`DB_MIGRATION`](docs/DB_MIGRATION.md)(Flyway) ·
[`IMAGE_INFRA`](docs/IMAGE_INFRA.md) · [`JWT_TOKEN_LIFECYCLE`](docs/JWT_TOKEN_LIFECYCLE.md) · [`SOCIAL_ACCOUNT_LIFECYCLE`](docs/SOCIAL_ACCOUNT_LIFECYCLE.md) ·
[`CODE_FORMATTING`](docs/CODE_FORMATTING.md)

### 서비스 간 의존성

```mermaid
graph LR
    subgraph "API Layer"
        BFF["bffservice"]
    end

    subgraph "Domain Services"
        USER["userservice"]
        MISSION["missionservice"]
        GUILD["guildservice"]
        FEED["feedservice"]
        NOTIF["notificationservice"]
        META["metaservice"]
        GAMIF["gamificationservice"]
    end

    subgraph "Infrastructure"
        FACADE["Facade Interfaces<br/>(UserQuery/GuildQuery/GamificationQuery/MissionQuery/TowerQuery)"]
        SAGA["saga"]
        EVENTS["Spring Events"]
        CACHE["Redis Cache"]
    end

    BFF -->|facade| USER
    BFF -->|facade| GUILD
    BFF -->|facade| GAMIF
    BFF --> MISSION
    BFF --> FEED

    MISSION -->|facade| USER
    MISSION -->|facade| GUILD
    MISSION -->|facade| GAMIF
    MISSION --> SAGA
    MISSION -.->|event| FEED

    GUILD -->|facade| USER
    GUILD -->|facade| GAMIF
    GUILD -.->|event| FEED
    GUILD -.->|event| NOTIF
    GUILD --> CACHE

    FEED -->|facade| USER
    FEED -->|facade| GAMIF
    FEED --> CACHE

    NOTIF -->|facade| USER

    USER --> META
    USER --> CACHE
    MISSION --> META
    GUILD --> META

    GAMIF -.->|event| NOTIF
    GAMIF -.->|event| FEED

    style BFF fill:#e2e8f0,stroke:#4a5568
    style FACADE fill:#e0f2fe,stroke:#0284c7
    style SAGA fill:#fed7d7,stroke:#c53030
    style EVENTS fill:#fef3c7,stroke:#d97706
    style CACHE fill:#dbeafe,stroke:#2563eb
```

### Event-Driven 아키텍처

서비스 간 직접 의존성을 줄이고 느슨한 결합을 위해 Spring Events를 활용합니다.

```mermaid
graph LR
    subgraph "Event Publishers"
        GUILD_SVC["GuildService"]
        MISSION_SVC["MissionCommentService"]
        FRIEND_SVC["FriendService"]
        USER_SVC["Oauth2Service / MyPageService"]
        FEED_SVC["FeedCommandService"]
    end

    subgraph "Events"
        GJE["GuildJoinedEvent"]
        GME["GuildMasterAssignedEvent"]
        FRE["FriendRequestAcceptedEvent"]
        MCE["MissionCommentEvent"]
        UPC["UserProfileChangedEvent"]
        USE["UserSignedUpEvent"]
        FLE["FeedLikedEvent"]
    end

    subgraph "Event Listeners"
        ACH_LISTENER["AchievementEventListener"]
        NOTIF_LISTENER["NotificationEventListener"]
        FEED_LISTENER["FeedProjectionEventListener"]
        STATS_LISTENER["UserStatsCounterEventListener"]
        SNAPSHOT["*ProfileSnapshotEventListener<br/>(chat/feed/guild/mission)"]
        SIGNUP_LISTENER["UserSignedUpEventListener"]
    end

    GUILD_SVC -->|publish| GJE
    GUILD_SVC -->|publish| GME
    FRIEND_SVC -->|publish| FRE
    MISSION_SVC -->|publish| MCE
    USER_SVC -->|publish| UPC
    USER_SVC -->|publish| USE
    FEED_SVC -->|publish| FLE

    GJE --> ACH_LISTENER
    GJE --> FEED_LISTENER
    GME --> ACH_LISTENER
    FRE --> NOTIF_LISTENER
    FRE --> FEED_LISTENER
    FRE --> STATS_LISTENER
    MCE --> NOTIF_LISTENER
    MCE --> STATS_LISTENER
    UPC --> SNAPSHOT
    USE --> SIGNUP_LISTENER
    FLE --> STATS_LISTENER

    style GJE fill:#fef3c7,stroke:#d97706
    style GME fill:#fef3c7,stroke:#d97706
    style FRE fill:#fef3c7,stroke:#d97706
    style MCE fill:#fef3c7,stroke:#d97706
    style UPC fill:#fef3c7,stroke:#d97706
    style USE fill:#fef3c7,stroke:#d97706
    style FLE fill:#fef3c7,stroke:#d97706
```

### 데이터베이스 ERD

```mermaid
erDiagram
    user_db {
        users PK
        friendship "친구·차단(BLOCKED)"
        terms
        term_versions
        user_term_agreements FK
        user_ui_preference "UI 환경설정(LUT-437)"
        user_blacklist
        daily_mvp_exclusion
    }

    mission_db {
        mission PK
        mission_template
        mission_participant FK
        mission_execution FK
        mission_execution_image
        mission_state_history
        mission_comment
        daily_mission_instance FK
        daily_mission_instance_image
        recommended_mission "첫 미션 추천(LUT-782)"
        mission_idempotency_key
    }

    guild_db {
        guild PK
        guild_member FK
        guild_member_daily_point "활동 포인트(LUT-483)"
        guild_invitation FK
        guild_join_request
        guild_post
        guild_post_comment
        guild_experience_history
        guild_headquarters_config
        guild_master_succession
    }

    chat_db {
        guild_chat_message PK
        guild_chat_participant
        guild_chat_read_status
        guild_direct_conversation
        guild_direct_message FK
    }

    feed_db {
        activity_feed PK
        activity_feed_image
        feed_comment FK
        feed_comment_like
        feed_like FK
    }

    notification_db {
        notification PK
        notification_preference FK
        device_token
        admin_push_campaign "LUT-508"
    }

    meta_db {
        common_code PK
        mission_category
        user_level_config
        guild_level_config "누적 포인트 기준(LUT-483)"
        attendance_reward_config
        content_translation
        profanity_word
        app_setting "LUT-708"
        widget_message "LUT-775"
        widget_streak_color "LUT-816"
    }

    gamification_db {
        title PK
        achievement PK
        achievement_category
        check_logic_type
        user_title FK
        user_achievement FK
        user_stats
        user_experience
        user_category_experience
        experience_history
        attendance_record
        event
        season
        season_rank_reward
        season_reward_history
        daily_mvp_history
        daily_mvp_category_stats
        shop_item
        user_item FK
        item_grant "어드민 수동 지급(LUT-472)"
        user_diamond
        diamond_history
        diamond_bundle "핑크다이아 묶음(IAP)"
        diamond_bundle_purchase
        user_subscription "구독(LUT-450)"
        subscription_payment_history
        subscription_stipend
        shop_gift "선물(LUT-887)"
        shop_gift_funding
        shop_gift_restriction
        shop_gift_restriction_log
        plan_list_price
        item_push_setting
        item_push_message
        item_push_send_log
        like_given_log "LUT-890"
        practice_shield_log "LUT-924"
    }

    stats_db {
        user_daily_activity PK
        user_daily_language "LUT-900"
        first_day_retention "LUT-779"
        daily_kpi_snapshot
        cohort_retention
        cohort_revenue
        fx_rate
    }

    tower_db {
        tower_floor PK
        tower_floor_light FK
        tower_floor_effect_layer FK
        tower_floor_pixel_art
        tower_floor_guide
        tower_floor_guide_line FK
        tower_instance
        tower_occupant FK
        tower_user_state
        tower_floor_visit
        tower_mission_seat
        tower_chat_log
        tower_npc
        tower_npc_entry
        tower_npc_entry_report
        tower_npc_line FK
        tower_npc_locked_line FK
        tower_npc_form
        tower_visitor_sanction
        tower_visitor_report
        tower_setting
    }

    user_db ||--o{ mission_db : "creator_id"
    user_db ||--o{ guild_db : "master_id/member"
    user_db ||--o{ feed_db : "user_id"
    user_db ||--o{ notification_db : "user_id"
    user_db ||--o{ gamification_db : "user_id"
    user_db ||--o{ stats_db : "user_id"
    user_db ||--o{ tower_db : "user_id"
    mission_db ||--o{ feed_db : "mission_id"
    guild_db ||--o{ feed_db : "guild_id"
    guild_db ||--o{ chat_db : "guild_id"
```

## 시작하기

### 요구사항

- JDK 21 (또는 JDK 25 with toolchain)
- Gradle 8.14+
- PostgreSQL / Redis (또는 test 프로필 사용)

### 빌드 및 실행

```bash
# 빌드
./gradlew clean build

# 전체 테스트 실행 (service + app, 약 7,300 tests — platform 테스트는 포함되지 않음)
./gradlew test

# 모듈별 테스트 실행 (platform 2026-12-06 · service/app 2026-12-10 기준)
./gradlew :level-up-together-platform:kernel:test   # 294 tests
./gradlew :level-up-together-platform:infra:test    # 98 tests (resolver/profanity 테스트는 service 모듈)
./gradlew :level-up-together-platform:saga:test     # 72 tests
./gradlew :service:test                             # 7,355 tests (12개 skipped)
./gradlew :app:test                                 # 175 tests (@SpringBootTest·통합·벤치마크, 3개 skipped)

# 단일 테스트 클래스 실행 (모듈 지정)
./gradlew :service:test --tests "*.Oauth2ControllerTest"

# 단일 테스트 메서드 실행
./gradlew :service:test --tests "*.Oauth2ControllerTest.getOauth2LoginUri"

# 병렬 빌드
./gradlew test --parallel

# 애플리케이션 실행 (기본 포트: 8443)
./gradlew bootRun

# 테스트 프로필로 실행 (포트: 18080, H2 인메모리 DB)
./gradlew bootRun --args='--spring.profiles.active=test'
```

### 코드 포맷팅 (Spotless + google-java-format AOSP)

```bash
./gradlew spotlessApply   # 자동 포맷 적용
./gradlew spotlessCheck   # CI에서 사용 (위반 시 빌드 실패)
```

AOSP 스타일(4-space, 100col, alphabet import sort). IntelliJ는 `google-java-format` 플러그인 + AOSP 모드 권장, 또는 Code Style을 Default IDE로 두면 거의 일치. 상세 가이드는 [`docs/CODE_FORMATTING.md`](docs/CODE_FORMATTING.md).

### API 문서 생성

```bash
./gradlew openapi3 && ./gradlew sortOpenApiJson && ./gradlew copySortedOpenApiJson
```

### GraphQL 클래스 생성

```bash
./gradlew generateJava
```

### 테스트 커버리지

JaCoCo를 사용하며 `service` 모듈 `jacocoTestCoverageVerification`이 **INSTRUCTION 80% + BRANCH 80%** 두 룰을 `check`/CI에서 강제합니다
(`jacocoExcludes` 가 리포트·게이트에 동일 적용). `app` 모듈의 75% 룰은 `check`에 연결되지 않아 무효입니다.

```bash
# 테스트 실행 후 커버리지 리포트 생성
./gradlew test jacocoTestReport

# 리포트 위치: service/build/reports/jacoco/html/index.html (서비스 코드), app/build/reports/jacoco/html/index.html
```

## 주요 기능

### 사용자 (User Service)

- OAuth2 소셜 로그인 (Google, Kakao, Apple)
- **Signup Token 기반 가입 흐름** — OAuth 콜백(웹) 또는 `POST /oauth/mobile/login`(앱 네이티브 SDK) 시 신규 유저에게 임시 토큰(Redis 30분 TTL) 발급,
  `POST /oauth/complete-signup`(헤더 `X-Signup-Token`, 닉네임/약관 동의) 시점에 비로소 INSERT. 재진입 시 `GET /oauth/signup-session/check`로 토큰 유효성 확인
- JWT 기반 토큰 인증 (멀티 디바이스 지원)
- **회원탈퇴 cool-down** — 탈퇴 후 `app.user.withdrawal.cool-down-days`(기본 7일)이 지나야 동일 이메일+provider 재가입 허용
- **약관 관리** — `terms` → `term_versions`(DRAFT→PUBLISHED 단방향) → `user_term_agreements`. 게시가 재동의 트리거,
  최신 버전 판정은 `published_at DESC`. 한국어가 정본이고 번역은 `*_en`·`*_ja`·`*_ar`·`*_zh` 칸(게시에는 영어 필수). 어드민은 `/api/internal/terms`
- 친구 관리 (친구 요청/수락/거절, 전체 유저 닉네임 검색)
- **유저 차단** — `friendship.status = BLOCKED`, `POST/DELETE /api/v1/friends/block/{targetId}`, `GET /api/v1/friends/blocked`.
  피드·댓글 쿼리 제외, 상호작용 알림 차단. 차단당한 쪽의 DM·친구 요청은 정상처럼 저장되지만 차단한 쪽에는 보이지 않는다
- 마이페이지 (프로필, 통계, 선호 피드 공개범위 설정, 선호 언어 설정)
- **UI 환경설정** — `GET/PUT /api/v1/users/me/preferences`, 기기 간 동기화되는 화면 토글(완료 미션 접기 등)과 레벨업 구독 권유 기록(나중에 횟수·마지막 자동 이동 시각·권유한 레벨). 알림 설정과 분리
- **공개 프로필** — 친구 수 노출, 주간 캘린더·피드 탭 비로그인 열람 허용
- **디바이스 세션** — 세션 키는 `deviceId` 기준. `deviceType`(`web`/`ios`/`ipad`/`android`)은 `DeviceTypeResolver`가
  단일 규칙으로 정규화 (클라이언트 값 우선 → User-Agent 추정 → `web` 폴백)
- **닉네임 옆 국기** — `PUT /api/v1/mypage/country`. 공개 응답에는 표시를 켠 경우에만 `country_code` 가 나간다

### 게이미피케이션 (Gamification Service)

- 경험치/레벨 시스템
- 업적/칭호 시스템 (LEFT+RIGHT 조합 방식)
  - Strategy 패턴 기반 동적 업적 체크
  - 미션 카테고리별 완료 횟수 업적 지원
- **유저 통계 (UserStats)**: 미션 완료, 길드 미션 완료, 좋아요 수신, 친구 수, 길드 가입 수 등 이벤트 기반 자동 카운팅
- 출석 체크 (연속 출석 보너스)
- 이벤트 관리 (기간별 이벤트)
- 시즌 관리 (시즌별 랭킹, 보상)
- **랭킹** `/api/v1/rankings` (전체·미션·스트릭·업적·실시간·레벨·주간/월간·카테고리·친구·내 순위): 시즌 전체 + 주간/월간.
  전체/미션/스트릭/업적/실시간/레벨 계열은 **비로그인 열람 허용**, `/my*`·`/nearby`·`/friends`는 로그인 필요
- **기록 통계** — `GET /api/v1/statistics/summary`(누적 달성·최장 스트릭·등급 도달 이력) +
  `GET /api/v1/missions/statistics/monthly`(월간 리포트). 무료 유저는 최근 30일 범위의 월만, 과거 월은 구독 필요(`050301`).
  읽기 API 중 구독 게이팅은 기록 통계와 탑 구독자 전용 NPC 대사
- **연속 실천·구독자 방어권** — 하루 미션 1개 이상 완료한 날의 연속. 놓친 날이 끝나면 `PracticeShieldScheduler` 가 방어권을 쓰고
  다음 날 `PRACTICE_SHIELD_USED` 알림. 월별 캘린더에 `shielded_dates`
- **구독 파생** — 피드/댓글·공개 프로필·레벨 랭킹·홈/시즌 MVP·길드원·DM 상대·친구/차단 목록의 `is_subscriber` 표시(조회 실패 시 false), 스티펜드 지급 푸시 `SUBSCRIPTION_STIPEND`(LUT-489)
- **다이아**: 획득/사용 원장(`DiamondType` — `LEVEL_UP` / `MISSION_BOOK` / `SHOP` / `PINK_PURCHASE` / `SUBSCRIPTION` / `GIFT`(선물에 쓴 핑크)), 잔액 조회(블루/핑크 분리, `balance`는 합계)

### 상점 / 인벤토리 (Shop — Gamification Service)

프로필 꾸미기 아이템을 다이아로 구매·장착하는 기능입니다.

- **아이템 조회** `GET /api/v1/shop-items` — **비로그인 열람 허용**. 희귀도 → 가격 → ID 오름차순
- **구매** `POST /api/v1/shop-items/{id}/purchase` — 다이아 차감 + 인벤토리 지급이 한 트랜잭션 (지급 실패 시 차감 롤백)
- **인벤토리** `GET /api/v1/user-items`, `POST /api/v1/user-items/{id}/equip|unequip`
- **아이템 타입**: BASIC(날개) / FULL(전신) / HEAD(머리) / EFFECT(이펙트) / ETC(기타)
  - 장착 배타: BASIC ↔ FULL은 몸 영역을 공유하므로 상호 배타, 나머지는 타입 단위
- **가격은 고정가** (LUT-758 — LUT-348 의 등급 차이 할증 폐지)
  - 어드민 입력가 `price` 가 곧 판매가. 응답 `price`/`effective_price`/`list_price` 는 모두 같은 값(필드는 구앱 호환·할인 행사용으로 유지)
  - 구매 차감·잔액 부족(120605) 판정도 같은 값 — 표시가 = 결제가
  - `LevelRarityPolicy` 는 레벨 → 등급 매핑(`<3` COMMON / `<10` UNCOMMON / `<200` RARE / `<500` EPIC / `<900` LEGENDARY / 그 이상 MYTHIC)과 잠금에만 쓴다
- **상위 등급 부분 해금** — 내 등급 이하는 전부 해금, 내 등급 위는 **각 섹션에서 가격이 가장 낮은 3개**만 해금.
  섹션 단위는 **탭(`ShopTabGroup`: WINGS=BASIC·FULL / ETC=나머지) × 희귀도**
- **동시 구매 방어** — 다이아 낙관적 락(`@Version`) + `uk_user_item` 유니크 제약 (중복 구매는 실패 처리해 이중 차감 방지)
- **선물하기** — `POST /api/v1/shop/gifts`. 친구에게 아이템을 선물하고 핑크 다이아만 차감한다. 결제가 환불되면 그 핑크로 보낸 선물을 회수한다
- **어드민 연동** — `/api/internal/shop-items`(아이템 관리), `/api/internal/shop-purchases`(구매이력),
  `/api/internal/item-grants`(수동 지급·회수, 멱등), `/api/internal/diamond-bundles`(묶음상품), `/api/internal/diamond-payments`(결제이력)
- **번들 삭제 금지** (LUT-404) — 결제 기록이 있는 다이아 번들은 삭제 불가, 활성 토글만 (CS·재무 증적)

### 내 아바타 (Avatar — Gamification Service)

몸이 있는 캐릭터입니다. 프로필 꾸미기 아이템과 표가 다릅니다(`avatar_part`·`avatar_palette`·`user_avatar`).

- **내 아바타** `GET /api/v1/avatar/me` — 저장한 구성·그릴 그림(`render.front`·`side`) + 입을 수 있는 부위·성별별 기본 구성·고를 수 있는 색
- **저장** `PUT /api/v1/avatar/me` — 성별·피부색·입을 부위를 통째로 저장(상의·하의 필수), 저장할 때마다 `version` +1
- **남의 아바타** `GET /api/v1/avatars/{userId}` — **비로그인 열람 허용**. 그릴 것만 준다. 아바타가 없는 유저·내가 차단한 유저·탈퇴한 유저는 `configured: false`(탈퇴하면 아바타 구성을 지운다 — 가진 부위·구매 기록은 남긴다)
- **`available`** — 남·녀 각각 몸·상의·하의의 기본 제공 부위가 판매 중이어야 true. 그 전에는 웹이 아바타 입구를 보여 주지 않는다
- **아바타 상점** `GET /api/v1/avatar/catalog` — **비로그인 열람 허용**. 판매 중인 부위 + 내가 가진 부위, 부위마다 가졌는가·잠겼는가·살 수 있는가
- **부위 구매** `POST /api/v1/avatar/parts/{partId}/purchase` — 블루 다이아 먼저, 모자란 만큼 핑크. `Idempotency-Key` 로 한 번만 결제, 구매 알림 `AVATAR_PART_PURCHASED`
- **묶음 구매** `POST /api/v1/avatar/bundles/{bundleId}/purchase` — 한 벌 묶음. 낼 값 = 묶음 가격 − 이미 가진 부위의 낱개 가격(0 이상), 안 가진 부위만 받는다. 목록의 `bundles[]` 에 `my_price`·`purchasable`
- **레벨 보상** — 획득 레벨을 적은 부위는 그 레벨이 되면 무료로 받는다(레벨업 때 지급 + 알림 한 건 `AVATAR_PART_GRANTED`, 내 아바타·상점 목록을 열 때 빠진 것 채우기)
- **어드민 연동** — `/api/internal/avatar/parts`(부위·그림 등록), `/api/internal/avatar/palettes`(색 목록), `/api/internal/avatar/bundles`(묶음 등록·판매 상태), `/api/internal/avatar/level-rewards/backfill`(이미 그 레벨을 넘은 유저에게 레벨 보상 채우기 — 배포 뒤 한 번), `/api/internal/avatar/stats`(판매 수·보유 유저 수·지금 착용한 유저 수 — 요청 때 집계, 한국 시간 날짜)·`/api/internal/avatar/purchases`(구매 이력)
- 상세: [`docs/FEATURES.md`](docs/FEATURES.md) "내 아바타" · 운영 배포 순서와 배포 뒤 할 일: 같은 문서 "아바타 운영 배포"

### 인앱결제 · 구독 (IAP — Gamification Service)

핑크다이아 묶음(소모품)과 멤버십 구독은 앱(RN)이 스토어 결제를 마친 뒤 서버가 영수증을 검증하고 지급합니다.

- **다이아 묶음** `POST /api/v1/diamond-bundles/{id}/purchase` — iOS는 `transaction_id`(App Store Server API 검증, 영수증 없어도 됨),
  Android는 `purchase_token`(Play Developer API). `store_transaction_id` 유니크로 **멱등 지급** — 같은 트랜잭션 재전달은 기존 기록으로 응답
- **지급 신뢰성** — 앱 기동 시 미완료 트랜잭션 여러 건이 동시에 재전달되면 `UserDiamond` 낙관적 락이 충돌하므로
  최대 3회 재시도. 클라이언트는 서버 지급 성공 후에만 `finishTransaction` → 실패분은 다음 기동/전역 리스너가 직렬로 재처리
- **구독** `POST /api/v1/subscriptions/verify`(최초 구매·복원 공용, 멱등) · `GET /api/v1/subscriptions/me`(만료+자동갱신이면 스토어 재조회로 자가 치유) ·
  스토어 서버 알림 웹훅 `POST /api/v1/webhooks/subscriptions/{apple|google}` — 상태의 진실은 항상 스토어 재조회
- **환경 분리** — 검증 자격증명(`iap.*`)은 config-repository의 dev/prod yml에 앱별(번들 ID·app-id·패키지)로 등록.
  iOS 상품 ID는 Apple 팀 유일 제약으로 dev 앱이 `dev_` 접두사(`dev_diamond_box_*`, `dev_membership_*`)를 쓴다.
  prod 도 LUT-499 부터 `iap.verification.enabled=true` + 스토어 자격증명 등록. 상세: [`docs/SUBSCRIPTION_IAP.md`](docs/SUBSCRIPTION_IAP.md)

### 미션 (Mission Service)

- 미션 생성 및 관리 (일일/주간/월간 인터벌)
- 미션 카테고리 (시스템 카테고리 + 사용자 정의)
- 미션 참가자 진행 상태 추적
- 미션 실행 스케줄 자동 생성
- 미션 완료 시 경험치 지급 (TIMED: 120분까지 분당 1 EXP, 초과 5분당 1, 산정 상한 240분(240분 = 144) — LUT-568·696 `MissionExpPolicy`)
- **누적 EXP (QA-176)**: 미션 응답의 `total_exp_earned`는 일반(`MissionExecution`) + 고정(`DailyMissionInstance`) 완료를 historic 합산 (탈퇴/실패 참여자 기여도 유지)
- 미션북 (시스템 미션 라이브러리, 템플릿 수정 시 복제 미션에 duration/target/bonusExp 자동 전파)
- Saga 패턴 기반 분산 트랜잭션 관리
- **수행 방식 (Execution Mode)**: TIMED (시간 측정, 120분까지 분당 1 EXP·초과 5분당 1) / SIMPLE (수행 여부 체크, 고정 +10 EXP, 하루 10회 제한, 당일 3·5개째 +20 마일스톤)
- **고정 미션 (Pinned Mission)**: Template-Instance 패턴
  - 매일 자동 생성되는 일일 인스턴스
  - 미션 정보 스냅샷 저장
  - Strategy 패턴으로 일반/고정 미션 라우팅 분기
- **미션 자동 종료**: 목표 시간이 있으면 도달 시 정상 완료와 같은 Saga로 완료, 없으면 4시간(`maxExecutionMinutes=240`) 초과 시 자동 완료.
  4시간 자동 종료 EXP는 설정 `mission.execution.base-exp`(기본 120)를 쓰되 정상 4시간 완료(`timedExp(240)=144`)보다 많지 않게 클램프
  (LUT-568 `MissionExpPolicy.autoCompleteExp` — 기본값이면 120). 목표 시간 없는 미션에는 종료 전 경고 알림(180·230분 시점) 발송
- **길드 미션 라이프사이클**: 생성 즉시 모집중(`OPEN`) 전환 → 멤버 자동 참가 → `IN_PROGRESS` → `COMPLETED`. 모집중 미션은 목록 노출/수행 차단, 고정 길드미션은 고정 섹션으로 분류
- **길드 미션 자동 참가**: 미션 공개(`OPEN`) 시 생성자 제외 활성 길드원 전원 등록, 길드 가입 시에는 진행 중(`OPEN`/`IN_PROGRESS`)인 **고정** 길드미션만 등록
- **소프트 삭제**: 미션 삭제 시 물리적 삭제 대신 논리적 삭제

### 길드 (Guild Service)

- 길드 생성 및 관리
- 멤버 가입/탈퇴/추방 관리 (탈퇴 시 길드 미션 참가자 자동 정리)
- **길드 초대 시스템** (비공개 길드용)
  - 마스터/관리자가 유저 초대
  - 초대 수락/거절/취소/만료 상태 관리
- 길드 경험치/레벨 시스템 — 길드 미션 완료 시 수행 시간 기반 EXP를 길드 EXP로 부여. 고정 길드미션도 동일하게 누적.
  단 **레벨·랭킹 기준은 활동 포인트**(유저×일자 `floor(min(하루 길드미션 EXP, 60) / 10)`, 하루 최대 6점, KST 경계), EXP는 표기용
- 길드 정원 = 레벨 정원(10 + (길드 레벨 − 1)) + 추가 정원 — 추가 정원은 어드민이 길드마다 정한다(`PATCH /api/internal/guilds/{id}/extra-max-members`, 0 ~ 500), 길드 레벨이 올라도 유지
- 길드 게시판 (공지사항, 일반 게시글)
- 길드 채팅
- 길드 거점 시스템 (지도 기반)

### 활동 피드 (Feed Service)

- 활동 피드 생성 및 조회
- 피드 좋아요/댓글
- **피드 공개범위**: 미션 실행 완료 시 선택 (전체/친구/비공개), 유저 선호 공개범위 기억
- **피드 필터**: 전체(ALL)/친구(FRIENDS)/길드(GUILD)/내 글(MINE) 탭별 조회
- **미션 완료만으로는 피드가 생성되지 않음** — 완료 후 미션 상세 등록(기록 공유)에서 공개범위를 직접 선택할 때만 생성.
  `completeExecution()`의 `feedVisibility`는 "완료와 동시에 공유" 케이스용 선택 파라미터이며, 미지정 시 PRIVATE(피드 미생성)로 취급.
  생성된 피드는 note/image 변경 시 자동 동기화
- **자동 피드 생성 축소**: 칭호 획득/업적 달성/길드 가입/친구 추가 피드 비활성화, 레벨업/길드 레벨업은 10단위 마일스톤(Lv 10, 20, 30…)에서만 생성
- **프로필 피드 탭**: 타 유저 프로필의 피드 그리드는 비로그인 열람 허용 (비로그인은 PUBLIC만 조회)
- 피드 검색 기능

### 알림 (Notification Service)

- 이벤트 기반 알림 생성 — Spring Event → `NotificationEventListener` → DB 저장·실시간·푸시 일괄 처리 (Kafka 미사용)
- 푸시 알림 (FCM) — Redis Stream(`stream:app-push`) 비동기 발송, 유저 preferredLocale 기반 다국어 (발송 시점 현지화)
- 실시간 알림 — Redis Pub/Sub → WebSocket `/user/queue/notifications` (멀티 인스턴스 릴레이, 웹 미읽음 뱃지 즉시 갱신)
- 알림 설정 — 전체 푸시 on/off, 카테고리별(친구/길드/소셜/시스템/장착 아이템 푸시 `ITEM_PUSH`) on/off, 방해금지 시간(유저 타임존 기준, 푸시만 억제). MISSION/ACHIEVEMENT/INQUIRY/LEVEL/ITEM 카테고리는 토글 없이 항상 발송
- 미션 리마인더 푸시 — 미션별 요일·시각(30분 단위) 설정, 유저 타임존 기준 발송
- DM 열람 중 푸시 억제 — presence(Redis TTL 60초) 기반, 보고 있는 대화방의 알림 미생성
- 앱 아이콘 숫자 = 알림 미읽음 수. 읽음·삭제 때 badge-only silent push 로 다시 맞춘다 + 웹→앱 badgeSync 브릿지
- 디바이스 토큰 관리 (1유저 1활성 디바이스) — `/api/v1/device-tokens` (POST 등록 / DELETE 현재 기기 / DELETE `/all` / GET / POST `/badge/reset` / POST `/test-push` 테스트 발송), 알림 조회/읽음/삭제
- 알림 전체 삭제 `DELETE /api/v1/notifications` — 읽음 여부와 상관없이 내 알림을 모두 지우고 지운 개수를 돌려준다
- 알림 타입은 platform kernel `NotificationType`(42종 — 길드 마스터 자동 승계 `GUILD_MASTER_CHANGE_NOTICE`·`GUILD_MASTER_ASSIGNED`·`GUILD_MASTER_CHANGED`, 아이템 `ITEM_PURCHASED`·`SEASON_REWARD_ITEM`·`ITEM_GRANTED`, `SUBSCRIPTION_STIPEND`,
  `MISSION_AUTO_END_WARNING_FIRST/FINAL`·`MISSION_AUTO_ENDED`, `GUILD_CREATION_ELIGIBLE`, 장착 아이템 푸시 `EQUIPPED_ITEM_PUSH`, 어드민 자유 문구 `ADMIN_PUSH`,
  탑 층 해제 `TOWER_FLOOR_UNLOCKED`, 선물 `GIFT_RECEIVED`·`GIFT_REVOKED`, 방어권 사용 `PRACTICE_SHIELD_USED` 포함)에 정의
- **어드민 푸시 발송** — 어드민이 제목·본문·이동 링크를 직접 써서 전체 활성 유저 또는 일부 유저에게 발송.
  `POST /api/internal/push-campaigns`가 `admin_push_campaign` 이력(PENDING)을 커밋하면 `AdminPushCampaignDispatcher`가 비동기로 유저별
  `createNotification(ADMIN_PUSH)` 호출 — 표준 파이프라인을 타므로 SYSTEM 카테고리 토글·방해금지가 적용되고 결과는 성공/스킵/실패 건수로 이력에 남는다

### 고객 지원 / 신고 (Support Service)

- **1:1 문의** (`CustomerInquiryController`) — 문의 등록, 어드민 답변 시 사용자 푸시 + in-app 알림.
  비로그인도 접수한다 — 답변 받을 이메일 필수, 같은 IP·이메일 접수 횟수 제한, 답변은 운영자가 이메일로 보낸다(푸시 없음)
- **신고 처리** (`ReportController`)
  - `POST /api/v1/reports` — 신고 접수
  - `GET /api/v1/reports/check` — 처리 대기 여부 확인
  - 어드민 조치(admin-service `ReportActionType`) 중 `WARNING` / `USER_SUSPENDED` / `CONTENT_DELETED` 의 부수 효과를 Internal API로 MVP에 적용.
    `PROFILE_RESET` 은 MVP 를 부르지 않는다.
    길드 차단은 별도 조치 유형이 아니라 `CONTENT_DELETED` + 대상 `GUILD`(`POST /api/internal/guilds/{guildId}/ban-from-report`)
    - 경고 누적 3회 → 자동 30일 정지, 정지 누적 3회 → 영구강퇴 (임계값·기간은 admin-service 가 요청에 담아 보내는 값)
    - 경고·정지·영구강퇴 결과는 사용자에게 알림 발송 (길드 차단·콘텐츠 삭제는 알림 없음)
    - 상세 워크플로우: [`docs/INTERNAL_API.md`](docs/INTERNAL_API.md) "신고 처리 워크플로우"
- **1:1 문의 API** — `POST /api/v1/support/inquiries`(등록, 비로그인 허용 — 그때는 `email` 필수), `GET`(내 문의 목록), `GET /{id}`(상세), `GET /types`(문의 유형, 비로그인 허용)

### 국제화 (Internationalization)

- 기본 언어: English, 지원 언어: Korean, Japanese, Arabic, Chinese(간체 `zh`). 번체는 화면이 영어이고 사용자 글만 번체로 번역한다
- 유저 언어 설정: `PUT /api/v1/mypage/preferred-locale`
- 에러 메시지: i18n 메시지 키 (`error.xxx.yyy`) → MessageSource 자동 번역
- 푸시 알림: 유저 locale 기반 다국어 발송
- 콘텐츠 번역: Google Translation API — 피드·댓글·길드 글/댓글·길드·미션. 채팅·DM·탑 채팅은 묶음 번역 `POST /api/v1/translations`
- 금칙어: locale별 관리 (ko, en, ar, ja, zh — 값 검증 없음)
- DB 다국어 컬럼: 18개 엔티티(+임베디드 2개 `TowerNpcCard`·`TowerNpcLine`)에 _en·_ar·_ja·_zh 필드 (Title, Achievement, Event, Mission, MissionTemplate, MissionCategory, CommonCode, ShopItem,
  DiamondBundle, ItemPushMessage, RecommendedMission, WidgetMessage, TowerFloor, TowerFloorGuide, TowerNpc, TowerNpcForm, Term, TermVersion)
- 타임존: UTC 기반 저장, ISO 8601 포맷

### BFF (Backend-for-Frontend)

- 홈 화면 데이터 집계
- 통합 검색 (피드, 미션, 사용자, 길드)
- 다중 서비스 데이터 조합
- 홈 화면 위젯 요약 `GET /api/v1/widget/summary` — 연속 실천 일수·오늘 완료 여부·시간대별 문장
- 채팅 묶음 번역 `POST /api/v1/translations` — 길드 채팅·DM·탑 채팅에서 화면에 보이는 메시지만 번역

### 레벨업 탑 (Tower Service)

`tower_db` 사용. 상세는 CLAUDE.md "레벨업 탑" 절.

- 층 목록·입장·자동 배정 (`/api/v1/tower/floors`, 비로그인 방문객 허용) — 미션을 시작하면 탑에 자동 착석(설정)
- 실시간 위치·상태는 Redis presence + `tower:instance:realtime` 릴레이, 채팅·리액션·응원·입장 대기열
- 층별 NPC(대사·입력 받기·구독자 전용 대사)·효과 레이어·픽셀아트 배경은 어드민 내부 API(`/api/internal/tower/**`)로 관리

### 지표 집계 (Stats Service)

IR 용 KPI(DAU/WAU/MAU·리텐션·LTV·CAC)의 원천. `stats_db`(LUT-598 신설) 사용, 상세는 [`docs/KPI_STATS.md`](docs/KPI_STATS.md).

- **유저 일별 활동 — DAU 신호** (LUT-598) — `UserActivityInterceptor`가 인증된 요청마다 Redis `active:{KST날짜}` 집합에 기록(비동기, 실패해도 요청 무영향),
  00:20 KST `UserActivityFlushScheduler`가 그제·어제분을 `user_daily_activity`에 멱등 적재
- **언어별 사용자 수 — 기본 언어 밖 언어 수요** — 같은 요청의 언어(유효한 `X-Content-Language` 정규화 값, 없으면 화면 언어)를
  `active:lang:{KST날짜}:{언어}`에 기록, 활동 flush 와 함께 `user_daily_language`에 적재. 조회 `GET /api/internal/kpi/languages`
- **KPI 일별 스냅샷 · 코호트** — 00:40 KST `KpiSnapshotScheduler`가 어제·그제 `daily_kpi_snapshot` + `cohort_retention`·`cohort_revenue` 재계산(멱등).
  원천은 다른 서비스 Repository 대신 각 DB 에 읽기 전용 SQL(`*SourceReader`, ADR-008). 소급은 `POST /api/internal/kpi/rebuild`
- **Micrometer 게이지** — 최신 스냅샷을 `lut_kpi_*`로 `/showmethemoney/prometheus`에 노출 (`KpiMetricsExporter`)
- **첫날 행동별 리텐션** — 00:50 KST `FirstDayRetentionScheduler` 가 가입 후 24시간 행동으로 그룹을 나누고 D1·D7·D30 을 채운다.
  조회 `GET /api/internal/kpi/first-day-retention`
- **미션 통계** — `GET /api/internal/mission-stats/summary`·`/users`. 스냅샷 없이 요청 때 mission_db 를 읽는다
- **길드 주간 성과** — `GET /api/internal/guild-stats/weekly`. 길드별 새 길드원·활동 길드원·재방문·길드 미션 완료·데려온 가입을 KST 한 주로 센다.
  스냅샷 없이 요청 때 user·guild·mission·gamification DB 를 읽고, SQL 레포의 운영 집계 스크립트(`guild_weekly_report`)와 같은 숫자를 낸다

### Image Moderation (이미지 검증)

- ONNX Runtime 기반 NSFW 이미지 자동 검증 ($0 비용)
- `@ModerateImage` AOP 어노테이션으로 자동 적용
- Strategy Pattern: NoOp / ONNX NSFW / AWS Rekognition (설정 전환 가능)
- 적용 대상: 프로필 이미지, 길드 이미지, 미션 이미지, 이벤트 이미지, 길드 채팅·DM 이미지

### Image Storage (이미지 저장)

- `@Profile` 기반 환경별 저장소 분기 (Strategy Pattern)
- **prod**: AWS S3 (`lut-images-prod`) 업로드 + CloudFront CDN 서빙 (`images.level-up-together.com`)
- **dev/test**: 로컬 파일시스템 + Spring MVC 리소스 핸들러
- S3 키 패턴: `profile/`, `guild/`, `missions/`, `events/`, `shop-items/`, `chats/`, `tower/`, `widget/`, `avatar/`
- EC2 IAM Role 기반 인증 (AccessKey 불필요)

## 스케줄러

모든 스케줄러는 멀티 EC2 인스턴스 환경에서 안전하게 실행되도록 **ShedLock + Redis** (`@SchedulerLock`)로 분산 락을 사용합니다.

| 스케줄러                                | 주기 / Zone                          | 설명                                       |
|-------------------------------------|------------------------------------|------------------------------------------|
| `DailyMissionInstanceScheduler`     | `0 0 0 * * *` (KST)                | 고정 미션 일일 인스턴스 자동 생성 + 자정 자동완료              |
| `MissionAutoCompleteScheduler`      | 5분 간격 (fixedRate)                  | 목표 시간 도달 미션 완료 + 만료(4시간 초과) 미션 자동 종료 + 종료 전 경고 알림(180·230분) 발송 |
| `MissionIdempotencyKeyCleanupScheduler` | `0 15 * * * *` (KST, 매시)       | 24시간 지난 미션 생성 멱등 키 삭제               |
| `MissionReminderScheduler`          | 매시 0,30분 (zone 미지정 → JVM 기본 UTC) | 미션 리마인더 푸시 — 설정 요일·시각(30분 단위), 유저 타임존 매칭      |
| `ItemPushScheduler`                 | `0 * * * * *` (매분, lock 50s)       | 장착 아이템 푸시 — 유저 로컬 시각 슬롯 + 30분 캐치업 창, 상태·백오프 판정 |
| `TokenMaintenanceScheduler`         | `0 0 2 * * *` (KST), `0 30 2` (KST) | 만료된 OAuth 세션 정리 + 고아 user_sessions 참조 정리   |
| `DailyMvpHistoryScheduler`          | `0 0 0 * * *` (Asia/Seoul · Asia/Riyadh · UTC) | 타임존별 일간 MVP 히스토리 기록                       |
| `SeasonRewardScheduler`             | `0 0 3 * * *` (KST)                | 종료된 시즌의 순위 보상 자동 부여                       |
| `SubscriptionStipendScheduler`      | `0 10 0 * * *` (UTC)               | 구독자 일일 블루다이아 1개 지급 (멱등=구독ID+지급일) + 푸시 |
| `SubscriptionLedgerReconcileScheduler` | `0 30 0 * * *` (UTC)            | 활성·최근 만료 Android 구독 원장 증분 대조 + 초회 주문 STORE 정정 (백필 `source=daily` 는 0 이 정상) |
| `UserActivityFlushScheduler`        | `0 20 0 * * *` (KST)               | Redis `active:{날짜}` 활동 집합 → `stats_db.user_daily_activity` 적재 (그제·어제, 멱등) |
| `KpiSnapshotScheduler`              | `0 40 0 * * *` (KST)               | 어제·그제 `daily_kpi_snapshot` + 최근 코호트 리텐션(창이 닫힌 지표만) + 13개월 전~당월 코호트 매출 재계산(창이 닫힌 점만) (멱등) |
| `FirstDayRetentionScheduler`        | `0 50 0 * * *` (KST)               | 첫날 행동별 리텐션 — 새 가입자 그룹 분류 + 미확정 D1·D7·D30 채우기 (멱등) |
| `PracticeShieldScheduler`           | `0 5/10 * * * *` (10분마다, lock 9분) | 연속 실천 방어권 — 놓친 날을 방어권으로 덮고, 다음 날 아침 사용 알림 |
| `TranslationOrphanCleanupScheduler` | `0 30 4 * * *` (KST)               | 원문이 없어진 번역문 정리 + 7일 지난 탑 채팅 번역문 삭제 |
| `GuildMasterSuccessionScheduler`    | `0 0 10 * * *` (KST)               | 길드 마스터 자동 승계 — 3개월 미출석 마스터에게 예고, 7일 뒤 활동한 길드원에게 승계 (그사이 출석하면 취소) |
| `TowerSeatReconcileScheduler`       | 5분 fixedDelay                       | 탑 미션 중 점유자를 실제 미션 상태와 대조해 끝난 유저 정리 |
| `TowerPresenceCleanupScheduler`     | 1분 fixedDelay                       | 탑 방문객 무조작 퇴장·고아 presence·연결 집합 정리 |
| `TowerQueueScheduler`               | 2초 fixedDelay                       | 탑 입장 대기열 — 마감 지난 표 정리, 남는 자리만큼 다음 순번 입장 |
| `TowerPixelArtRecoveryScheduler`    | 10분 fixedDelay                      | 탑 픽셀아트 변환이 대기로 10분 넘게 남은 층을 다시 보낸다 |

## 캐싱 전략

Redis를 활용한 캐싱으로 서비스 간 호출을 최소화하고 성능을 최적화합니다. 캐시 이름별 TTL은 platform `infra`의 `RedisConfig`에서 정의합니다.

| 캐시 이름                                                | TTL | 설명                          |
|------------------------------------------------------|-----|-----------------------------|
| `todayPlayers`, `todayPlayersByCategory`, `mvpGuilds` | 2분  | 홈 화면 (칭호/레벨 변경 시 이벤트 evict) |
| `currentSeason`, `seasonMvpData`                      | 10분 | 시즌 (Admin 변경 시 즉시 삭제)       |
| `userTitleInfo`                                       | 5분  | 장착된 칭호 정보                   |
| `userFriendIds`                                       | 10분 | 친구 ID 목록                    |
| `userProfile`                                         | 5분  | 유저 프로필 정보                   |
| `userExists`                                          | 5분  | JWT 인증 필터 유저 존재 확인          |
| `reportUnderReview`                                   | 1분  | 신고 진행 상태                    |
| `missionCategories`, `activeMissionCategories`        | 1시간 | 마스터 데이터 (Admin evict+reload) |
| `guildLevelConfigs`, `userLevelConfigs`               | 1시간 | 레벨 설정 (무기한 캐시가 컬럼 추가 후 스테일 JSON 반환) |

그 외 설정·조회 캐시(출석 보상, 업적, `profanityWords`, `userDetailedTitleInfo` 등)는 각 `*CacheService`의 `@Cacheable`을 사용하며 **기본 설정에는 TTL이 없어(무기한) 이벤트 evict에 의존**합니다.

## API 응답 형식

모든 REST 엔드포인트는 `ApiResult<T>` 래퍼를 사용합니다:

```json
{
  "code": "000000",
  "message": "success",
  "value": {
    ...
  }
}
```

**API 필드 네이밍**: 프론트엔드와의 통신에서 모든 필드는 `snake_case`를 사용합니다.

## HTTP API 테스트

`http/` 폴더에 IntelliJ HTTP Client 형식의 API 테스트 파일이 도메인별로 분리되어 있습니다:
`oauth-jwt`, `test-login`, `user-terms`, `mypage`, `friend`, `mission`, `guild`, `guild-chat`, `guild-dm`,
`activity-feed`, `achievement`, `attendance`, `event`, `user-experience`, `notification`, `device-token`,
`bff`, `home`, `meta`, `statistics`, `subscription`, `shop-gift`, `support`, `tower`.

환경 설정: `http/http-client.env.json` (`dev` / `local` / `test`).

## 환경 설정

| 프로필     | 설명                                 |
|---------|------------------------------------|
| `test`  | H2 인메모리 DB (포트: 18080)              |
| `local` | Config Server 연동                   |
| `dev`   | 개발 서버 환경                           |
| `prod`  | 운영 서버 환경                           |
| `unit-test` / `push-test` | 단위 테스트 / 푸시 연동 테스트 전용     |
| `security-guard` | 테스트 전용 — 실제 `SecurityConfig`만 올려 공개 엔드포인트·CORS 허용 헤더를 검증(`SecurityConfigPublicEndpointTest`·`SecurityConfigCorsTest`) |

## 모니터링

- **Actuator**: `/showmethemoney` (`/health` 만 공개, 나머지는 내부 API 키 필요). 노출도 `health,info,prometheus` 로 축소(dev 2026-10-30, prod 는 v1.1.4 운영 배포 때)
- **Metrics**: Micrometer + Prometheus(`/showmethemoney/prometheus`) → Grafana Cloud(Alloy 스크레이프). KPI 게이지 `lut_kpi_*`,
  HTTP 지연은 SLO 버킷(100ms·300ms·1s·3s)만 노출

## CI/CD

- `main` push 또는 `workflow_dispatch`(수동, `skip_deploy` 옵션) → Production 롤링 배포 (`gradle-prod.yml`: Slack 시작 알림 → Build → S3 Upload → ALB Deregister → SSM Deploy → Register → Health Check → Slack 결과 알림)
- `develop`·`epic/**` push → Dev 배포 (`gradle-dev.yml`: Slack 시작 알림 → `spotlessCheck` → `clean build`(전체 테스트 + 커버리지 검증) → scp 배포 → config-server 확인 → 기동·Swagger(REST Docs JSON) 갱신 → 헬스체크 → Slack 결과 알림)
- EC2 2대 무중단 배포 (ALB Target Group 순차 등록/해제)
- 멀티 인스턴스 스케줄러는 **ShedLock**(Redis SETNX 기반)으로 단일 인스턴스에서만 실행

## Internal API (Admin Backend ↔ MVP)

`/api/internal/**` 경로는 Admin Backend가 MVP의 도메인 데이터를 조회/조작하기 위해 사용합니다. `SecurityConfig`에서는 `permitAll`이지만
**VPC 내부 접근 + 공유 시크릿 헤더 인증**으로 보호됩니다 — `InternalApiKeyFilter`가 `X-Internal-Api-Key` 헤더를
`app.security.internal-api.key`와 상수시간 비교 (키 미설정 시 fail-open). 상세: [`docs/INTERNAL_API.md`](docs/INTERNAL_API.md)
같은 필터가 **액추에이터(`/showmethemoney/**`)도 보호**합니다 — `/showmethemoney/health` 만 공개(ALB·배포 헬스체크), 나머지는
`X-Internal-Api-Key` 헤더 또는 HTTP Basic 비밀번호로 키를 보내야 합니다(Grafana Alloy 스크레이프용). KPI 스냅샷은 `lut_kpi_*` Micrometer
게이지로 `/showmethemoney/prometheus` 에 노출됩니다(`KpiMetricsExporter`).

베이스 경로 **65개**(2026-12-31 코드 기준, 중첩 경로 포함 — chat·bff·notice·support 에는 내부 API 없음). 엔드포인트·도입 티켓·신고 처리
워크플로우 전체는 [`docs/INTERNAL_API.md`](docs/INTERNAL_API.md).

| 서비스 (DB)                       | 베이스 경로 (`/api/internal/` 생략)                                                                 |
|--------------------------------|-------------------------------------------------------------------------------------------------|
| user (user_db)                 | `users`(검색·상세·블랙리스트·신고 처리 warn/suspend-from-report·즉시 탈퇴), `terms`, `daily-mvp-exclusions` |
| guild (guild_db)               | `guilds`(검색·통계·활성 토글, 신고 처리 `ban-from-report`), `guilds/{guildId}`(게시글·댓글 관리), `guilds/source-locale`(원문 언어 백필) |
| mission (mission_db)           | `missions`, `mission-templates`, `mission-participants`, `mission-comments`, `mission-images`(변형 백필), `guilds/exp`(길드 EXP 백필 — 경로는 길드 하위지만 mission 소유), `recommended-missions`(첫 미션 추천), `missions/source-locale`(원문 언어 백필) |
| feed (feed_db)                 | `feeds`, `feed-comments`, `feeds/given-likes`(좋아요 주기 백필), `feeds/source-locale`(원문 언어 백필) |
| meta (meta_db)                 | `user-level-configs`, `guild-level-configs`, `attendance-reward-configs`, `mission-categories`, `profanity-words`, `app-settings`, `widget-messages`(위젯 문장·색 구간) |
| gamification (gamification_db) | `achievements`, `achievement-categories`, `titles`, `title-grants`, `check-logic-types`, `events`, `seasons`, `seasons/{seasonId}/rank-rewards`, `experience-history`, `mvp-history` |
| gamification — 상점·결제          | `users/{userId}/items`(유저 보유 아이템), `shop-items`(+ 이미지 업로드), `shop-items/{itemId}/push-setting`·`shop-items/{itemId}/push-messages`(장착 아이템 푸시 슬롯·대사), `shop-purchases`, `item-grants`, `shop-gifts`(선물 내역·선물 제한), `diamonds`(원장·마이그레이션), `diamond-bundles`, `diamond-payments`(+ 환불 처리 `POST /{purchaseId}/refund`), `subscription-payments`(+ `POST /reconcile`), `avatar/parts`(아바타 아이템 등록·판매 상태 + 그림 올리기 `POST /images`), `avatar/palettes`, `avatar/bundles`(아바타 묶음), `avatar/level-rewards`(아바타 레벨 보상 채우기), `avatar/stats`(아바타 통계)·`avatar/purchases`(아바타 구매 이력)(아바타 색 목록 — 피부색) |
| notification (notification_db) | `push-campaigns`(어드민 푸시 발송·이력)                                                  |
| stats (stats_db)               | `stats/activity`(유저 일별 활동 수동 flush), `kpi`(daily·retention·revenue/cohorts·signups/by-channel 조회 + rebuild), `kpi/languages`(언어별 사용자 수), `kpi/first-day-retention`(첫날 리텐션), `mission-stats`(미션 통계), `guild-stats`(길드 주간 성과) |
| tower (tower_db)               | `tower/floors`(층 CRUD + `POST /images?kind=BACKGROUND\|MASK\|NPC\|NPC_MOTION`·`POST /audio`(배경 음악)·`POST /{id}/pixel-art`), `tower/settings`(탑 전체 동시 접속 상한·NPC 노출 비율·자동 착석 지정 층), `tower`(방문객 신고·제재 `visitor-reports`·`visitor-sanctions`), `tower/floors/{floorId}/guide`(첫 방문 안내), `tower/floors/{floorId}/npcs`(NPC), `tower/npcs/{npcId}/entries`(NPC 입력 받기 수집함) |

## 관련 프로젝트

| 프로젝트                               | 설명                         |
|------------------------------------|----------------------------|
| `level-up-together-frontend`       | 사용자 앱 프론트엔드 (Next.js)      |
| `LevelUpTogetherReactNative`       | 모바일 하이브리드 앱 (React Native) |
| `admin-service`                    | 어드민 백엔드 (Spring Boot)      |
| `level-up-together-admin-frontend` | 어드민 프론트엔드 (Next.js)        |
| `level-up-together-sql`            | SQL 스크립트 (DDL/DML)         |
| `config-repository`                | Spring Cloud Config 저장소    |

## 문제 해결

### QueryDSL 빌드 오류

`Attempt to recreate a file for type Q*` 오류 발생 시:

```bash
./gradlew clean compileJava
```

### Spring Cloud Config 오류 (service 모듈 테스트)

`ConfigDataMissingEnvironmentPostProcessor$ImportException` 발생 시,
`service/shared-test/src/test/resources/application.yml`에 `spring.cloud.config.enabled: false` 설정이 있는지 확인.

### 트랜잭션 매니저 미지정 오류

데이터가 저장되지 않거나 조회되지 않는 경우, `@Transactional`에 올바른 트랜잭션 매니저가 지정되어 있는지 확인하세요.

```java
// 올바른 예시
@Transactional(transactionManager = "guildTransactionManager")
public void updateGuild(...) { ...}

// 잘못된 예시 - 기본값(userTransactionManager)이 사용됨
@Transactional
public void updateGuild(...) { ...}
```

### Integration Tests 실패

`app` 모듈의 `@SpringBootTest` 는 Redis 가 필요합니다. test 프로필은 `localhost:6379`(비밀번호 없음)에 붙습니다.
`RedisConnectionException`(`Unable to connect to localhost:6379`)으로 실패하면 Redis 가 떠 있지 않은 것입니다.

```bash
# 둘 중 하나로 띄운다
brew services start redis
docker run -d --name lut-test-redis -p 6379:6379 redis:7.0-alpine

# 다른 Redis 를 쓰려면 (주소 · 포트 · 비밀번호, 필요한 것만)
TEST_REDIS_HOST=... TEST_REDIS_PORT=... TEST_REDIS_PASSWORD=... ./gradlew :app:test
```

CI 는 워크플로의 `services: redis` 가 빌드하는 컴퓨터에 Redis 를 띄웁니다. DB 는 H2 인메모리라 따로 준비할 것이 없습니다.
`@ActiveProfiles("test")` 가 붙어 있는지도 확인하세요.

### Race Condition (중복 키 오류)

동시 요청의 "없으면 생성"이 유니크 제약에 부딪히는 경우(`DataIntegrityViolationException`), **insert 를 별도 트랜잭션(`REQUIRES_NEW`) 전용 `*Creator` 빈**에
두고 호출부가 예외를 잡은 뒤 **재조회**합니다. 같은 트랜잭션에서 `saveAndFlush()` + catch 로 흡수하면 제약 위반이 영속성 컨텍스트를
오염시켜 트랜잭션이 rollback-only 가 되고, 재조회해도 커밋 시 `UnexpectedRollbackException`(요청 500)이 납니다.

```java
// *Creator — 별도 트랜잭션에서 insert 만 수행 (중복 예외는 삼키지 않고 호출자에게 던진다)
@Transactional(transactionManager = "gamificationTransactionManager", propagation = Propagation.REQUIRES_NEW)
public void create(String userId) {
    userStatsRepository.saveAndFlush(UserStats.builder().userId(userId).build());
}

// 호출부 — 중복이면 상대 요청이 만든 행을 재조회 (내부 트랜잭션이 반환한 엔티티는 detached 라 쓰지 않는다)
try {
    userStatsCreator.create(userId);
} catch (DataIntegrityViolationException e) {
    log.debug("UserStats 중복 감지, 기존 레코드 조회: userId={}", userId);
}
return userStatsRepository.findByUserId(userId).orElseThrow(...);
```

**적용 사례:** `UserStatsCreator` · `UserAchievementCreator` · `AttendanceRecordCreator` · `GuildMemberDailyPointCreator` · `UserItemCreator` ·
`NotificationCreator`(dedup) · `DailyMissionInstanceCreator`(`CreateNextPinnedInstanceStep`)

## 서버 환경

| 환경                   | URL                                                                              | 비고                       |
|----------------------|----------------------------------------------------------------------------------|--------------------------|
| **Production API**   | `https://api.level-up-together.com`                                              | ALB + EC2 x2 롤링 배포       |
| **Production Web**   | `https://level-up-together.com`                                                  |                          |
| **Production Admin** | `https://admin.level-up-together.com`                                            |                          |
| **Dev API**          | `https://dev.level-up-together.com:8443`                                         |                          |
| **Dev Admin API**    | `https://dev.level-up-together.com:8444`                                         |                          |
| **Dev Web**          | `https://dev.level-up-together.com:3000`                                         |                          |
| **Admin API**        | `https://admin-api.level-up-together.com`                                        |                          |
| **Local API**        | `https://local.level-up-together.com:8443`                                       |                          |
| **Swagger UI**       | `https://dev.level-up-together.com:29999/?urls.primaryName=product-service-api` | REST Docs 기반 OpenAPI 3.0 |
| **CDN (Images)**     | `https://images.level-up-together.com`                                           | S3 + CloudFront          |
