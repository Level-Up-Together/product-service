# ADR-013: Distributed Scheduler Lock with ShedLock on Redis

**Date:** 2026-12-08 (사후 기록)
**Status:** Accepted (Implemented — 사후 기록, 결정은 2026-04-28 `c503a0eb`, 티켓 번호 없음)
**Deciders:** Backend Team

## Context

product-service 는 `@Scheduled` 메서드로 배치 작업을 돌린다. 2026-12-08 작성 때 21개였고, 2027-01-01 기준 23개(클래스 20개)다. 2026-12-09 원문 없는 번역문 정리 `TranslationOrphanCleanupScheduler`(LUT-947), 2026-12-14 길드 마스터 자동 승계 `GuildMasterSuccessionScheduler`(LUT-969)가 더해졌다(CLAUDE.md "Scheduler & Distributed Lock" 표).

- 하루 한 번: 고정 미션 일일 인스턴스, 일간 MVP 기록, 시즌 보상, 구독자 스티펜드, 활동 flush, KPI 스냅샷, 첫날 리텐션, 번역문 정리 등
- 몇 분마다: 미션 자동 종료(5분), 방어권 배치(10분), 탑 자리 정리(5분), 픽셀아트 재변환(10분)
- 몇 초~1분마다: 장착 아이템 푸시(매분), 탑 presence 정리(1분), 탑 입장 대기열(2초)

### 운영 토폴로지

- 운영 product 는 ALB 뒤 EC2 2대다(ADR-009 참고). 두 대가 같은 jar 를 돌린다.
- Spring `@Scheduled` 는 JVM 마다 따로 돈다. 아무 장치가 없으면 **모든 작업이 두 번 돈다.**
- dev 는 1대라 이 문제가 재현되지 않는다.

### 드러난 경위

`ShedLockConfig` 도입 커밋(`c503a0eb`, 2026-04-28)의 설명: EC2 #1·#2 에서 동시에 실행되던 스케줄러가 race condition 을 일으켰다(예: unique constraint 위반). 그때 락을 붙인 스케줄러는 5개다 — `DailyMvpHistoryScheduler`, `SeasonRewardScheduler`, `DailyMissionInstanceScheduler`, `MissionAutoCompleteScheduler`, `TokenMaintenanceScheduler`.

두 번 돌면 생기는 일은 작업마다 다르다. 아래는 일반적인 결과이고, 도입 커밋이 적은 실제 증상은 첫 번째(중복 키 위반)다.

- 같은 행을 두 노드가 동시에 넣어 중복 키 위반으로 한쪽이 실패한다.
- 유니크 키가 없는 작업은 같은 보상·알림이 두 번 나간다.
- 같은 행을 두 노드가 동시에 고쳐 충돌이 나거나 한쪽 변경이 사라진다.

### 요구사항

- 한 실행 시점에 한 노드만 돌 것
- 새 인프라 없이 이미 쓰는 것으로 해결할 것
- 노드가 작업 중에 죽어도 락이 영원히 남지 않을 것
- 새 스케줄러를 만들 때 락을 빠뜨리지 않게 할 것

## Decision

**모든 `@Scheduled` 메서드에 ShedLock `@SchedulerLock` 을 붙인다. 락 저장소는 이미 쓰는 Redis 다.**

### 구성

- 라이브러리: `net.javacrumbs.shedlock:shedlock-spring` + `shedlock-provider-redis-spring` 5.16.0 (`service/build.gradle`).
- `global/config/ShedLockConfig`:
  - `@EnableSchedulerLock(defaultLockAtMostFor = "PT10M")`
  - `LockProvider` = `new RedisLockProvider(connectionFactory, "lut")`
  - `@Profile("!test & !unit-test")` — 테스트에는 락이 없다.
- Redis 키는 `job-lock:lut:{락 이름}` 이다(라이브러리 형식 `keyPrefix:environment:name`). 두 번째 칸은 고정값 `lut` 다. dev 와 prod 는 Redis 가 달라서 서로 겹치지 않는다.
- 락 획득은 `SET NX` + 만료(`lockAtMostFor`)다. 획득하지 못한 노드는 그 회차를 조용히 건너뛴다.

```java
@Scheduled(cron = "0 40 0 * * *", zone = "Asia/Seoul")
@SchedulerLock(name = "KpiSnapshotScheduler_buildDailySnapshot", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
public void buildDailySnapshot() { ... }
```

### 규칙

1. **`@Scheduled` 가 있으면 `@SchedulerLock` 도 있다.** 예외는 없다.
2. **락 이름은 `클래스명_메서드명` 으로 고유하게 짓는다.** 이름이 겹치면 서로 다른 작업이 한 락을 나눠 쓴다.
3. **`lockAtMostFor` 는 "가장 오래 걸리는 실행보다 길게, 다음 회차보다 짧게"** 고른다.
   - 노드가 작업 중에 죽으면 이 시간이 지나야 락이 풀린다.
   - 자주 도는 작업은 주기보다 짧게 둔다. 예: 매분 도는 장착 아이템 푸시 `PT50S`, 10분마다 도는 방어권 배치 `PT9M`, 5분마다 도는 미션 자동 종료 `PT4M`.
   - 하루 한 번 도는 무거운 작업은 넉넉하게 둔다. 예: KPI 스냅샷 `PT30M`.
4. **`lockAtLeastFor` 는 노드 간 시계 차이를 덮을 만큼** 둔다.
   - 작업이 아주 빨리 끝나 락을 바로 풀면, 시계가 조금 늦은 다른 노드가 같은 회차를 다시 시작할 수 있다.
   - 대부분 `PT1M`·`PT30S`·`PT10S` 다. 2초마다 도는 탑 대기열만 `PT1S` 다.
5. **작업은 다시 돌아도 같은 결과가 나오게(멱등) 만든다.** 락은 "동시에 두 번"을 막을 뿐, "실패 뒤 재실행"이나 "수동 재실행"까지 막지 않는다. 예:
   - 스티펜드는 (구독 ID, 지급일)로 한 번만 지급한다(LUT-453).
   - 활동 flush·KPI 스냅샷은 upsert 라 그제·어제를 다시 돌려도 같다(LUT-598·601).
   - 장착 아이템 푸시는 `item_push_send_log (user_id, send_date)` 유니크로 하루 1건이다(LUT-573).
   - 방어권 배치는 몇 번 돌려도 같다(LUT-924).

### 가드 테스트

- `SchedulerLockCoverageTest`(service 모듈 단위 테스트, 2026-04-28 같은 커밋)가 `io.pinkspider` 아래 `@Component` 를 스캔한다.
  - `@Scheduled` 메서드에 `@SchedulerLock` 이 없으면 실패한다.
  - 락 이름이 겹치면 실패한다.
  - 예외 목록 `EXEMPT_METHODS` 는 비어 있다.
- 컴파일 단계가 아니라 `./gradlew test`(CI 의 `check`) 단계에서 잡는다.
- 처음에는 스캔 범위가 `io.pinkspider.leveluptogethermvp` 라 `io.pinkspider.global` 아래 스케줄러를 보지 못했다. 2026-12-10 `e11c8ebc` 에서 `io.pinkspider` 로 넓혔다.
  - 2026-12-08 작성 때는 그 아래에 `@Scheduled` 가 없었다.
  - 2026-12-09 `global/translation/origin/TranslationOrphanCleanupScheduler`(LUT-947)가 그 아래에 생겼다. 락(`TranslationOrphanCleanupScheduler_cleanup`, `PT30M`/`PT1M`)도 이제 이 테스트가 검사한다.

### 락을 쓰지 않는 것

- **노드마다 따로 돌아야 하는 작업은 `@Scheduled` 로 만들지 않는다.** 예: `KpiMetricsExporter`(LUT-605)는 스크레이프 요청 때 5분 캐시로 게이지 값을 읽는다. 노드마다 자기 게이지를 내야 하므로 ShedLock 이 필요 없다.
- 그런 작업을 꼭 `@Scheduled` 로 만들어야 하면 `EXEMPT_METHODS` 에 이유와 함께 등록한다.

### ShedLock 만으로 부족한 경우

- 같은 계산이 스케줄러 밖(요청 경로)에서도 돌면 ShedLock 은 막지 못한다. ShedLock 은 `@SchedulerLock` 이 붙은 메서드 호출만 감싼다.
- 예: 탑 입장 대기열의 입장 허용 계산은 조회·입장 요청마다 돌고, `TowerQueueScheduler`(2초)는 안전망이다. 그래서 계산 자체에 별도 Redis 잠금을 둔다(LUT-701).

## Consequences

### Positive

- **새 인프라 없음**: 캐시·pub/sub 에 쓰던 Redis 를 그대로 쓴다.
- **한 줄로 적용**: 메서드에 애너테이션 하나다. 작업 코드는 바뀌지 않는다.
- **노드가 죽어도 풀린다**: `lockAtMostFor` 만료로 락이 자동으로 사라진다.
- **회귀 가드**: 새 스케줄러에 락을 빠뜨리면 테스트가 실패한다.

### Negative

- **Redis 가 멈추면 스케줄러가 멈춘다**: 락을 얻다가 예외가 나면 ShedLock 은 작업을 실행하지 않는다(fail-closed, `DefaultLockingTaskExecutor` 가 예외를 그대로 던진다). 두 번 도는 것보다 안 도는 쪽을 고른 것이다. Redis 가 돌아오면 다음 회차부터 돈다.
- **회차를 건너뛸 수 있다**: 락을 쥔 노드가 죽으면 `lockAtMostFor` 동안 아무도 돌지 않는다. 하루 한 번 작업은 그날 회차를 놓칠 수 있다 — 그래서 하루 작업은 그제·어제를 다시 계산하게 만든다(활동 flush·KPI 스냅샷).
- **어느 노드가 돌지 모른다**: 매 회차 먼저 락을 잡은 노드가 돈다. 노드 메모리에 둔 상태는 회차마다 다른 노드에 있을 수 있다. 예: 장착 아이템 푸시의 캐치업 재평가 메모(`evaluatedByDate`, LUT-545)는 노드 로컬이라, 다른 노드가 돌면 같은 유저를 다시 평가한다. 그 경우도 발송 로그 유니크가 하루 1건을 지킨다.
- **시간 설정이 사람 판단이다**: `lockAtMostFor` 를 실행 시간보다 짧게 잡으면 작업이 끝나기 전에 락이 풀려 다른 노드가 겹쳐 돈다. 실행 시간이 늘어나는 작업은 값을 다시 봐야 한다.
- **스레드 풀 공유**: 스케줄러는 `spring.task.scheduling.pool.size=4` 스레드를 나눠 쓴다. 오래 걸리는 작업이 몰리면 짧은 주기 작업이 늦어질 수 있다.

### Risks & Mitigations

| Risk | Mitigation |
|---|---|
| 새 스케줄러에 락 누락 (dev 1대에선 정상) | `SchedulerLockCoverageTest` + CLAUDE.md 규칙 |
| 락 이름 중복으로 다른 작업이 막힘 | 같은 테스트의 이름 고유성 검사, `클래스_메서드` 이름 관례 |
| 락 보유 중 노드 종료 | `lockAtMostFor` 자동 만료 + 하루 작업의 이틀치 재계산 |
| 실패 뒤 재실행·수동 재실행으로 중복 처리 | 작업 멱등 설계(유니크 키·upsert) |
| `io.pinkspider.global` 아래 스케줄러는 테스트가 못 봄 | 해결 — 2026-12-10 테스트 스캔 범위를 `io.pinkspider` 로 넓혔다. 지금 그 아래 스케줄러는 `TranslationOrphanCleanupScheduler` 1개다 |

## Alternatives Considered

> 2026-04-28 도입 커밋에 비교 기록이 없다. 아래는 이 ADR 작성 시점에 정리했다.

### 1. ShedLock + DB(JDBC) 락 표

- **Pros**: Redis 장애와 무관하다.
- **Cons**: 서비스별 DB 10개 중 어디에 락 표를 둘지 정해야 한다. 표 생성·마이그레이션이 추가된다.
- **Not chosen**: Redis 가 이미 모든 노드의 공용 저장소다.

### 2. Quartz 클러스터 모드

- **Pros**: 실패 재시도·놓친 회차 보정(misfire) 같은 기능이 많다.
- **Cons**: Quartz 전용 표 묶음과 설정이 필요하다. 기존 `@Scheduled` 코드를 Job 클래스로 다시 써야 한다.
- **Rejected**: 지금 필요한 것은 "한 노드만"뿐이다.

### 3. 한 노드에서만 스케줄러 켜기 (프로필·설정 플래그)

- **Pros**: 가장 단순하다.
- **Cons**: 그 노드가 죽거나 롤링 배포로 내려가면 모든 배치가 멈춘다. 두 대가 같은 jar·같은 설정을 쓰는 배포 구조와도 맞지 않는다.
- **Rejected**

### 4. 리더 선출 (Spring Integration Leader, ZooKeeper 등)

- **Pros**: 리더 노드 하나가 모든 작업을 맡는다.
- **Cons**: 리더 교체 처리와 추가 의존성이 필요하다. 작업 단위가 아니라 노드 단위라 한 노드에 부하가 몰린다.
- **Not chosen**

## Future Considerations

- `@Scheduled` 를 서비스 밖 패키지에도 둘 경우를 대비해 테스트 스캔 범위를 `io.pinkspider` 로 넓히기 ✅ 완료(2026-12-10 `e11c8ebc`)
- 실행 시간 지표(작업별 소요 시간)를 Micrometer 로 내고 `lockAtMostFor` 와 비교하는 경보 ❓ 미착수
- MSA 전환 시 서비스마다 자기 스케줄러와 락을 갖는다. 락 이름은 이미 클래스 단위라 그대로 옮길 수 있다

## References

- `service/src/main/java/io/pinkspider/global/config/ShedLockConfig.java`
- `service/src/test/java/io/pinkspider/leveluptogethermvp/global/config/SchedulerLockCoverageTest.java` · `ShedLockConfigTest.java`
- `service/build.gradle` — ShedLock 5.16.0 의존성
- `app/src/main/resources/config/application.yml` — `spring.task.scheduling.pool.size: 4`
- 커밋: `c503a0eb` (2026-04-28, ShedLock 도입·첫 5개 스케줄러·커버리지 테스트)
- CLAUDE.md "Scheduler & Distributed Lock (ShedLock)" — 스케줄러 표(주기·zone·비고)

## Related ADRs

- [ADR-001: Multi-Service Monolith Architecture](ADR-001-Multi-Service%20Monolith%20Architecture-20260130.md) — 단일 배포 단위를 여러 대로 띄우는 구조
- [ADR-008: KPI Read Model via Direct Read-Only SQL](ADR-008-KPI%20Read%20Model%20via%20Direct%20Read-Only%20SQL-20261023.md) — `KpiSnapshotScheduler`(ShedLock) 멱등 재계산
- [ADR-009: WebSocket Redis Pub/Sub Relay](ADR-009-WebSocket%20Redis%20PubSub%20Relay-20261012.md) — 같은 "멀티 인스턴스 + Redis" 문제의 실시간 경로 해법
