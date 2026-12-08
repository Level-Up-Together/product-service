# ADR-014: Backward Compatible API and Deploy Order for App Store Releases

**Date:** 2026-12-08 (사후 기록)
**Status:** Accepted (Implemented — 사후 기록, 규칙은 2026-10-19 `34bcd885` 로 CLAUDE.md 에 들어감. 그 전부터 티켓마다 지켜 온 관행을 정리한 것)
**Deciders:** Backend Team
**Scope:** product-service · admin-service · level-up-together-platform · 웹 · 어드민 웹 · RN 앱 (전 레포 공통)

## Context

### 클라이언트 구성

- **웹**(Next.js)은 배포하면 바로 모든 사용자에게 바뀐다.
- **RN 앱**은 웹을 웹뷰로 띄우는 껍데기다. 화면은 웹 배포로 바로 바뀐다.
- 그러나 **네이티브가 직접 부르는 API** 는 설치된 앱 버전에 묶인다. 예: 푸시 토큰 등록(`/api/v1/device-tokens`), 앱 아이콘 숫자 맞추기(`badge/reset`), 인앱결제 영수증 검증(`/api/v1/diamond-bundles/{id}/purchase`), 구독 검증, 토큰 재발급, 홈 화면 위젯 요약(`/api/v1/widget/summary`). 웹 ↔ 앱 브릿지 메시지도 앱 버전에 묶인다.

### 앱은 되돌릴 수 없다

- 앱은 스토어 심사와 단계적 배포를 거친다. 새 버전이 모두에게 퍼지는 데 몇 주가 걸린다.
- 업데이트하지 않는 사용자도 남는다. **구앱과 새 백엔드가 몇 주 동안 함께 돈다.**
- 심사에 올라간 앱이 아직 없는 API 를 부르면 심사가 실패하거나 출시 뒤 기능이 깨진다. 앱은 즉시 롤백할 수 없다.

### 백엔드도 잠깐 섞인다

- 운영 product 는 ALB 뒤 EC2 2대에 롤링 배포한다. 배포 중 몇 분은 옛 코드와 새 코드가 함께 응답한다.
- 같은 이유로 옛 코드와 새 DB 스키마도 함께 돈다(ADR-007).

## Decision

**배포 순서를 고정하고, 백엔드 API 는 항상 하위호환을 유지한다.** 새 앱이 올라가도, 업데이트하지 않은 구앱이 남아 있어도 문제가 없어야 한다.

### 1. 배포 순서

| 순서 | 대상 | 이유 |
|---|---|---|
| 1 | DB 스키마 | 서버가 뜨기 전에 맞아야 한다. LUT-595 이후 product·admin 스키마는 기동 때 Flyway 가 Hibernate `validate` 보다 먼저 적용한다(ADR-007). 큰 데이터 보정은 SQL 레포 런북에 시점을 적는다 |
| 2 | platform 라이브러리 | product·admin 빌드가 받아 간다. epic push = `X.Y.Z-SNAPSHOT`, 릴리스 = 정식 버전, 핫픽스 = `X.Y.Z.N`(LUT-699) |
| 3 | 백엔드 (product·admin) | 앱·웹이 쓸 API 가 먼저 운영에 있어야 한다 |
| 4 | 웹 | 새 응답 필드를 쓰는 화면은 백엔드 뒤에 나간다 |
| 5 | RN 앱 심사 제출 | 앱이 의존하는 API 가 운영에 나가 있는 것을 확인한 뒤 제출한다 |

### 2. 하위호환 규칙

| 대상 | 규칙 |
|---|---|
| 응답 필드 | **추가만** 한다. 삭제·이름 변경·의미 변경을 하지 않는다. 새 필드는 구앱이 무시해도 되게 둔다 |
| 응답 enum 값 | 추가만 한다. 추가할 때는 구앱·구웹 파서가 모르는 값을 받아도 죽지 않는지(폴백) 확인한다 |
| 요청 필드 | 구앱이 보내던 형식을 계속 받는다. 새 필드는 optional + 기본값이다. 필수로 바꾸는 것은 강제 업데이트가 끝난 뒤에만 한다 |
| 요청 헤더 | 새 헤더는 없으면 예전 동작이다 |
| 엔드포인트 | 제거·경로 변경을 하지 않는다. 대체 API 를 추가하고, 구 API 는 남겨 필요하면 새 로직으로 위임한다 |
| DB 컬럼 | 이름 변경·삭제는 "추가 → 코드 배포 → 다음 릴리스에 삭제" 순서로 한다(ADR-007) |
| 예외 | `/api/internal/**` 는 admin-service 와 같은 트레인으로 배포한다. 그래도 같은 릴리스에서 양쪽을 함께 바꾼다 |

변경 PR·티켓에는 "구앱 영향 없음" 근거를 적는다.

### 3. 호환을 깨야 할 때

1. 새 버전 API 를 **추가**한다.
2. 새 API 를 쓰는 앱을 출시한다.
3. 어드민에서 `app_version.min_version` 을 올려 구앱을 강제 업데이트한다.
4. 구앱이 사라진 뒤 구 API 를 지운다.

강제 업데이트 레버는 `min_version` 이다. `is_force_update` 를 켜지 않는다. admin-service `AppVersionService.checkVersion` 의 판정이 `isForceUpdate || 현재 버전 < minVersion` 이라서, `is_force_update=true` 면 **최신 앱 사용자까지 모두** 업데이트 화면에 막힌다. 앱이 묻는 경로는 `GET /api/public/app-versions/check` 다.

이 ADR 작성 시점에 3번 절차로 구 API 를 실제로 지운 사례는 확인하지 못했다.

## 실제 사례 (코드로 확인한 것)

| 티켓 | 변경 | 호환 처리 |
|---|---|---|
| LUT-548 (`349b489c`) | 홈 피드 카테고리 복수 필터 `categoryIds` 추가 | 구버전 앱용 단일 `categoryId` 를 남겼다. 복수가 있으면 복수 우선, 없으면 단일로 폴백(`ActivityFeedController`) |
| LUT-599 (`c3df9f06`) | 가입 유입 채널 기록 | 가입 완료 요청에 UTM·초대 코드 필드를 optional 로 추가(`CompleteSignupRequestDto`). 안 보내면 null 로 저장 |
| LUT-758 | 상점 가격을 고정가로 바꿈 | `price`·`effective_price`·`list_price` 세 필드를 지우지 않고 같은 값을 싣는다(`ShopItemResponse` 주석: "구 클라이언트 호환") |
| LUT-891 (`c0860301`) | 앱 아이콘 숫자 = 미읽음 수 | 구앱이 콜드 스타트에 부르는 `POST /api/v1/device-tokens/badge/reset` 경로를 남겼다. 이름과 달리 0 이 아니라 미읽음 수로 맞추고, 구앱이 응답 뒤 아이콘을 지우므로 3초 뒤 숫자를 다시 보낸다(`DeferredBadgeUpdater`). 쓰지 않게 된 `badge_count` 응답 필드도 같은 값으로 남겼다(`DeviceTokenResponse`) |
| LUT-895 | 기기 언어 번역 헤더 `X-Content-Language` | 새 클라이언트만 보낸다. 없거나 무효면 예전처럼 `Accept-Language` 로 번역한다 |
| LUT-897 (`48eefe9c`) | 댓글 좋아요 응답에 `is_liked` 추가 | 예전 필드 `liked` 를 지우지 않고 두 이름으로 같은 값을 보낸다(`FeedCommentLikeResponse`) |
| LUT-904 | 프로필 변경 이벤트에 국가 추가 | platform `UserProfileChangedEvent` 의 예전 4값 생성자를 `@Deprecated` 로 남겼다(라이브러리 호환) |
| LUT-918 | 다국어 DTO 에 중국어(zh) 추가 | platform `UserTitleDto` 등에 "LUT-918 이전 생성자" 를 남겼다. 구 어드민·구 앱 요청에서 zh 는 어디서나 선택 값이다 |

`badge/reset` 은 "의미 변경 금지" 규칙의 예외다. 경로를 지우면 구앱이 깨지므로, 경로는 지키고 서버 동작만 바꾸는 쪽을 골랐다.

## Consequences

### Positive

- **심사·출시 순서와 상관없이 안전하다.** 백엔드가 먼저 나가 있고, 구앱이 부르는 것은 계속 동작한다.
- **롤링 배포 중 섞여도 안전하다.** 옛 서버와 새 서버가 함께 응답해도 클라이언트가 깨지지 않는다.
- **되돌리기 쉽다.** 백엔드를 되돌려도 추가만 했으므로 새 클라이언트가 크게 깨지지 않는다.

### Negative

- **필드가 쌓인다.** `liked`/`is_liked`, 같은 값의 가격 필드 3개, 아무도 읽지 않는 `badge_count` 처럼 남는 값이 생긴다. 지우려면 `min_version` 상향 뒤 정리 티켓이 따로 필요하다.
- **테스트·문서 부담.** 두 이름 필드를 모두 REST Docs 에 문서화하고 테스트해야 한다. 구 형식 요청 테스트도 남겨야 한다.
- **이름과 동작이 어긋날 수 있다.** `badge/reset` 처럼 경로 이름과 실제 동작이 다른 API 가 생긴다. 주석과 CLAUDE.md 로 설명해야 한다.
- **배포가 순서대로라 느리다.** 앱 기능 하나도 백엔드 운영 배포 → 웹 → 앱 심사를 기다린다.

### Risks & Mitigations

| Risk | Mitigation |
|---|---|
| 새 공개 enum 값에 구앱 파서가 죽음 | 추가 전에 웹·앱 폴백을 확인한다(CLAUDE.md 규칙) |
| 커스텀 요청 헤더를 추가했는데 CORS 허용목록에 없어 브라우저만 실패 | `SecurityConfig` 허용목록 + `SecurityConfigCorsTest.ALLOWED_CLIENT_HEADERS` 에 함께 등록(LUT-587·895) |
| 앱 심사 제출이 백엔드 운영 배포보다 먼저 나감 | 릴리스 런북에서 "서버 운영 뒤 앱 제출" 순서를 지킨다 |
| `is_force_update` 를 켜서 전원이 막힘 | 레버는 `min_version` 만 쓴다(위 3절) |
| DTO 필드 이름을 바꾸다 구 필드가 사라짐 | Lombok·Jackson 이름 규칙을 주석으로 남긴다(`FeedCommentLikeResponse` 의 `@JsonProperty` 주의) |

## Alternatives Considered

> 아래 비교는 당시 기록이 없어 이 ADR 을 쓰며 정리한 것이다 ❓

### 1. 경로 버전(`/api/v2/...`)으로 한꺼번에 바꾸기

- **Pros**: 구버전과 새 버전이 분명히 나뉜다
- **Cons**: 엔드포인트가 통째로 두 벌이 된다. 지금 변경은 대부분 필드 추가라 이득이 작다
- **Not chosen**: 호환을 깨야 할 때만 새 API 를 추가한다(위 3절)

### 2. 강제 업데이트를 먼저 쓰기

- **Pros**: 구앱을 빨리 없앤다
- **Cons**: 업데이트를 강제하면 사용자가 떠날 수 있다. 스토어 단계적 배포 중에는 새 버전을 못 받는 사용자도 있다
- **Not chosen**: 강제 업데이트는 호환을 깨야 할 때의 마지막 단계다

### 3. 서버와 앱을 동시에 배포

- **Cons**: 앱 출시 시점은 심사가 정한다. 동시에 맞출 수 없다
- **Rejected**

## References

- CLAUDE.md "배포 순서 · API 하위호환 (앱 스토어 버전 정합) — 필수" (`34bcd885`, 2026-10-19), "브랜치 흐름"
- admin-service `admin/appversion/application/AppVersionService.java`(`checkVersion`), `api/AppVersionPublicController.java`
- `service/feed-service/.../api/ActivityFeedController.java`, `api/dto/FeedCommentLikeResponse.java`
- `service/notification-service/.../api/DeviceTokenController.java`, `application/DeferredBadgeUpdater.java`, `domain/dto/DeviceTokenResponse.java`
- `service/gamification-service/.../shop/domain/dto/ShopItemResponse.java`
- `service/user-service/.../oauth/domain/dto/request/CompleteSignupRequestDto.java`
- platform kernel `UserProfileChangedEvent`, `UserTitleDto`
- `docs/DB_MIGRATION.md`

## Related ADRs

- [ADR-007: Flyway Per-Database Migrations](ADR-007-Flyway%20Per-Database%20Migrations-20261023.md) — 스키마 적용 시점, 컬럼 변경 순서
- [ADR-012: Notification and Push Pipeline on Redis Streams without Kafka](ADR-012-Notification%20and%20Push%20Pipeline%20on%20Redis%20Streams%20without%20Kafka-20261208.md) — `badge/reset` 경로 유지와 아이콘 숫자
