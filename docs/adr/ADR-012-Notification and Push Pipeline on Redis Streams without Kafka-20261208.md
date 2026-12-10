# ADR-012: Notification and Push Pipeline on Redis Streams without Kafka

**Date:** 2026-12-08 (사후 기록)
**Status:** Accepted (Implemented — 사후 기록, 결정은 2026-02-12 `8457bfe8` Kafka → Redis Streams 전환. 이후 QA-224·LUT-262·LUT-291·LUT-301·LUT-891·LUT-930~932·LUT-949 로 다듬음)
**Deciders:** Backend Team
**Branch:** 전환 커밋 `8457bfe8` (2026-02-12), 아이콘 숫자 정리 `c0860301` (LUT-891, 2026-12-02)

## Context

알림은 세 갈래로 전달된다.

- **인앱 알림 목록**: DB(`notification_db.notification`)에 저장한 행.
- **실시간 표시**: 웹 헤더 레드닷. WebSocket 으로 보낸다(ADR-009).
- **앱 푸시**: FCM 으로 보내는 기기 알림과 iOS 앱 아이콘 숫자.

알림을 만드는 곳은 서비스마다 흩어져 있다. 미션·길드·친구·피드·게이미피케이션·탑 등이 도메인 이벤트를 낸다. admin-service 도 1:1 문의 답변 푸시를 보낸다.

### 처음 구성 (2026-01)

푸시는 Kafka 토픽으로 보냈다(`KafkaAppPushProducer`·`KafkaAppPushConsumerConfig`). 그러나 실제로 쓰는 토픽은 `appPushTopic` 하나였다. 정의된 나머지 5개 토픽은 구현되지 않은 상태였다(`8457bfe8` 커밋 메시지).

### 요구사항

- 알림 저장이 먼저이고, 푸시는 저장을 막지 않는다.
- 푸시 발송(FCM 호출)이 요청 스레드와 도메인 트랜잭션을 늦추지 않는다.
- 서버가 2대(ALB 뒤)여도 같은 푸시가 한 번만 나간다.
- admin-service 처럼 다른 프로세스도 같은 경로로 푸시를 넣을 수 있다.
- 새 인프라를 늘리지 않는다. 운영 인원이 적고 AWS 비용을 줄여야 한다.

## Decision

**알림 저장과 실시간 표시는 DB + Redis Pub/Sub, 앱 푸시는 Redis Stream 하나(`stream:app-push`)로 보낸다. Kafka 는 쓰지 않는다.** 2026-02-12 `8457bfe8` 에서 Kafka 의존성과 설정을 지우고 Redis Streams 로 바꿨다. 커밋 메시지의 이유는 "AWS 배포 비용 절감"이다.

```
 도메인 서비스 (DB 커밋)
   └▶ ApplicationEvent ──AFTER_COMMIT + @Async──▶ NotificationEventListener (34개 핸들러)
                                                    └▶ NotificationService
                                                        ① 카테고리 토글 off → 끝 (저장 안 함)
                                                        ② 수신자 locale 로 제목·본문 현지화 → notification 행 저장
                                                        ③ NotificationRealtimePublisher → Redis Pub/Sub notification:realtime (ADR-009)
                                                        ④ 푸시 켬 + 방해금지 아님 → 커밋 뒤 XADD stream:app-push
 admin-service InquiryReplyPushPublisher ─────────────────────────────▶ XADD stream:app-push
                                                                            │
                         consumer group app-push-group (서버마다 consumer-{hostname})
                                                                            ▼
                                     AppPushMessageConsumer → FcmPushService → FCM (토픽 / 여러 유저 / 한 유저)
```

### 단계별 규칙

| 단계 | 규칙 | 근거 |
|---|---|---|
| 수신 | `NotificationEventListener` 의 핸들러 34개는 모두 `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` 다. 도메인 트랜잭션이 롤백되면 알림도 없다 | ADR-002 |
| 카테고리 토글 | `NotificationPreference.isCategoryEnabled` 가 false 면 저장도 푸시도 하지 않는다 | `NotificationService.createNotificationInternal` |
| 현지화 | 제목·본문은 **발송 시점**에 수신자 `preferredLocale` 로 만든다. 저장된 문장이 곧 푸시 문장이다 | `sendLocalizedNotification` |
| 중복 방지 | `NotificationType.requiresDeduplication` 타입만 (user, type, referenceId) 존재를 먼저 보고, insert 는 `NotificationCreator`(REQUIRES_NEW)에서 한다. DB 제약 위반은 건너뛴다 | LUT-539 `ac5edc8b` |
| 실시간 | 저장 뒤 `NotificationRealtimePublisher` 가 커밋 뒤에 Pub/Sub 로 보낸다 | ADR-009, QA-224 `9f699549` |
| 방해금지 | 유저 타임존(`resolveUserZone`) 기준 방해금지 시간이면 **푸시만** 뺀다. 행은 저장된다 | `isInQuietHours` |
| 푸시 적재 시점 | 활성 트랜잭션이 있으면 `afterCommit` 에 XADD 한다. 컨슈머는 다른 스레드라, 커밋 전에 적재하면 아이콘 숫자(미읽음 수)에서 새 알림이 빠지고 롤백된 알림의 푸시도 나갔다 | LUT-891 `c0860301` |
| `is_pushed` | 뜻은 "스트림 적재 성공"이다. FCM 실제 전달 여부가 아니다. 커밋에 실리도록 미리 마킹하고, 커밋 뒤 적재가 실패하면 `NotificationPushMarkReverter`(새 트랜잭션)가 되돌린다 | LUT-301 `d65ab726`, LUT-891 |
| 소비 | consumer group `app-push-group`, consumer 이름은 `consumer-{hostname}`(서버마다 다름). 2초 폴링, 30초 워치독이 죽은 구독을 다시 붙이고 대기 목록의 메시지를 다시 처리한다(`PushStreamRecovery`, LUT-932) | `RedisStreamConfig`, QA-224 |
| 재현지화 | 컨슈머는 **외부 발행 타입(`INQUIRY_REPLIED`)만** 수신자 locale 로 다시 만든다. 내부 발행분은 이미 완성된 문장이라, 다시 만들면 `{1}` 같은 템플릿 자리가 그대로 노출된다 | LUT-262 `d6b2ad4a` |
| 외부 발행 | admin-service `InquiryReplyPushPublisher` 가 같은 스트림에 넣는다. 컨슈머가 그 타입만 인앱 행도 저장한다(`saveInquiryRepliedInApp`) | QA-94 `fda8a225` |
| DM 억제 | 수신자가 그 DM 방을 보고 있으면 `GUILD_DM` 이벤트를 아예 내지 않는다(`DmPresenceService`, Redis TTL 60초) | LUT-263 `58565bc9` |

### 앱 아이콘 숫자 — 한 출처

- 푸시의 iOS `aps.badge` 는 **보내는 순간의 미읽음 수**(`NotificationRepository.countUnreadByUserId`)다. 웹 헤더가 읽는 summary `unread_count` 와 같은 쿼리다(LUT-891).
- 예전에는 디바이스 토큰 카운터를 푸시마다 +1 했다. 읽음·삭제·인앱 알림 없는 푸시에서 카운터가 미읽음 수와 어긋났다. 그래서 "다 읽었는데 아이콘 1" 이 남았다.
- 알림 행 없이 나가는 푸시(테스트 푸시 등)는 숫자를 올리지 않는다.
- 읽음·전체 읽음·미읽음 알림 삭제 뒤에는 `DeviceTokenService.syncBadgeCount` 가 숫자를 다시 맞춘다. 이 경로는 스트림을 거치지 않는다.
  - 트랜잭션 커밋 뒤 다른 스레드에서 `FcmPushService.sendBadgeUpdate` 를 부른다(`AfterCommitBadgePusher`, LUT-949). 숫자는 보내는 순간 다시 센다.
  - 예전에는 트랜잭션 안에서 FCM 을 동기로 불렀다. 그래서 알림 삭제·읽음 응답이 FCM 호출만큼 늦었다. 알림 화면에서 응답을 기다리다 X 를 다시 눌러 같은 알림 삭제가 두 번 나갔다.
- 다시 맞추는 푸시는 `content-available` 없는 badge-only 푸시다. background 푸시는 APNs 가 미루거나 버릴 수 있기 때문이다(LUT-291 `cfb89125`).
- `POST /api/v1/device-tokens/badge/reset` 은 구앱 호환 때문에 경로 이름을 유지한다. 실제로는 0 이 아니라 미읽음 수로 맞추고, `DeferredBadgeUpdater` 가 응답 뒤 `notification.badge.reset-push-delay-ms`(기본 3000ms)에 보낸다(ADR-014).
- `device_token.badge_count` 는 같은 값을 적어 두는 기록이다. 응답 호환(`DeviceTokenResponse.badge_count`)용이고 아무도 읽지 않는다.

### ADR-002 와의 관계

ADR-002 는 서비스 간 통신을 Spring Events 로 정하고 "MSA 전환 시 Kafka 도입 예정"이라고 적었다. 이 ADR 은 **푸시 경로**에 대해 그 문장을 갱신한다. 푸시는 2026-02-12 부터 Kafka 가 아니라 Redis Stream 이다. 도메인 이벤트(Spring Events)는 그대로다.

## Consequences

### Positive

- **인프라를 늘리지 않는다.** 캐시·ShedLock·Pub/Sub 에 이미 쓰던 Redis 하나로 끝난다. Kafka 브로커 운영이 사라졌다.
- **서버 수와 무관하게 한 번 처리된다.** consumer group 이 메시지를 서버 하나에만 준다.
- **다른 프로세스도 넣을 수 있다.** admin-service 가 같은 스트림 키에 XADD 하면 된다.
- **저장과 푸시가 분리된다.** FCM 이 느리거나 실패해도 알림 저장·요청 응답은 영향이 없다.
- **아이콘 숫자가 한 출처다.** 웹 헤더·앱 아이콘·푸시 badge 가 같은 쿼리를 본다.

### Negative

- **소비 단계 확인 방식 — LUT-932 로 바꿨다.** 예전엔 `receiveAutoAck`(XREADGROUP NOACK)라 받는 순간 확인돼, 처리 중 예외·서버 재시작·배포 때 그 푸시를 잃었다(`8457bfe8` 커밋 메시지의 "Kafka와 동일한 안정성"과 달랐다). 지금은 `receive` 로 받아 소비자가 처리 뒤에 XACK 한다. 일시 실패(예외)는 확인하지 않고 대기 목록(PEL)에 남기고, 30초 워치독의 `PushStreamRecovery` 가 60초 넘게 대기한 메시지를 XCLAIM(MIN-IDLE — 두 서버가 같은 메시지를 동시에 가져가지 않는다)으로 가져와 다시 처리한다. 3번 받아도 처리하지 못하면 포기하고 확인한다(error 로그 + `exhausted` 지표). 적재 뒤 10분이 지난 메시지는 보내지 않고 확인한다(늦은 푸시 방지, QA-224). 형식 오류·대상 없음은 바로 확인한다. 다시 처리할 때는 외부 발행 타입(INQUIRY_REPLIED)의 in-app 저장을 다시 하지 않는다(같은 알림 행이 두 번 생기지 않게). 그래서 이제 **최소 한 번(at-least-once)** 이다 — FCM 전송 뒤·확인 전에 서버가 죽으면 같은 푸시가 한 번 더 갈 수 있다. FCM 전송 실패(토큰별)는 여전히 다시 보내지 않는다(Firebase SDK 가 503 만 4번 재시도, 나머지는 `lut_push_fcm_failed_total{code}` 로 본다).
- **스트림 길이 — LUT-930 으로 해결.** 예전엔 product `AppPushMessageProducer` 와 admin `InquiryReplyPushPublisher` 모두 길이 제한 없이 XADD 했고 `XTRIM` 도 없어, 소비한 기록이 스트림에 계속 쌓였다(운영 푸시 적재 2026-08~12-08 최소 9,918건). 지금은 두 생산자가 넣을 때마다 `MINID ~ (지금 − 24시간)` 으로 오래된 기록을 함께 자른다. 개수(`MAXLEN`)가 아니라 시간으로 자르는 이유: 개수 상한은 가장 큰 묶음(전체 대상 어드민 푸시 = 활성 유저 수)보다 커야 해서 유저가 늘 때마다 다시 정해야 하고, 24시간 지난 푸시는 보내도 의미가 없다. `MINID` 는 Redis 6.2 부터다(운영 6.2.20·dev 7.0.15, 2026-12-08 확인). 근사(~) 자르기라 내부 노드 단위(기본 100개)로 지운다.
- **Redis 가 단일 장애점이다.** Redis 가 멈추면 적재가 실패하고 `is_pushed` 가 되돌려진다. 실시간 표시도 멈춘다(ADR-009). 알림 행은 DB 에 남는다.
- **순서 보장이 없다.** 메시지가 서버 두 대의 컨슈머로 나뉘므로, 같은 유저의 두 푸시가 보낸 순서와 다르게 도착할 수 있다.
- **푸시 문장은 발송 시점 언어다.** 유저가 나중에 언어를 바꿔도 이미 쌓인 알림 문장은 그대로다.

### Risks & Mitigations

| Risk | Mitigation |
|---|---|
| 트랜잭션 안에서 바로 적재해 아이콘 숫자가 어긋남 | 커밋 뒤 적재(`enqueuePush`). app `NotificationPushBadgeIntegrationTest` 가 막는다 |
| 커밋 뒤 적재 실패로 `is_pushed` 가 거짓이 됨 | `NotificationPushMarkReverter`(REQUIRES_NEW)가 되돌린다. 되돌리기 실패는 error 로그 |
| 구독이 조용히 죽어 푸시가 밀렸다가 한꺼번에 나감 | 30초 워치독 재구독 + 폴링 오류 warn 로그 (QA-224) |
| 서버 두 대의 consumer 이름이 겹침 | 호스트명 기반 이름 `consumer-{hostname}` (QA-224) |
| 내부 발행 푸시를 컨슈머가 다시 현지화해 `{1}` 노출 | 재현지화 대상은 `EXTERNALLY_PUBLISHED_TYPES` 만 (LUT-262) |
| 중복 이벤트로 같은 알림이 두 번 생김 | `requiresDeduplication` 타입은 존재 조회 + DB 제약, insert 는 REQUIRES_NEW (LUT-539) |
| 처리량·실패율을 몰라 유실·재시도 필요성을 판단할 수 없음 | LUT-931 지표(`/showmethemoney/prometheus`): `lut_push_stream_published_total{result}`·`lut_push_consumed_total{result=sent\|skipped\|failed\|retry\|stale\|exhausted}`(뒤 셋은 LUT-932)·`lut_push_fcm_sent_total`·`lut_push_fcm_failed_total{code}`(FCM `MessagingErrorCode` 이름, 모르면 `UNKNOWN`) 카운터 + `lut_push_stream_length`(XLEN)·`lut_push_stream_pending`(XPENDING) 게이지(30초 캐시, 실패 NaN). 배지만 맞추는 silent push 는 세지 않는다 |

## Alternatives Considered

> 아래 비교는 당시 티켓·커밋에 남아 있지 않아 이 ADR 을 쓰며 정리한 것이다 ❓. 확인된 사실은 "Kafka 를 썼고 2026-02-12 비용 때문에 지웠다" 하나다.

### 1. Kafka 유지

- **Pros**: 소비 실패 재처리, 파티션 단위 순서, 긴 보관
- **Cons**: 브로커 운영·비용. 실제 쓰는 토픽이 1개였다
- **Rejected**: 2026-02-12 `8457bfe8` 에서 제거

### 2. AWS SQS / SNS

- **Pros**: 관리형, 재시도·DLQ 기본 제공
- **Cons**: 새 AWS 서비스·IAM·로컬 개발 환경이 늘어난다. dev 서버는 AWS 밖(온프레미스)이다
- **Not chosen**: 이미 있는 Redis 로 충분하다고 봤다 ❓

### 3. 리스너에서 FCM 동기 호출

- **Pros**: 큐가 없어 가장 단순하다
- **Cons**: 리스너 스레드가 FCM 지연에 묶인다. admin-service 는 같은 경로를 쓸 수 없다
- **Not chosen**

### 4. DB 폴링 큐 (Outbox)

- **Pros**: 트랜잭션과 함께 저장되어 유실이 없다. 재시도가 쉽다
- **Cons**: 폴링 지연, 폴링 스케줄러와 분산 락이 필요하다
- **Not chosen**: ADR-002 도 같은 이유로 Outbox 를 미뤘다

## Future Considerations

- ~~실패 재처리: 수동 ACK + `XPENDING`/`XCLAIM`~~ — LUT-932 에서 했다. FCM 오류 코드별 재전송은 지표(LUT-931)를 보고 정한다.
- ~~XADD 에 길이 제한을 붙인다~~ — LUT-930 에서 `MINID ~ 24시간` 으로 했다.
- MSA 전환 때 다시 메시지 브로커를 검토한다(ADR-002·ADR-006).

## References

- `service/notification-service/.../notificationservice/event/listener/NotificationEventListener.java`
- `service/notification-service/.../notificationservice/application/` — `NotificationService`(`enqueuePush`·`createNotificationInternal`), `NotificationCreator`, `NotificationPushMarkReverter`, `FcmPushService`, `DeviceTokenService`, `DeferredBadgeUpdater`
- `service/notification-service/.../notificationservice/messaging/` — `AppPushStream`, `config/RedisStreamConfig`, `config/PushStreamMetrics`, `consumer/AppPushMessageConsumer`, `consumer/PushStreamRecovery`
- `service/notification-service/.../notificationservice/application/AfterCommitBadgePusher.java`
- `service/src/main/java/io/pinkspider/global/messaging/producer/AppPushMessageProducer.java` · `service/src/main/java/io/pinkspider/global/messaging/PushMetrics.java`
- admin-service `service/src/main/java/io/pinkspider/adminservice/admin/messaging/InquiryReplyPushPublisher.java`
- 커밋: `8457bfe8` (Kafka → Redis Streams, 2026-02-12) · `9f699549` (QA-224, 2026-07-10) · `d6b2ad4a` (LUT-262, 2026-07-24) · `cfb89125` (LUT-291, 2026-07-28) · `d65ab726` (LUT-301, 2026-07-31) · `ac5edc8b` (LUT-539, 2026-10-13) · `c0860301` (LUT-891, 2026-12-02) · `7b61312b` (LUT-930, 2026-12-08) · `7f161a19` (LUT-931, 2026-12-08) · `10da8efa` (LUT-932, 2026-12-08) · `412fba0d` (LUT-949, 2026-12-10)
- CLAUDE.md "알림/푸시 파이프라인 (Kafka 미사용)"

## Related ADRs

- [ADR-002: Event-Driven Cross-Service Communication](ADR-002-Event-Driven%20Cross-Service%20Communication-20260130.md) — 도메인 이벤트 → 알림. 이 ADR 이 푸시 경로의 "Kafka 예정" 을 갱신
- [ADR-009: WebSocket Redis Pub/Sub Relay](ADR-009-WebSocket%20Redis%20PubSub%20Relay-20261012.md) — 실시간 표시 채널 `notification:realtime`
- [ADR-014: Backward Compatible API and Deploy Order for App Store Releases](ADR-014-Backward%20Compatible%20API%20and%20Deploy%20Order%20for%20App%20Store%20Releases-20261208.md) — `badge/reset` 경로 유지
