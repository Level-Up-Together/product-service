# ADR-011: User Content Translation On Demand with Layered Cache

**Date:** 2026-12-08 (사후 기록)
**Status:** Accepted (Implemented — 사후 기록, 결정은 LUT-892~895·918 2026-12)
**Deciders:** Backend Team
**Branch:** 처음 도입 2026-01-05(`a24fbd63`) · 원문 언어·대상 확대·기기 언어 `epic/v1.2.0`(LUT-892~895, 2026-12-02) · 중국어 간체(LUT-918, 2026-12-06)

## Context

유저가 쓴 글(피드·댓글·길드 글·길드·미션·채팅)은 쓴 사람의 언어 그대로 저장된다.
서비스는 여러 나라 사용자가 같은 피드·길드를 본다.
그래서 읽는 사람의 언어로 글을 번역해 보여 줘야 한다.

### 도입 경위

| 티켓 | 날짜 | 내용 |
|---|---|---|
| (티켓 없음) `a24fbd63` | 2026-01-05 | `TranslationService` 도입 — 피드·길드 게시판을 Google Translation API 로 번역, Redis → DB → Google 캐시 |
| LUT-892 `55ff89e3` | 2026-12-02 | 원문 언어 판정(`source_locale`)·같은 언어 건너뛰기, 캐시 키 `translation:v2:` |
| LUT-893 `685025d5` | 2026-12-02 | 번역 대상 기준을 "본문 10자 이상"에서 "글자 2개 이상"으로 |
| LUT-894 `dc5b8275` | 2026-12-02 | 번역 대상을 길드·미션·채팅으로 확대, 채팅 묶음 번역 API |
| LUT-895 `b40962f2` | 2026-12-02 | 기기·브라우저 언어 `X-Content-Language` 로 번역 언어를 화면 언어와 분리 |
| LUT-914·915 | 2026-12-06 | 캘린더·나의 미션의 미션 이름·길드 이름 번역(제목만) |
| LUT-918 `a47f4e06` | 2026-12-06 | 중국어 간체 `zh` 를 5번째 화면 언어로 — 번역 대상 코드는 `zh-CN` |

### 풀어야 했던 문제

1. **비용**: Google 번역은 글자 수로 과금한다. 같은 글을 같은 언어로 두 번 번역하면 돈을 두 번 낸다.
2. **불필요한 번역**: 한국어 글을 한국어 독자에게 보여 줄 때도 Google 을 불렀다. 원문 언어를 몰랐기 때문이다(LUT-892 이전).
3. **번역되지 않는 짧은 글**: "본문 10자 이상" 기준 때문에 dev 피드 댓글의 85%·피드의 72%가 번역되지 않았다(LUT-893 티켓 측정).
4. **화면 언어 밖 사용자**: 화면 문구는 ko·en·ja·ar(LUT-918 부터 zh 포함) 뿐이다. 스페인어 사용자는 화면이 영어라, 글도 영어로 번역됐다.
5. **채팅**: 채팅은 메시지 수가 많고 실시간이다. 보낼 때 번역하면 전송이 Google 호출만큼 늦어진다.
6. **개인정보**: 채팅·DM 내용이 외부(Google)로 나간다. 개인정보 처리방침의 위탁 항목 확인이 필요하다.

## Decision

**글은 읽힐 때 번역한다(on-demand).** 저장할 때 미리 번역하지 않는다.
번역 결과는 3단계 캐시에 남겨 같은 (글, 필드, 대상 언어)를 다시 번역하지 않는다.

### 1. 3단계 캐시 (`global/translation/TranslationService`)

```
요청 → Redis (7일) ──miss──▶ DB content_translation ──miss──▶ Google Translation API
        hit ◀── 원문 해시 같음          hit ◀── 원문 해시 같음          결과를 DB·Redis 에 저장
```

- **Redis**: 키 `translation:v2:{contentType}:{contentId}:{fieldName}:{targetLocale}`, TTL 7일(`REDIS_CACHE_TTL`).
  값은 `원문해시|원문언어|번역문` 이다.
- **원문 해시**: 글이 고쳐지면 해시가 달라져 캐시 미스가 된다.
  옛 키 `translation:` 은 번역문만 담아, 글을 고쳐도 7일간 옛 번역을 돌려줬다. 새 코드는 옛 키를 읽지 않고 TTL 로 사라지게 둔다.
- **DB**: meta_db `content_translation` 은 (글, 필드, 대상 언어)당 1행이다(유니크 `uk_content_translation_target`, Flyway meta `V1_2_0_001`).
- **`ContentType` enum 은 추가만 한다.** 이름이 캐시 키에 들어가므로, 이름을 바꾸면 쌓인 캐시를 못 찾는다.
  값(2026-12-10 기준 14개): `FEED`·`FEED_COMMENT`·`GUILD_POST`·`GUILD_COMMENT`·`GUILD`·`MISSION`·`GUILD_CHAT`·`DM`·`TOWER_CHAT`·`FRIEND_REQUEST`·`GIFT_MESSAGE`·`GUILD_INVITATION`·`USER_BIO`·`TOWER_NPC_ENTRY`.
  뒤 5개는 v1.2.1 의 짧은 사용자 메시지 번역(LUT-937~940·944)에서 더했다.
- 켜기 스위치는 `google.translation.enabled`(기본 false)다.
- 원문을 지우거나 고치면 번역문(DB 행·Redis 키)도 지운다(LUT-947, 2026-12-09 — 이 ADR 작성 뒤 추가).
  원문 트랜잭션 커밋 뒤 `TranslationInvalidatedEvent` → `TranslationInvalidationListener` 가 바로 지운다.
  지운 ID 를 모르는 경로는 `TranslationOrphanCleanupService`(매일 04:30 KST, ShedLock)가 맡는다. 원문을 가진 서비스의 `TranslationOriginLookup` 구현 9개(탑 채팅 밖 모든 `ContentType`)가 "원문이 있는가"를 답한다.

### 2. 원문 언어는 라이브러리 없이 문자 종류로 판정한다 (`ContentLanguageDetector`)

- 한글 → `ko`, 가나가 한자+가나의 10% 이상 → `ja`, 아랍 문자 → `ar`.
- 페르시아어·우르두어 전용 글자가 섞이면 아랍어로 보지 않고 "모름"이다.
- 라틴 문자만·한자만·동률·글자 2개(`MIN_LETTERS`) 미만도 "모름"(null)이다.
- **라틴 문자를 `en` 으로 단정하지 않는다.** 스페인어 글을 영어로 잘못 보면 영어 독자에게 번역을 건너뛴다.
- 판정 값은 글 표의 `source_locale` 에 둔다. 엔티티 `@PrePersist`·`@PreUpdate` 가 저장·수정 때 채운다(피드·피드 댓글·길드 글·길드 댓글·길드·미션).
- 채팅은 표에 저장하지 않고 요청 때 같은 함수로 판정한다. 큰 채팅 표에 컬럼·백필을 더하지 않기 위해서다.
- "모름"이면 Google 이 돌려준 감지값을 `content_translation.source_locale` 에 저장해 다음 판단에 쓴다.

### 3. 같은 언어는 건너뛴다

- 원문 언어와 읽는 사람 언어가 같으면 캐시도 Google 도 보지 않고 "번역 안 됨"으로 둔다.
- 비교는 주 언어로 한다(`ko-KR` → `ko`, `ContentLanguageDetector.isSameLanguage`). 그래서 `zh-CN` 글을 `zh-TW` 독자에게는 번역하지 않는다.
- Google 이 읽는 사람 언어로 감지해도 "번역 안 됨"으로 둔다.

### 4. 번역 대상은 "글자 2개 이상"이다 (LUT-893)

- 글자 = 유니코드 letter(코드포인트 기준)다. 이모지·숫자·기호만 있는 글은 번역하지 않는다.
- 제목이 있는 글은 제목 또는 본문 하나라도 기준을 넘으면 번역한다.

### 5. 채팅은 볼 때 묶어서 번역한다 (LUT-894)

- 실시간 전송 경로(WebSocket·Redis 릴레이·`TowerChatService.send`)는 바꾸지 않는다.
- 웹이 화면에 보이는 메시지만 모아 `POST /api/v1/translations`(`BffMessageTranslationService`)로 부른다. 한 번에 최대 50개다.
- 메시지 조회·권한 확인은 종류별 `MessageTranslationSource` 구현이 맡는다. 묶음 API 가 다른 서비스 저장소를 직접 보지 않게 하기 위해서다.
- **탑 채팅은 금칙어를 가린 문장을 번역한다.** 원문 로그를 번역하면 가린 욕설이 번역문으로 새어 나간다.
- 탑 메시지 ID 는 UUID 문자열이다. 캐시 `content_id`(BIGINT)에는 ID 의 SHA-256 앞 8바이트(양수 63비트)를 쓴다(`TowerChatTranslationSource.cacheIdOf`).
- **운영 스위치 `app.translation.messages.enabled`**: 이 레포 `application-prod.yml` 에서 false 다. 개인정보 처리방침의 번역 위탁 항목을 확인하기 전까지 운영에서는 끄기로 했다. 꺼져 있어도 권한 확인은 하고 모든 항목을 "번역 안 됨"으로 돌려준다. **2026-12-22 운영에서 켰다** — config-repository `product-service-prod.yml` 의 `true` 가 이 레포 값을 덮는다(운영에서 채팅 번역이 안 된다는 신고 LUT-1004 의 원인이 이 스위치였다).

### 6. 화면 언어와 번역 언어를 나눈다 (LUT-895)

- 화면 문구·오류 메시지는 `Accept-Language` 를 따른다.
- 웹·앱은 기기·브라우저 언어가 기본 언어 밖일 때만 `X-Content-Language` 를 붙인다. 서버는 **사용자 글 번역 대상만** 그 언어로 바꾼다.
- 대상 언어는 한 함수가 정한다: `ContentLocaleContextHolder.targetLocale(acceptLanguage)`. 번역하는 모든 곳이 이 함수를 쓴다.
- 헤더 정규화는 `ContentLocaleResolver.normalize` 다. Google 지원 목록 `GOOGLE_LANGUAGES` 는 정적 목록이다. 목록 밖이면 무효로 보고 `Accept-Language` 로 돌아간다.
- 값은 요청 스레드의 `ThreadLocal` 에 묶인다. 조회를 실행기로 나누는 BFF(`BffHomeService`·`BffGuildService`·`BffMissionService`)는 실행기를 `ContentLocaleContextHolder.propagating(...)` 으로 감싼다.

### 7. 중국어 간체 화면은 `zh-CN` 으로 번역한다 (LUT-918)

- 화면 언어 코드는 `zh` 하나이고 간체다. `zh` 는 Google 목록에 없다.
- `ContentLocaleResolver.translationTarget` 이 `zh` 를 `zh-CN` 으로 바꾼다. 헤더로 온 간체 독자와 번역 캐시를 함께 쓴다.
- 번역 대상에 화면 언어 코드를 직접 넘기지 않는다. `isTranslatable("zh")` 는 false 라 오류 없이 "번역 안 됨"이 된다.

## Consequences

### Positive

- **읽히는 글만 비용이 든다.** 아무도 안 읽는 글·언어는 번역하지 않는다.
- **같은 번역은 한 번만 낸다.** Redis·DB 캐시가 (글, 필드, 대상 언어)를 기억한다.
- **같은 언어 글은 Google 을 부르지 않는다.** 원문 언어를 저장 때 판정하기 때문이다.
- **의존성이 없다.** 원문 언어 판정은 순수 함수라 테스트가 쉽고 결과가 늘 같다.
- **채팅 전송 속도가 그대로다.** 번역은 보는 쪽이 따로 요청한다.
- **화면 밖 언어 사용자도 자기 언어로 글을 읽는다.** 화면 언어를 직접 고른 사람의 선택은 지킨다.
- 비용 추정(LUT-895 티켓): 대상 언어가 10개여도 월 약 32만 자로, Google 무료 한도(월 50만 자) 안이다.

### Negative

- **첫 조회가 느리다.** 캐시 미스면 그 요청이 Google 호출을 기다린다.
- **언어가 늘면 캐시 미스가 는다.** 캐시는 (글 × 대상 언어)마다 따로다.
- **기존 글은 백필이 필요하다.** `source_locale` 은 배포 뒤 내부 API 로 한 번 채운다(`/api/internal/{feeds,guilds,missions}/source-locale/backfill`).
- **캐시 키 형식을 바꾸면 버전이 필요하다.** 롤링 배포 중 옛 서버와 새 서버가 같은 Redis 를 쓴다. `translation:` → `translation:v2:` 가 그 예다.
- **조용한 회귀가 생기기 쉽다.** 실수해도 오류 없이 "다른 언어로 번역"되거나 "번역 안 됨"이 된다.

### Risks & Mitigations

| Risk | Mitigation |
|---|---|
| 다른 스레드에서 번역하는데 실행기를 안 감쌈 → `Accept-Language` 로 번역 | 새 실행기는 `ContentLocaleContextHolder.propagating` 으로 감싼다(CLAUDE.md 규칙) |
| 화면 언어 코드(`zh`)를 번역 대상으로 넘김 → "번역 안 됨" | 대상 언어는 `targetLocale`·`translationTarget` 으로만 정한다 |
| `ContentType` 이름 변경 → 캐시 전부 미스 | enum 은 추가만 한다 |
| 금칙어가 번역문으로 샘 | 탑 채팅은 가린 문장(이력·브로드캐스트와 같은 값)을 번역한다 |
| 채팅 내용 외부 전송 | 운영 스위치 `app.translation.messages.enabled` 로 끌 수 있다. 이 레포의 운영 기본값은 false 이고, 2026-12-22 에 config-repository 에서 켰다 |
| Google 이 목록 안 언어에 400 | 그 요청은 "번역 안 됨"으로 두고 error 로그 |
| 탑 메시지 캐시 ID 충돌 | 캐시는 원문 해시가 같을 때만 쓰인다 — 다른 글 번역이 나가지 않고 한 번 빗나갈 뿐이다 |

## Alternatives Considered

> 아래 비교는 이 ADR 을 쓰는 시점(2026-12-08)에 정리했다. 일부 이유는 코드 주석·CLAUDE.md 에 남은 것이고, 나머지는 당시 티켓 기록을 확인하지 않았다 ❓

### 1. 저장할 때 모든 언어로 미리 번역

- **Pros**: 조회가 늘 빠르다
- **Cons**: 안 읽히는 글·언어도 과금된다. 대상 언어(LUT-895 의 기기 언어 포함)를 미리 알 수 없다. 글을 쓸 때 응답이 느려진다
- **Rejected**

### 2. 언어 감지 라이브러리 (lingua 등)

- **Pros**: 라틴 문자 언어까지 구분할 수 있다
- **Cons**: 의존성·메모리가 늘고, 짧은 글은 오판이 많다 ❓. 오판은 "번역 건너뛰기"로 이어진다
- **Not chosen**: 확실한 문자 종류만 판정하고, 나머지는 Google 감지값을 저장해 쓴다

### 3. Google 감지만 사용

- **Cons**: 한국어 독자가 한국어 글을 볼 때마다 Google 을 부른다(LUT-892 이전 문제)
- **Rejected**

### 4. 클라이언트 번역 (브라우저 자동 번역)

- **Cons**: 앱 웹뷰에서는 쓸 수 없고, 화면 문구까지 뒤섞인다 ❓. 서버 캐시를 공유하지 못한다
- **Rejected**

### 5. 다른 번역 API

- **Not chosen**: 이미 Google Translation(Feign `GoogleTranslationFeignClient`)으로 붙어 있었다. 바꿀 이유를 검토한 기록은 없다 ❓

### 6. `Accept-Language` 하나로 화면·번역 겸용

- **Cons**: 화면 문구가 없는 언어(스페인어 등) 사용자는 글도 영어로 번역된다
- **Rejected** (LUT-895)

## Future Considerations

- 자동 번역 설정(`user_ui_preference.auto_translate`, LUT-893)을 끈 유저에게 서버가 번역을 생략하는 일은 아직 없다. 지금은 화면의 기본 표시만 바꾼다
- `GOOGLE_LANGUAGES` 는 2022년 목록 기준이다. 2024년 추가 언어는 넣지 않았다
- MSA 전환 시 번역은 공용 서비스로 분리할 수 있다(지금은 `global/translation`)

## References

- `service/src/main/java/io/pinkspider/global/translation/` — `TranslationService`, `ContentLanguageDetector`, `ContentLocaleResolver`, `ContentLocaleContextHolder`, `enums/ContentType`, `message/MessageTranslationSource`
- `service/bff-service/.../bffservice/application/BffMessageTranslationService.java` · `service/tower-service/.../towerservice/application/chat/TowerChatTranslationSource.java`
- Flyway meta `V1_2_0_001__lut892_content_translation_source_locale.sql`
- `app/src/main/resources/config/application-prod.yml` — `app.translation.messages.enabled: false`
- 커밋: `a24fbd63`(2026-01-05) · `55ff89e3`(LUT-892) · `685025d5`(LUT-893) · `dc5b8275`(LUT-894) · `b40962f2`(LUT-895) · `a0f166fd`(LUT-914) · `dcad0f56`(LUT-915) · `a47f4e06`(LUT-918) · `a17ae798`(LUT-947)
- CLAUDE.md "콘텐츠 번역 (Google Translation API)" 절 · `docs/INTERNAL_API.md`(원문 언어 백필)

## Related ADRs

- [ADR-001: Multi-Service Monolith Architecture](ADR-001-Multi-Service%20Monolith%20Architecture-20260130.md) — 번역 캐시는 meta_db
- [ADR-004: BFF (Backend for Frontend) API Aggregation Strategy](ADR-004-BFF%20%28Backend%20for%20Frontend%29%20API%20Aggregation%20Strategy-20260130.md) — BFF 병렬 조회와 실행기 전파
