# Internal API (Admin Backend ↔ MVP 연동)

`/api/internal/**` 경로는 `SecurityConfig`에서 `permitAll`이지만 **공유 시크릿 헤더 인증 + VPC 내부 접근**으로 보호. Admin Backend가 MVP의 도메인 데이터를 읽거나 액션을 실행할 때 사용.

> 2026-12-31 코드 기준 — `@RequestMapping("/api/internal…")` 컨트롤러 **66개 · 베이스 경로 65개**(중첩 경로 포함). `diamond-payments` 는 조회 컨트롤러와 환불 컨트롤러 둘이 같은 경로를 쓴다. chat·bff·notice·support 서비스에는 내부 API 컨트롤러가 없다.

## 인증 (LUT-244)

네트워크 격리(VPC)만으로는 dev(공인망 홈서버)가 무인증 노출되므로, 애플리케이션 계층에서 공유 시크릿 헤더를 검증한다.

- **product-service**: `InternalApiKeyFilter`가 `/api/internal/**` 요청의 `X-Internal-Api-Key` 헤더를 `app.security.internal-api.key`와 상수시간 비교(`MessageDigest.isEqual`). 불일치/누락 시 401 + `{"code":"000401","message":"Unauthorized internal API access","value":<요청 URI>}`.
  - `SecurityConfig`에서 `JwtAuthenticationFilter` **앞**에 등록 — JWT 해석 전에 선차단. 필터는 `@Profile("!test")`라 `test` 프로필(컨트롤러 슬라이스 테스트)에는 없다.
  - 경로 판정은 디스패처와 같은 정규화 경로(`UrlPathHelper` — 퍼센트 디코딩·`;param` 제거·중복 슬래시 축약)로 한다. 원시 URI 에 `%`·`;`·`..`·`\` 가 섞인 보호 접두사 요청은 해석과 무관하게 키를 요구한다(fail-closed, LUT-605).
- **admin-service**: `MvpFeignConfig.mvpInternalApiKeyInterceptor`가 모든 MVP 내부 Feign 호출에 `app.mvp.internal-api-key`를 헤더로 주입.
- **product-service → admin-service** (LUT-686, 2026-10-30): 반대 방향도 같은 키를 쓴다. admin 의 product 전용 경로(`/api/v1/inquiries/**`·`/api/internal/**`·신고 등록/`check`/`check-batch`)는 admin `ProductCallKeyFilter` 가 `X-Internal-Api-Key` 를 요구하고, product 는 `AdminInternalApiKeyInterceptor`(`AdminFeignConfig`·`ReportFeignConfig`·`AdminInternalFeignConfig` 가 등록)로 `app.security.internal-api.key` 를 보낸다. 키가 비면 생략(fail-open). 예전엔 admin 의 IP 목록(비면 전체 허용)에만 의존해 누구나 `X-User-Id` 만 바꿔 남의 문의를 읽고 쓸 수 있었다. 배포 순서 product → admin.
- **시크릿**: config-repository에 환경별 `{cipher}` 암호화 저장(dev/prod 각각 다른 값, product ↔ admin 동일 값이어야 매칭).
- **fail-open**: 키 미설정(공백)이면 검증/주입을 건너뛴다 → config 선배포 없이 무중단 롤아웃 가능. 배포 후 config에 키가 있으면 자동 활성화.
- **액추에이터 보호 (LUT-605)**: 같은 필터가 `management.endpoints.web.base-path`(`/showmethemoney`, config-repository `actuator/actuator-{env}.yml`) 하위도 지킨다. `/showmethemoney/health`(및 `/health/**`)만 공개, 나머지 엔드포인트와 base-path 자체는 키 필수. 키는 `X-Internal-Api-Key` 헤더 또는 **HTTP Basic 비밀번호**(사용자명 무관, Prometheus/Alloy 스크레이프 호환) 로 전달 — 플랫폼 `JwtAuthenticationFilter`는 `Bearer`만 해석해 충돌 없음. exposure 는 dev(2026-10-30)·prod(v1.1.4 운영 배포) 모두 `health,info,prometheus` 로 줄였다(LUT-672·675, config `product-service-{env}.yml`). 이 필터는 그중 `health` 밖을 지킨다. 예전엔 `permitAll` + exposure `*` 로 prod `/env`·`/beans`·`/prometheus` 가 공개돼 있었다(2026-10-24 확인).
- **`X-Admin-Id` 헤더**: 쓰기 이력에 어드민 ID 를 남기는 API 는 필수 헤더로 받는다 — `push-campaigns` `POST`, `title-grants` `POST`/`DELETE`, `item-grants` `POST`/`DELETE`, `shop-items/{itemId}/push-setting` `PUT`, `shop-items/{itemId}/push-messages` `POST`, `shop-gifts/restrictions` `POST`·`/{userId}/lift` `POST`(LUT-887). `diamond-payments/{purchaseId}/refund` `POST` 는 선택(서버 로그에만 남긴다).
- **운영 ALB 출발 IP 제한 (LUT-673, 2026-11-02)**: prod 공개 ALB 가 `/api/internal/*` 를 **Host 와 무관하게** 우리 EC2 EIP 2개(admin 은 lut-ec2-2)에서 온 요청만 호스트별 TG(api→product, admin-api→admin)로 보내고, 그 외 출발지는 고정 404 로 끊는다(infra `alb.tf` `product_internal_allow`·`admin_internal_allow` 규칙 7·8, `internal_block` 규칙 9 — 차단에 host 조건이 없어 Host 헤더를 바꿔도 못 비켜 간다). admin 쪽 내부 API(product→admin)도 같은 보호. 키 필터는 그대로 2중 방어. 운영자 수동 호출은 SSH 로 서버에 들어가 `https://localhost:8443` 으로(예: sql 레포 `kpi_rebuild_prod.sh`). 노트북에서 공개 도메인으로 부르면 404 가 정상. dev 는 ALB 가 없어 키 필터만.
- **DAU 집계 제외 (LUT-598)**: `WebMvcConfig`가 `/api/internal/**`를 `UserActivityInterceptor` 대상에서 뺀다 — 어드민 호출은 유저 활동이 아니다.

## 도메인별 베이스 경로

표기: 하위 경로는 베이스 경로 기준, `GET /` = 베이스 경로 자체. 목록 API 는 대부분 `page`(0)/`size`(20) 페이징. "Feign 전환(2026-02)" 은 admin-service 의 MVP 조회를 Feign 내부 API 로 옮기며 서비스별로 일괄 추가한 초기 커밋(P1~P7, 티켓 없음).

### user-service (user_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/users` | 유저 검색(`keyword`·`provider`·정렬)·조회·통계·상세 탭, 블랙리스트, 신고 처리, 즉시 탈퇴. `GET /` · `GET /{userId}` · `GET /email/{email}` · `GET /statistics` · `GET /{userId}/{detail,titles,achievements,guild}` · `DELETE /{userId}/profile-image?reason=` · `POST /{userId}/withdraw` · `POST`/`DELETE /{userId}/blacklist` · `GET /{userId}/blacklist/history` · `GET /blacklist`(유형·활성·기간 필터) · `POST /{userId}/suspend-from-report` · `POST /{userId}/warn-from-report` · `POST /batch`(유저 ID 목록 → 요약 맵) | Feign 전환(2026-02) · 신고 처리(2026-04) · LUT-584 · LUT-603 |
| `/api/internal/terms` | 약관·버전·동의 관리. 약관 `GET /`·`/search`·`/{id}`·`/code/{code}`·`/required`·`/types`·`/type/{type}` + `POST`/`PUT`/`DELETE` · 버전 `GET`/`POST /{termsId}/versions`, `GET /{termsId}/versions/latest`, `GET`/`PUT`/`DELETE /versions/{versionId}`, **`POST /versions/{versionId}/publish`** · 동의 `GET /agreements/user/{userId}[/terms/{termsId}]`, `/agreements/version/{termVersionId}/count`, `/agreements/terms/{termsId}/count`, `/agreements/search`, `/agreements/summaries` | Feign 전환(2026-02) · LUT-364(DRAFT→PUBLISHED, DRAFT만 수정·삭제) · LUT-950(약관 `title_en/ja/ar/zh`·버전 `content_en/ja/ar/zh` 요청·응답, 수정 때 null = 그대로·빈 문자열 = 지움, 게시에는 영어 제목·본문 필수) |
| `/api/internal/daily-mvp-exclusions` | 일간 MVP 제외 명단. `GET /{date}` · `POST` · `DELETE /{date}/{userId}` | Feign 전환(2026-02) |

- **`GET /users/statistics` (LUT-603)**: `total_users`·`users_by_provider` 는 탈퇴(WITHDRAWN) 제외 — 예전엔 `count()` 라 익명화된 탈퇴 행까지 셌다. 탈퇴 수는 `withdrawn_users`. `new_users_{today,this_week,this_month}`·`daily_new_users`(최근 30일) 는 가입 시점 집계라 이후 탈퇴해도 포함된다.
- **`POST /users/{userId}/withdraw` (LUT-584)**: 본문 `{admin_id, reason}`(admin_id 는 로그용, reason 선택). `MyPageService.withdrawUserByAdmin` 으로 일반 탈퇴와 같은 정리(즉시 `WITHDRAWN` + 익명화 등)를 하고 `withdrawal_cooldown_exempt=true` 로 재가입 cool-down 을 면제한다. 이미 탈퇴면 `USER_002`.

### guild-service (guild_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/guilds` | 길드 검색(`keyword`·`category_id`/`category_ids` 멀티·`is_active`·`visibility`)·상세·멤버·통계·활성 토글, **신고 처리 차단**. `GET /` · `GET /{id}` · `GET /{id}/members` · `GET /statistics` · `PATCH /{id}/toggle-active` · **`PATCH /{id}/extra-max-members`**(추가 정원 설정 — 아래) · `POST /batch-names`(ID 목록 → 이름 맵) · `POST /{guildId}/ban-from-report?reason=` | Feign 전환(2026-02) · 신고 처리(2026-04) · 멀티 카테고리(2026-07) · 추가 정원(2026-12) |
| `/api/internal/guilds/{guildId}` | 길드 게시글·댓글 어드민. 게시글 `GET /posts`(`include_deleted`)·`/posts/all`·`/posts/{postId}`·`/posts/type/{postType}`·`/posts/deleted`·`/posts/search?keyword=`·`/posts/count` · `DELETE /posts/{postId}`(soft) · `DELETE /posts/{postId}/hard` · `PATCH /posts/{postId}/restore` · 댓글은 `/posts/{postId}/comments/...` 아래 같은 패턴 · 길드 전체 댓글 `GET /comments`·`/comments/count` | Feign 전환(2026-02) |
| `/api/internal/guilds/source-locale` | 길드(LUT-894, 이름+소개)·길드 글·길드 댓글 원문 언어 백필 — **운영자가 배포 뒤 한 번 수동 실행**(서버 기동 때 자동 실행 없음, 어드민 화면 없음). `POST /backfill`(본문 없음) → `source_locale` 이 빈 행을 ID 순 500건씩 읽어 문자 종류(한글·가나·아랍 문자)로 판정해 `ko`·`ja`·`ar` 로 채운다(길드 글은 제목+본문, 삭제된 글·댓글 포함). 판정할 수 없는 글(라틴 문자만·한자만·글자 2개 미만 — LUT-893 전에는 10자 미만)은 NULL 그대로. "아직 빈 행만" 일괄 UPDATE 라 `modified_at` 은 그대로, 여러 번 돌려도 같다. 응답 `{posts, comments, guilds}` 각 `{read, filled, by_locale}`(다시 돌리면 `filled` 0, `guilds` 는 LUT-894 추가 필드 — 비활성 길드 포함) | LUT-892·894 |

`/api/internal/guilds/exp` 는 경로는 길드 하위지만 mission-service 소유다(아래).

- **길드 응답의 정원 필드**: 상세·목록·활성 토글·추가 정원 설정의 길드 객체에 `max_members`(정원 = 레벨 정원 + 추가 정원, 가입·초대가 이 값으로 막힌다) · `extra_max_members`(추가 정원, 기본 0) · `level_max_members`(레벨 정원 = 10 + (길드 레벨 − 1)) · `current_member_count`(지금 활성 길드원 수).
  뒤 두 값(`extra_max_members`·`level_max_members`)은 추가 필드다.
- **`PATCH /guilds/{id}/extra-max-members`** — 길드의 추가 정원을 정한다. 본문 `{"extra_max_members": 40}`(0 ~ 상한. 상한은 product 설정 `guild.extra-max-members.max`, 기본 500). 응답은 길드 상세와 같다(`value.max_members` 가 그만큼 는다).
  길드 레벨이 올라도 추가 정원은 유지된다. 비활성·차단 길드에도 정할 수 있다. 거절은 4xx 이고 본문은 `{code, message, value}`:

  | HTTP | code | 언제 | message 키 · `value` |
  |---|---|---|---|
  | 404 | `040101` | 길드가 없다 | `error.guild.not_found` · 없음 |
  | 400 | `040102` | `extra_max_members` 가 없거나 0 미만·상한 초과 | `error.guild.extra_max_members.out_of_range`(문구에 하한·상한) · `{min_extra_max_members, max_extra_max_members}` |
  | 400 | `040103` | 그 값이면 정원이 지금 활성 길드원 수보다 작다(늘리든 줄이든 같다) | `error.guild.extra_max_members.below_member_count`(문구에 지금 길드원 수·요청대로면 되는 정원·받아들이는 가장 작은 추가 정원) · `{current_member_count, level_max_members, requested_max_members, min_extra_max_members}` |

  받아들이는 가장 작은 값은 `max(0, current_member_count − level_max_members)`. `message` 는 요청의 `Accept-Language`(ko·en·ja·ar·zh, 없으면 en) 문장이다.
  본문이 JSON 이 아니거나 `extra_max_members` 가 숫자가 아니면 이 표가 아니라 플랫폼 공통 처리다(400 `000710`, 문구 `Request Error: …`).

### mission-service (mission_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/missions` | 미션 검색(`keyword`·`source`·`status`·`type`·`participation_type`·`creator_id`·`category_id`)·CRUD·상태 변경. `GET /`·`/all`·`/{id}`·`/count` · `POST` · `PUT /{id}` · `PATCH /{id}/status?status=` · `DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/mission-templates` | 미션 템플릿 CRUD. `GET /`·`/all`·`/{id}`·`/count` · `POST` · `PUT`/`DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/recommended-missions` | 첫 미션 온보딩 추천 미션(LUT-782, 화면 LUT-783). `GET /`(전부 순서대로 + `started_count`·`completed_count`)·`/{id}` · `POST` · `PUT`/`DELETE /{id}` · `PATCH /{id}/toggle-active` · `PUT /reorder {ordered_ids}`(전체 ID). 없음 404 `050501`, 입력 오류 400 `050502` | LUT-782 (2026-11-11) |
| `/api/internal/mission-participants` | 수행 기록·건수(유저 상세용). `GET /user/{userId}/history`(`type`·`start_date`·`end_date`) · `GET /guild/{guildId}/history` · `GET /user/{userId}/count` · `GET /user/{userId}/executions/count` · `GET /user/{userId}/executions/completed/count` | Feign 전환(2026-02) · QA-165 · QA-205(수행 건 기반) · LUT-239(길드 기록) |
| `/api/internal/mission-comments` | 미션 댓글 어드민 삭제(신고 `CONTENT_DELETED`). `DELETE /{commentId}?reason=` | 신고 처리(2026-04) |
| `/api/internal/mission-images` | 과거 업로드 이미지 thumb/medium 변형 백필. `POST /backfill-variants?limit=` | LUT-409 |
| `/api/internal/guilds/exp` | 자동종료로 누락된 길드 EXP 소급(일회성 수동, 멱등). `POST /backfill-auto-complete` | LUT-236 |
| `/api/internal/missions/source-locale` | 미션 원문 언어 백필 — **운영자가 배포 뒤 한 번 수동 실행**(서버 기동 때 자동 실행 없음, 어드민 화면 없음). `POST /backfill`(본문 없음) → `source_locale` 이 빈 미션을 ID 순 500건씩 읽어 대표 컬럼 제목+설명의 문자 종류(한글·가나·아랍 문자)로 `ko`·`ja`·`ar` 를 채운다(삭제된 미션 포함, 어드민 다국어 컬럼 `title_en` 등은 보지 않는다). 판정할 수 없는 미션(라틴 문자만·한자만·글자 2개 미만)은 NULL 그대로. "아직 빈 행만" 일괄 UPDATE 라 `modified_at` 그대로, 여러 번 돌려도 같다. 응답 `{missions: {read, filled, by_locale}}`(다시 돌리면 `filled` 0). 운영 호출은 SSH 로 서버에 들어가 `https://localhost:8443` + 키 | LUT-894 |

### feed-service (feed_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/feeds` | 피드 검색(`activityType`·`visibility`·`userId`·`categoryId`·`keyword`)·상세·삭제·통계. `GET /`·`/{id}`·`/stats` · `DELETE /{id}`(본문 `{reason(필수), admin_info}`) | Feign 전환(2026-02) |
| `/api/internal/feed-comments` | 피드 댓글 어드민 삭제(신고 `CONTENT_DELETED`). `DELETE /{commentId}?reason=` | 신고 처리(2026-04) |
| `/api/internal/feeds/given-likes` | 업적 "좋아요 주기" 백필 — **운영자가 배포 뒤 한 번 수동 실행**(서버 기동 때 자동 실행 없음, 어드민 화면 없음). `POST /backfill`(본문 없음) → 지금 켜져 있는 피드 좋아요·댓글 좋아요 중 **남의 것에 누른 것만** 좋아요 ID 순 500건씩 읽어 gamification `like_given_log` 에 없으면 넣고, 끝에 등장한 유저의 `user_stats.total_likes_given` 을 기록 수로 맞춘다(통계 행이 없으면 만든다). **업적 판정·알림 없음**(그 유저의 다음 좋아요 때 판정 — 이미 넘은 단계 칭호가 그때 한꺼번에 지급된다). 여러 번 돌려도 같다. 응답 `{feed_likes, comment_likes, inserted, users_updated}`(다시 돌리면 `inserted`·`users_updated` 0). 운영 호출은 SSH 로 서버에 들어가 `https://localhost:8443` + 키 | LUT-890 |
| `/api/internal/feeds/source-locale` | 피드·피드 댓글 원문 언어 백필 — **운영자가 배포 뒤 한 번 수동 실행**(서버 기동 때 자동 실행 없음, 어드민 화면 없음). `POST /backfill`(본문 없음) → `source_locale` 이 빈 행을 ID 순 500건씩 읽어 문자 종류(한글·가나·아랍 문자)로 판정해 `ko`·`ja`·`ar` 로 채운다(피드는 제목+설명, **삭제된 댓글은 제외** — 내용이 안내 문구로 바뀌어 있다). 판정할 수 없는 글(라틴 문자만·한자만·글자 2개 미만 — LUT-893 전에는 10자 미만)은 NULL 그대로. "아직 빈 행만" 일괄 UPDATE 라 `modified_at` 은 그대로, 여러 번 돌려도 같다. 응답 `{feeds, comments}` 각 `{read, filled, by_locale}`(다시 돌리면 `filled` 0). 운영 호출은 SSH 로 서버에 들어가 `https://localhost:8443` + 키 | LUT-892 |

### meta-service (meta_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/user-level-configs` | 유저 레벨 설정. `GET /`·`/all`·`/{id}`·`/level/{level}` · `POST` · `PUT`/`DELETE /{id}` | Feign 전환(2026-02) · QA-99 |
| `/api/internal/guild-level-configs` | 길드 레벨 설정(같은 엔드포인트 구성). 레벨 기준은 `cumulative_point` | Feign 전환(2026-02) · QA-99 · LUT-483 |
| `/api/internal/attendance-reward-configs` | 출석 보상 설정. `GET /`·`/all`·`/active`·`/consecutive`·`/{id}` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` | Feign 전환(2026-02) · QA-131 |
| `/api/internal/mission-categories` | 미션 카테고리. `GET /`·`/all`·`/active`·`/{id}`·`/by-name/{name}`·`/by-ids` · `POST` · `PUT`/`DELETE /{id}` · `POST /{id}/toggle-active`(PATCH 아님) | Feign 전환(2026-02) |
| `/api/internal/app-settings` | 어드민 서비스 설정(`app_setting` 키-값). `GET`/`PUT /store-review-milestones` — 스토어 인앱 평가 팝업을 요청할 연속 출석 일수 목록(기본 7·14·30, 1~365·최대 10개, 빈 목록=끔). 캐시 `appSettings`(TTL 없음, PUT 때 evict). 출석 체크인 응답 `store_review_due` 의 원천 | LUT-708 (2026-11-02) |
| `/api/internal/widget-messages` | 홈 화면 위젯 시간대별 문장(`widget_message`). `GET /?condition=`(목록 + 빈 시간대 `gaps` — 완료 전·후 각각 활성 문장이 안 걸리는 시각, 필터 무관) · `GET /{id}` · `POST` · `PUT /{id}`(active·sort_order 비우면 그대로) · `PATCH /{id}/toggle-active` · `DELETE /{id}`. 시간대는 유저 로컬 `[start_hour, end_hour)`, start > end 면 자정을 넘는 구간. 없음 404 `080201`, 조건 값 오류 400 `080202`, 입력 오류 400. 위젯 조회 메모(노드별 60초)는 쓰기 때 비운다. 패스스루·화면은 LUT-776. **배경 이미지(LUT-797)**: `POST /images`(multipart `file`, JPG·PNG 1MB 이하 — 내용 헤더로 판정) → `{url, width, height, size_bytes}`, 그 `url` 을 작성·수정의 `background_image_url` 에(수정에서 null = 그대로, 빈 문자열 = 지움). 거절 400 `080203`, 저장 실패 500 `080204`, 업로드 API 가 발급하지 않은 주소 400 `080205`. 안 쓰게 된 파일은 커밋 뒤 삭제. **'N일' 숫자 색 구간(LUT-816)**: `GET /streak-colors` → `{ranges[{min_days, max_days, color}]}`(시작 일수 순) · `PUT /streak-colors {ranges[]}` = 보낸 목록으로 통째로 바꿈(빈 목록 = 모두 지움, 최대 20개, `max_days` null = 끝 없음, 색 `#rrggbb`). 모든 위젯 문장 공통(`widget_streak_color`). 겹침 400 `080206`(끝 없는 구간은 마지막에만), 구간 사이 빈 곳 400 `080207`, 항목 형식 오류 400 | LUT-775 (2026-11-11) · LUT-797 (2026-11-12) · LUT-816 (2026-11-15) |
| `/api/internal/profanity-words` | 금칙어. `GET /`·`/all`·`/active`·`/{id}` · `POST` · `PUT`/`DELETE /{id}` · `PATCH /{id}/toggle` | Feign 전환(2026-02) |

### gamification-service (gamification_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/achievements` | 업적 CRUD(`category_id`/`category_ids` 멀티 검색). `GET /`·`/all`·`/active`·`/visible`·`/{id}`·`/category/{categoryCode}` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/achievement-categories` | 업적 카테고리. `GET /`·`/active`·`/{id}`·`/code/{code}` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/titles` | 칭호 CRUD. `GET /`(`position_type`)·`/all`·`/active`·`/statistics`·`/position/{positionType}`·`/left`·`/right`·`/rarity/{rarity}`·`/{id}` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/title-grants` | 칭호 수동 부여/회수/이력. `POST`(이미 보유 시 거부) · `DELETE /{userTitleId}` · `GET /?keyword=` | 2026-04 |
| `/api/internal/check-logic-types` | 업적 판정 로직 타입. `GET /`·`/all`·`/active`·`/by-data-source`·`/{id}`·`/code/{code}`·`/data-sources`·`/comparison-operators` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/events` | 이벤트 CRUD. `GET /`·`/active`·`/current`·`/{id}` · `POST` · `PUT`/`DELETE /{id}` | Feign 전환(2026-02) |
| `/api/internal/seasons` | 시즌 CRUD. `GET /`·`/all`·`/current`·`/upcoming`·`/{id}` · `POST` · `PUT`/`DELETE /{id}` · `PATCH /{id}/toggle` | Feign 전환(2026-02) |
| `/api/internal/seasons/{seasonId}/rank-rewards` | 시즌 순위 보상. `GET /` · `POST` · `POST /bulk` · `PUT`/`DELETE /{rewardId}` · `GET /history`·`/stats` · `POST /process`(종료 직후 즉시 부여) · `POST /retry`(실패분 재처리) | Feign 전환(2026-02) · QA-6 · QA-103(`process`/`retry`) |
| `/api/internal/experience-history` | 기간별 EXP 상위 유저·카테고리별 미션 통계. `GET /top-gainers` · `GET /top-gainers-excluding`(`excludedUserIds`) · `GET /category-mission-stats` (기간 `startDate`/`endDate` 필수) | Feign 전환(2026-02) |
| `/api/internal/mvp-history` | MVP 이력. `GET /date?date=` · `GET /period` · `GET /user/{userId}` · `GET /stats` · `GET /user/{userId}/category-activity` | Feign 전환(2026-02) |
| `/api/internal/shop-items` | 상점 아이템 CRUD(`item_type`·`rarity`·`is_active` 필터) + 이미지 업로드. `GET /`·`/{id}` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` · `POST /images`(multipart `file`) | QA-225 · LUT-225/271/294/341(필드·검증 변경) |
| `/api/internal/shop-items/{itemId}/push-setting` | 장착 아이템 푸시 슬롯 시각. `GET` · `PUT`(`{before_activity_time 08:00~11:59, after_complete_time 12:00~20:59}` 둘 다 선택, `@Pattern` 검증) · `DELETE` | LUT-528 · LUT-573(아침/오후 2필드) |
| `/api/internal/shop-items/{itemId}/push-messages` | 장착 아이템 푸시 대사(`trigger_type`: `ANY`/`BEFORE_ACTIVITY`/`AFTER_COMPLETE`/`INACTIVE`). `GET` · `POST` · `PUT /{messageId}` · `PATCH /{messageId}/toggle` · `DELETE /{messageId}` | LUT-516 · LUT-528(`trigger_type`) |
| `/api/internal/shop-purchases` | 아이템 구매이력. `GET /?keyword=` | LUT-328 |
| `/api/internal/users/{userId}/items` | 유저 보유 아이템 목록(착용 여부·희귀도 라벨/색 포함, 이미지 없음) — 어드민 유저 상세 "아이템" 탭 (LUT-657). 칭호 `/users/{userId}/titles` 는 user-service, 아이템은 gamification_db 라 여기 | LUT-657 |
| `/api/internal/item-grants` | 아이템 수동 지급/회수/이력. `POST`(보유 중이면 멱등 no-op, 이력 미기록·`already_owned` 응답, 지급 시 `ITEM_GRANTED` 알림) · `DELETE /{itemGrantId}`(인벤토리 삭제 + 이력 revoked 마킹, 재회수는 `120905`) · `GET /?keyword=` | LUT-472 |
| `/api/internal/diamonds` | 다이아 원장 조회·소급 지급. `GET /user/{userId}/history` · `POST /migrate`(일회성 수동, 멱등) | QA-220 |
| `/api/internal/diamond-bundles` | 핑크다이아 묶음상품 CRUD + 이미지. `GET /`·`/{id}` · `POST` · `PUT /{id}` · `PATCH /{id}/toggle-active` · `DELETE /{id}` · `POST /images` | LUT-356 |
| `/api/internal/diamond-payments` | 다이아 결제이력(`start_at`·`end_at`·`nickname`·`user_id`·`platform`·`bundle_id`·`status`). `GET /` (어드민 화면 권한 `DIAMOND_PAYMENT_READ`) · **`POST /{purchaseId}/refund`**(LUT-887, 헤더 `X-Admin-Id` 선택): 결제 건을 `REFUNDED` 로 표시하고 그 핑크가 쓰인 선물을 회수한다(받는 사람 인벤토리 회수·`GIFT_REVOKED` 알림, 보낸 사람은 선물 관련 환불 2건 이상이면 선물 제한). 다이아 잔액은 건드리지 않는다. 스토어 환불 알림과 같은 서비스(`DiamondRefundService`)라 운영자 수동·알림 누락 대비·개발 서버 검증에 쓴다. 응답 `{purchase_id, already_refunded, revoked_gift_ids[], restricted_user_ids[]}` — 이미 환불된 건은 `already_refunded=true` 로 아무것도 안 한다. 없는 결제 건 404 `121016` | LUT-401 · LUT-486(`user_id`) · LUT-887(환불) |
| `/api/internal/shop-gifts` | 선물 내역·선물 제한 (LUT-887, 어드민 전달 LUT-889). **`GET /?user_id&sender_id&recipient_id&nickname&status&from&to&page&size`** — 최신 먼저. `user_id` = 보낸 사람이거나 받는 사람, `nickname` = 보낸 사람이나 받는 사람의 닉네임 부분 일치(다른 결제 이력처럼 유저 ID 목록으로 바꿔 찾는다), `status` = `DELIVERED`·`REVOKED`, `from`·`to` = KST 날짜(양끝 포함, 뒤바뀌면 바꿔서 처리). 항목 `gift_id, sender_id, sender_nickname, recipient_id, recipient_nickname, item_id, item_name, price_pink, message, status, created_at, opened_at, revoked_at, revoke_reason, revoked_purchase_id` + 환불 회수 건이면 그 결제 건의 `platform, store_transaction_id, refunded_at`. 페이지 모양은 다이아 결제 이력과 같다(`content, page, size, total_elements, total_pages, first, last`, `size` 최대 200) · **`GET /restrictions?active&page&size`** — 제한 목록(`active` 없으면 제한된 적 있는 유저 전부, 제한한 시각 최신 먼저) `user_id, nickname, active, source(AUTO_REFUND·ADMIN), reason, admin_id, restricted_at, lifted_at, refund_count` · **`POST /restrictions {user_id, reason}`** + 헤더 `X-Admin-Id` — 수동 제한(사유 필수 255자, 없는 유저 404 `121011`, 이미 제한 중 409 `121018`) · **`POST /restrictions/{userId}/lift {reason}`** + `X-Admin-Id` — 해제(자동 제한도 운영자가 푼다, 제한 중 아님 404 `121017`) · **`GET /restrictions/{userId}/logs`** — 제한·해제 이력(최신 먼저) `id, user_id, action(RESTRICT·LIFT), source, reason, admin_id, created_at`. 4xx 는 선물 패키지 어드바이스가 `code`·`message` 와 함께 그 상태로 응답한다 | LUT-887 (2026-12-02) |
| `/api/internal/subscription-payments` | 구독 결제 원장 조회(`start_at`·`end_at`·`nickname`·`user_id`·`platform`·`plan`·`event_type`, 응답에 `price_source` LUT-600, 어드민 권한은 다이아 결제이력과 같은 `DIAMOND_PAYMENT_READ`) · **`POST /reconcile?user_id=`**: Android 구독 원장을 Play 주문 연번과 전수 대조해 누락 갱신 백필·어긋난 행 정정(구독 권한은 불변). 구독 행 없음 `120803`, Android 아님 `120804` | LUT-486 · LUT-488 · LUT-600 · LUT-617 |
| `/api/internal/avatar/parts` | 아바타 아이템(부위) — 몸이 있는 "내 아바타" 캐릭터의 부위. 프로필 꾸미기 아이템(`shop-items`)과 다른 표다(`avatar_part`·`avatar_part_layer`). `GET /?slot&sale_status&keyword&page&size`(이름은 5개 언어·대소문자 무시, 정렬은 부위 → `sort_order` → `id` 고정, 캐시 없음) · `POST /`(늘 `DRAFT` 로 시작) · `GET /{id}` · `PUT /{id}`(그림 목록은 통째로 바꿈) · `DELETE /{id}`(`DRAFT` 만) · `PUT /{id}/status {sale_status}`(`DRAFT → ON_SALE`, `ON_SALE ↔ ENDED`) · `POST /images`(multipart `file` — 캔버스 전체 크기의 투명 배경 PNG, 치수 검사). 거절은 4xx `1211xx` — 아래 "아바타 아이템" | 아바타 아이템(2026-12) |
| `/api/internal/avatar/palettes` | 아바타 색 목록 — 유저가 아바타에 고를 수 있는 색(지금은 피부색 `SKIN` 하나, `HAIR`·`EYE` 는 값만 잡아 둠). 표 `avatar_palette`. `GET /` → `{palettes: {SKIN: [{id, color, sort_order, in_use_count}], HAIR: [], EYE: []}}`(캐시 없음) · `PUT / {type, colors[{id?, color}]}` = 그 종류의 목록을 보낸 것으로 통째로 바꿈(목록 순서 = 보이는 순서, 응답은 조회와 같은 모양). 거절은 4xx `12113x` — 아래 "아바타 색 목록" | 아바타 색 목록(2026-12) |
| `/api/internal/avatar/bundles` | 아바타 묶음(한 벌) — 부위 여러 개를 한 번에 사는 상품. 표 `avatar_bundle`·`avatar_bundle_part`. `GET /?sale_status&keyword&page&size`(이름은 5개 언어·대소문자 무시, 정렬은 `sort_order` → `id`, 캐시 없음) · `POST /`(늘 `DRAFT` 로 시작) · `GET /{id}` · `PUT /{id}`(든 부위는 통째로 바꿈) · `DELETE /{id}`(`DRAFT` 만) · `PUT /{id}/status {sale_status}`(`DRAFT → ON_SALE`, `ON_SALE ↔ ENDED`). 거절은 4xx `12116x` — 아래 "아바타 묶음" | 아바타 묶음(2026-12) |
| `/api/internal/avatar/level-rewards` | 아바타 레벨 보상 — `POST /backfill`: 이미 그 레벨을 넘은 유저에게 레벨 획득 부위를 채운다(운영자가 배포 뒤 한 번, 본문 없음, 알림 없음, 다시 불러도 같은 결과). 응답 `{lowest_acquire_level, scanned_users, skipped_users, granted_users, granted_parts}` — 아래 "아바타 레벨 보상" | 아바타 레벨 보상(2026-12) |
| `/api/internal/avatar/stats` | 아바타 통계(읽기 전용, 요청 때 집계) — `GET /summary?from&to`(기간 합계 + 날짜별 줄, 기간 필수·최대 400일) · `GET /parts?from&to&slot`(아이템별 판매 수·레벨 보상 수·보유 유저 수·지금 착용한 유저 수·착용률, 기간을 비우면 전체). 날짜는 한국 시간, 통계 제외 유저는 뺀다 — 아래 "아바타 통계·구매 이력" | 아바타 통계(2026-12) |
| `/api/internal/avatar/purchases` | 아바타 구매 이력(읽기 전용) — `GET /?user_id&part_id&bundle_id&from&to&page&size`. 최신 먼저, 거르기는 모두 선택. `part_id` 는 그 부위가 지급된 구매(낱개 + 그 부위를 받은 묶음) — 아래 "아바타 통계·구매 이력" | 아바타 통계(2026-12) |

- **아바타 아이템 `/api/internal/avatar/parts`** — 어드민이 부위를 등록하면 유저의 아바타 꾸미기 화면에 나온다(기본 제공 부위는 판매 중으로 바꾸는 순간 모든 유저가 입을 수 있다. 다이아 구매 부위는 아바타 상점에서 낱개로 또는 묶음으로 산다. 레벨 획득 부위는 판매 중으로 바꾸면 그 레벨이 되는 유저가 받는다 — 이미 그 레벨을 넘은 유저에게는 아래 "아바타 레벨 보상" 채우기를 부른다). 남·녀 각각 몸·상의·하의의 기본 제공 부위가 판매 중이어야 웹에 아바타 입구가 열린다 — `docs/FEATURES.md` "내 아바타". 이 API 는 시험 그림을 올려 치수를 검사하는 도구이기도 하다.
  - **그림 규격**: 한 부위의 그림 한 장은 **캔버스 전체 크기**(기본 `391x300`)의 투명 배경 PNG 다. 그 부위만 그리고 나머지는 투명하다. 자리 값이 따로 없고 같은 캔버스를 포개면 맞는다. 규격은 product 설정 `avatar.part.canvas-width`·`canvas-height`·`avatar.part.image.max-bytes`(기본 2MB).
  - **아이템 필드**(요청·응답 같음, snake_case): `slot` · `name`(ko, 필수 50자)·`name_en`·`name_ar`·`name_ja`·`name_zh` · `description`(+ `_en`·`_ar`·`_ja`·`_zh`, 2000자) · `acquire_type` · `price` · `required_level` · `acquire_level` · `sort_order` · `layers[]`. 응답에만: `id` · `sale_status` · `created_at` · `modified_at`.
    - `slot`(부위) — 지금 등록할 수 있는 것: `BODY`(몸) · `HAIR`(머리카락) · `TOP`(상의) · `BOTTOM`(하의) · `SHOES`(신발) · `HAT`(모자). 자리만 잡아 둔 값(`FULL_BODY`·`SOCKS`·`GLOVES`·`EARRINGS`·`NECKLACE`·`RING`·`BACK`·`OUTER`·`HAND`·`GLASSES`)으로 등록하면 400 `121103`. **등록 뒤에는 바꿀 수 없다**(수정 요청의 값이 다르면 400 `121104`).
    - `acquire_type`(얻는 방법) — `DEFAULT`(기본 제공) · `LEVEL`(레벨 획득) · `PURCHASE`(다이아 구매). `price`(다이아, 0 이상)·`required_level`(이 레벨부터 살 수 있다, 1 이상, null = 제한 없음)은 `PURCHASE` 일 때만, `acquire_level`(이 레벨이 되면 받는다, 1 이상)은 `LEVEL` 일 때만 저장한다 — 그 밖에는 보내도 버리고 null 로 저장한다. 범위 밖 숫자는 버려질 값이어도 400 `121105`(`value{field, min}`).
    - `sort_order` — 0 이상. 비우면 등록은 0, 수정은 그대로.
    - `layers[]` — **꼭 보낸다**(그림이 없으면 `[]`, 없으면 400 `121102`). 요청 항목 `{gender, direction, layer_position, image_url}`, 응답 항목은 거기에 `id`·`z_order`·`tint` 가 붙는다(응답의 항목을 그대로 되돌려 보내도 된다 — 응답에만 있는 값은 무시한다). 응답은 `z_order` → 방향 → 성별 순.
      - `gender` `MALE`·`FEMALE`·`UNISEX`(공용) · `direction` `FRONT`(정면)·`SIDE`(옆모습).
      - `layer_position`(겹치는 자리) — 부위가 허용하는 자리만(아니면 400 `121109`, `value{layer_position, allowed_positions[]}`): `BODY`→`BODY`·`BODY_DETAIL` · `HAIR`→`HAIR_BACK`·`HAIR_FRONT` · `TOP`→`TOP` · `BOTTOM`→`BOTTOM` · `SHOES`→`SHOES`·`SHOES_OVER` · `HAT`→`HAT`.
      - `z_order`(응답) — 겹치는 순서 숫자, 작을수록 뒤. **화면은 이 값으로 정렬해 그린다.** 뒤 → 앞: `BACK_BEHIND` 10 · `HAIR_BACK` 20 · `BODY` 30 · `BODY_DETAIL` 40 · `SOCKS` 50 · `SHOES` 60 · `BOTTOM` 70 · `SHOES_OVER` 80 · `TOP` 90 · `OUTER` 100 · `NECKLACE` 110 · `GLOVES` 120 · `RING` 130 · `EARRINGS` 140 · `GLASSES` 150 · `HAIR_FRONT` 160 · `HAT` 170 · `HAND` 180. 숫자는 사이에 자리를 끼워 넣을 수 있게 띄워 둔 값이라 **바뀔 수 있다 — 화면에 숫자를 박아 두지 말고 응답 값을 쓴다**.
      - `tint`(응답) — 그 자리가 피부색을 입히는 자리면 `"SKIN"`, 아니면 `null`. **키는 늘 있다.** 지금은 `BODY`(몸)만 `SKIN` 이고, 몸 위에 얹는 얼굴 생김새·속옷 `BODY_DETAIL` 에는 입히지 않는다. 요청에서는 받지 않는다(자리에서 서버가 정한다).
      - `image_url` — **그림 올리기(`POST /images`)가 준 주소만**(아니면 400 `121107`). 같은 (성별, 방향, 자리)는 한 장(400 `121108`). 같은 (방향, 자리)에 `UNISEX` 와 `MALE`/`FEMALE` 을 함께 둘 수 없다(400 `121110`). 최대 24장.
  - **목록** `GET /?slot&sale_status&keyword&page&size` → `{content[], page, size, total_elements, total_pages, first, last}`(선물 내역과 같은 모양). `keyword` 는 5개 언어 이름의 부분 일치(대소문자 무시, `%`·`_` 는 글자 그대로). 정렬은 **부위(위에 적은 순서 `BODY`·`HAIR`·`TOP`·`BOTTOM`·`SHOES`·`HAT`) → `sort_order` → `id`** 로 고정. `size` 기본 20·최대 100. 줄마다 `layers` 를 싣는다.
  - **수정** `PUT /{id}` — 등록과 같은 본문. `layers` 는 **보낸 목록으로 통째로 바꾼다**(같은 (성별, 방향, 자리)는 그 그림의 `id` 가 유지되고 주소만 바뀐다). 판매 상태는 바꾸지 않는다. 수정·삭제로 **어느 아이템도 쓰지 않게 된 그림 파일은 저장(커밋) 뒤에 저장소에서 지운다**(다른 아이템이 같은 주소를 쓰면 남긴다).
    - 한 번이라도 판매한 아이템(`ON_SALE`·`ENDED`)은 얻는 방법을 무료(`DEFAULT`·`LEVEL`) → 유료(`PURCHASE`)로 바꿀 수 없다(400 `121106`). `DRAFT` 에서는 자유롭게 바꾼다.
    - `ON_SALE` 인 아이템은 고친 뒤에도 아래 판매 조건을 지켜야 한다(어기면 400 `121112`, 아무것도 저장하지 않는다).
  - **판매 상태** `PUT /{id}/status {"sale_status": "ON_SALE"}` — `DRAFT`(준비 중) → `ON_SALE`(판매 중), `ON_SALE` ↔ `ENDED`(판매 끝)만 된다. `DRAFT` 로는 되돌릴 수 없고 `DRAFT` → `ENDED` 도 안 된다(400 `121111`, `value{from, to}`). 같은 상태로의 요청은 그대로 성공(멱등).
    `ON_SALE` 로 바꿀 때(그리고 `ON_SALE` 인 아이템을 수정할 때) 모자란 항목이 있으면 400 `121112` 이고 **`value.missing` 에 모자란 항목 이름**을 싣는다:

    | `missing` 값 | 조건 |
    |---|---|
    | `NAME_KO` · `NAME_EN` | 한국어 이름 · 영어 이름 |
    | `LAYER_MALE_FRONT` · `LAYER_MALE_SIDE` · `LAYER_FEMALE_FRONT` · `LAYER_FEMALE_SIDE` | (남·녀) × (정면·옆모습) 네 조합마다 그 성별 또는 `UNISEX` 그림이 한 장 이상(자리가 둘인 부위는 어느 자리든 한 장) |
    | `PRICE` | `PURCHASE` 면 `price` 1 이상 |
    | `ACQUIRE_LEVEL` | `LEVEL` 이면 `acquire_level` 있음 |

  - **삭제** `DELETE /{id}` — `DRAFT` 인 아이템만. `ON_SALE`·`ENDED` 는 409 `121113`(`value{sale_status}` — 지우지 않고 판매 끝으로 둔다). 묶음에 든 아이템은 준비 중이어도 지울 수 없다 — 409 `121169`(`value{bundle_ids[]}`, 먼저 묶음에서 뺀다).
  - **그림의 보이는 범위 `content_bounds`**: 응답의 `layers[]` 마다 `content_bounds`(`{left, top, right, bottom}` 또는 null — **키는 늘 있다**)가 나간다. 그 그림에서 보이는 픽셀이 있는 범위(캔버스 좌표, 양끝 포함)이고 유저 화면이 목록 칸에 그 부위만 잘라 보여 주는 데 쓴다. **요청에서는 받지 않는다** — 등록·수정할 때 서버가 범위가 비어 있는 그림(새 그림·주소가 바뀐 그림·예전에 재지 못한 그림)의 파일을 저장소에서 읽어 채운다. 읽지 못해도 저장은 성공하고 그 그림만 null 이다. 이 값이 생기기 전에 등록한 그림은 null 이고, 그 아이템을 다시 저장하면 채워진다.
  - **그림 올리기** `POST /images`(multipart 파트 `file`) → `{url, width, height, size_bytes, content_bounds{left, top, right, bottom}}`. `content_bounds` 는 보이는 픽셀(알파 > 0)이 있는 범위(양끝 포함, 왼쪽 위가 0,0)이고 **`bottom` 이 발끝 위치**다(초안 규격은 `y = 294` 근처). `url` 은 절대 주소다 — prod CDN `…/avatar/part/{uuid}.png`, dev `https://dev.level-up-together.com:8443/uploads/avatar/part/{uuid}.png`(로컬 공개 주소 `app.upload.avatar-image.public-base-url` 은 탑 이미지의 값을 따라간다 — config 추가 없음). 검사 순서: 파일 있음 → 용량 → PNG(확장자·Content-Type 이 아니라 **파일 헤더**) → 캔버스 크기 → 알파 채널 → 네 모서리 픽셀이 완전히 투명 → 보이는 픽셀이 하나 이상. 통과한 그림만 저장한다.
  - **거절은 4xx 이고 본문은 `{code, message, value}`**(`AvatarExceptionHandler` — 아바타 패키지 한정). `message` 는 요청의 `Accept-Language`(ko·en·ja·ar·zh) 문장이다. 요청 검증·본문 형식·쿼리/경로 값의 형식 오류도 이 API 에서는 모두 400 `121102` 다(플랫폼 공통 `000710`·500 이 아니다).

    | HTTP | code | message 키 | 언제 · `value` |
    |---|---|---|---|
    | 404 | `121101` | `error.avatar.part.not_found` | 없는 아이템 |
    | 400 | `121102` | `error.avatar.request.invalid` | 요청 검증(필수 값 없음·길이 초과·`layers` 없음)·본문 형식(JSON 아님·모르는 enum 값)·쿼리/경로 값 형식(모르는 `slot`·`sale_status`, 숫자가 아닌 `id`·`page`) · `{field}`(틀린 필드 이름 — 요청에 적는 이름 그대로 `layers[0].image_url`, 모르면 null) |
    | 400 | `121103` | `error.avatar.slot.not_open` | 자리만 잡아 둔 부위로 등록 · `{slot}` |
    | 400 | `121104` | `error.avatar.slot.immutable` | 수정에서 부위를 바꿈 · `{slot, requested_slot}` |
    | 400 | `121105` | `error.avatar.acquire.invalid_number` | `price`·`sort_order` 음수, `required_level`·`acquire_level` 1 미만 · `{field, min}` |
    | 400 | `121106` | `error.avatar.acquire.free_to_paid` | 판매한 적 있는 무료 아이템을 다이아 구매로 |
    | 400 | `121107` | `error.avatar.layer.image_not_owned` | 그림 올리기가 발급하지 않은 주소 · `{image_url}` |
    | 400 | `121108` | `error.avatar.layer.duplicate` | 같은 (성별, 방향, 자리)가 두 장 · `{gender, direction, layer_position}` |
    | 400 | `121109` | `error.avatar.layer.position_not_allowed` | 부위에 허용되지 않은 자리 · `{layer_position, allowed_positions[]}` |
    | 400 | `121110` | `error.avatar.layer.unisex_conflict` | 같은 (방향, 자리)에 공용과 남·녀 그림 · `{direction, layer_position}` |
    | 400 | `121111` | `error.avatar.status.invalid_transition` | 허용되지 않은 판매 상태 전환 · `{from, to}` |
    | 400 | `121112` | `error.avatar.status.not_ready` | 판매 조건이 모자람(판매 중으로 바꿀 때·판매 중인 아이템 수정) · `{missing[]}` |
    | 409 | `121113` | `error.avatar.part.delete_not_draft` | 판매 중·판매 끝인 아이템 삭제 · `{sale_status}` |
    | 409 | `121169` | `error.avatar.part.in_bundle` | 묶음에 든 아이템 삭제 · `{bundle_ids[]}` |
    | 400 | `121120` | `error.avatar.image.file_required` | 파일 없음·빈 파일·`file` 파트 없음 |
    | 400 | `121121` | `error.avatar.image.not_png` | PNG 가 아님(헤더로 판정)·깨진 PNG |
    | 400 | `121122` | `error.avatar.image.too_large` | 용량 초과 · `{max_bytes, size_bytes}` |
    | 400 | `121123` | `error.avatar.image.canvas_mismatch` | 캔버스 크기와 다름 · `{expected_width, expected_height, actual_width, actual_height}` |
    | 400 | `121124` | `error.avatar.image.no_alpha` | 알파 채널 없음 |
    | 400 | `121125` | `error.avatar.image.corner_not_transparent` | 네 모서리 중 완전히 투명하지 않은 곳이 있음 |
    | 400 | `121126` | `error.avatar.image.empty` | 보이는 픽셀이 하나도 없음 |
    | 500 | `121127` | `error.avatar.image.save_failed` | 저장소(S3·디스크) 저장 실패 |

- **아바타 색 목록 `/api/internal/avatar/palettes`** — 유저가 아바타에 고를 수 있는 색을 어드민이 종류마다 순서대로 등록한다. 지금 쓰는 종류는 피부색 `SKIN` 하나다(몸 그림 `tint: "SKIN"` 에 입히는 색). 색 목록은 부위·그림과 묶여 있지 않다.
  - **조회** `GET /` → `{"palettes": {"SKIN": [{"id": 1, "color": "#f6d7c3", "sort_order": 0, "in_use_count": 12}], "HAIR": [], "EYE": []}}`. **모든 종류가 키로 늘 있다**(쓰지 않는 종류·빈 목록은 빈 배열). 종류 안에서는 보이는 순서(`sort_order`, 0부터)대로다. `in_use_count` = 그 색을 피부색으로 고른 유저 수(요청 때 유저의 아바타 표에서 센다). 탈퇴한 유저는 세지 않는다(탈퇴 때 아바타 구성을 지운다).
  - **저장** `PUT /` 본문 `{"type": "SKIN", "colors": [{"id": 1, "color": "#f6d7c3"}, {"color": "#c98f6b"}]}` — 그 종류의 목록을 **보낸 것으로 통째로 바꾼다**. 응답은 조회와 같은 모양(저장 뒤 상태, 모든 종류).
    - 목록의 순서가 보이는 순서다(`sort_order` 는 서버가 0부터 매긴다 — 요청에서는 받지 않는다).
    - `id` 있는 항목 = **그 색을 고친다**(행과 `id` 는 그대로 — 그 색을 고른 유저의 아바타가 함께 바뀐다). `id` 없는 항목 = 새 색. 목록에 없는 색 = 삭제. `colors: []` = 모두 지움. **`colors` 는 꼭 보낸다**(없으면 400 `121102` — 필드가 빠진 요청으로 목록을 지우지 않는다).
    - `color` 는 `#rrggbb`. 대문자·앞뒤 공백은 받아서 소문자로 다듬어 저장한다. 같은 색은 한 번만(대소문자만 다른 것도 같은 색). 한 종류에 최대 20개.
    - **두 색을 서로 맞바꿔 보내도 된다**(`[{id:1, color: <2의 색>}, {id:2, color: <1의 색>}]`). 지운 색을 다른 항목이 쓰거나, 고쳐서 비운 색을 새 항목이 쓰는 것도 된다.
    - **쓰는 유저가 있는 색은 지울 수 없다**(409 `121136`, `value.colors` 에 그 색들). 색을 고치는 것은 된다. `id` 없이 같은 색을 다시 보내는 것은 "지우고 새로 만들기"라 이 검사에 걸린다 — 유지할 색은 `id` 를 보낸다.
    - 거절하면 아무것도 바꾸지 않는다(같은 요청의 다른 항목도 저장하지 않는다).
  - **거절**(본문 `{code, message, value}`, `message` 는 `Accept-Language` 의 문장):

    | HTTP | code | message 키 | 언제 · `value` |
    |---|---|---|---|
    | 400 | `121102` | `error.avatar.request.invalid` | `type`·`colors` 없음, 모르는 `type` 값, 목록 안의 null, `id` 가 숫자가 아님, JSON 아님 · `{field}` |
    | 400 | `121130` | `error.avatar.palette.type_not_open` | 아직 쓰지 않는 종류(`HAIR`·`EYE`)의 목록을 저장 · `{type}` |
    | 400 | `121131` | `error.avatar.palette.invalid_color` | `color` 가 `#rrggbb` 가 아님(없음·빈 값 포함) · `{index, color}`(`index` = 목록에서 몇 번째, 0부터) |
    | 400 | `121132` | `error.avatar.palette.duplicate_color` | 같은 색이 두 번 · `{color}` |
    | 400 | `121133` | `error.avatar.palette.too_many` | 20개 초과 · `{max, count}` |
    | 400 | `121134` | `error.avatar.palette.unknown_id` | 그 종류에 없는 `id`(없는 색·다른 종류의 색) · `{id}` |
    | 400 | `121135` | `error.avatar.palette.duplicate_id` | 같은 `id` 가 두 번 · `{id}` |
    | 409 | `121136` | `error.avatar.palette.in_use` | 쓰는 유저가 있는 색을 지우려 함 · `{colors[{id, color, sort_order, in_use_count}]}` |

- **아바타 묶음 `/api/internal/avatar/bundles`** — 묶음(한 벌)은 부위 여러 개를 한 번에 사는 상품이다. 유저는 묶음 가격에서 이미 가진 부위의 낱개 가격을 뺀 값(0 이상)을 내고 안 가진 부위만 받는다(`docs/FEATURES.md` "아바타 상점").
  - **요청**(등록·수정 같은 모양): `name`(필수, 50자) · `name_en`·`name_ar`·`name_ja`·`name_zh` · `description`(2000자) + `_en`·`_ar`·`_ja`·`_zh` · `price`(필수, 묶음 가격 — 1 이상) · `sort_order`(0 이상, 비우면 등록 0·수정 그대로) · `part_ids[]`(**꼭 보낸다** — 없으면 400 `121102`. 수정에서는 보낸 목록으로 통째로 바꾼다).
  - **응답**: 위 값 + `id` · `sale_status` · `created_at` · `modified_at` · `part_ids`(부위 → 정렬 순서 → ID 순) · `parts[]`(든 부위의 **지금** 값 `{part_id, slot, name, name_en, acquire_type, price, required_level, sale_status}`, `part_ids` 와 같은 순서) · `parts_price_total`(든 부위의 낱개 가격 합 — 묶음 가격과 견줘 보라고 준다). 키는 늘 모두 있다. 목록은 `{content[묶음], page, size, total_elements, total_pages, first, last}`.
  - **든 부위의 규칙**(저장할 때): 10개까지 · 같은 부위 두 번 안 됨 · 없는 부위 안 됨 · **다이아 구매(`PURCHASE`) 부위만** · **슬롯마다 하나**. 준비 중(`DRAFT`)인 부위도 준비 중인 묶음에는 담을 수 있다. 든 부위가 0개·1개인 묶음도 준비 중으로는 저장된다 — 2개 이상은 판매 조건이다.
  - **판매 상태**: `DRAFT → ON_SALE`, `ON_SALE ↔ ENDED` 만. 같은 상태로의 요청은 그대로 성공한다. `ON_SALE` 로 바꿀 때와 **판매 중인 묶음을 수정할 때** 판매 조건을 본다 — 모자라면 400 `121167` + `value.missing[]`: `NAME_KO` · `NAME_EN` · `PRICE` · `PARTS`(든 부위 2개 미만) · `PARTS_ON_SALE`(든 부위 중 판매 중인 다이아 구매 부위가 아닌 것이 있다 — `value.part_ids[]` 에 그 부위들).
  - **삭제**: `DRAFT` 인 묶음만(그 밖은 409 `121168`).
  - **부위 쪽**: 묶음에 든 부위는 지울 수 없다(`DELETE /api/internal/avatar/parts/{id}` → 409 `121169`, `value.bundle_ids[]` — 먼저 묶음에서 뺀다). 판매 중인 묶음에 든 부위를 판매 끝으로 바꾸는 것은 된다 — **그 묶음은 상점 목록에서 빠지고 살 수 없게 된다**(묶음의 `sale_status` 값은 그대로다. 응답의 `parts[].sale_status` 로 까닭이 보인다).
  - **거절**(본문 `{code, message, value}`, `message` 는 `Accept-Language` 의 문장):

    | HTTP | code | message 키 | 언제 · `value` |
    |---|---|---|---|
    | 400 | `121102` | `error.avatar.request.invalid` | `name`·`price`·`part_ids` 없음, `price` 1 미만, `sort_order` 음수, 길이 초과, 목록 안의 null, 모르는 `sale_status`, JSON 아님 · `{field}` |
    | 404 | `121160` | `error.avatar.bundle.not_found` | 없는 묶음 |
    | 400 | `121161` | `error.avatar.bundle.too_many_parts` | 든 부위 10개 초과 · `{max, count}` |
    | 400 | `121162` | `error.avatar.bundle.part_duplicate` | 같은 부위가 두 번 · `{part_ids[]}` |
    | 400 | `121163` | `error.avatar.bundle.part_not_found` | 없는 부위 · `{part_ids[]}` |
    | 400 | `121164` | `error.avatar.bundle.part_not_purchase` | 다이아 구매 부위가 아님(기본 제공·레벨 획득) · `{part_ids[]}` |
    | 400 | `121165` | `error.avatar.bundle.part_slot_duplicate` | 같은 슬롯의 부위가 둘 이상 · `{part_ids[], slot}` |
    | 400 | `121166` | `error.avatar.bundle.invalid_transition` | 허용되지 않은 판매 상태 전환 · `{from, to}` |
    | 400 | `121167` | `error.avatar.bundle.not_ready` | 판매 조건이 모자람(판매 중으로 바꿀 때·판매 중인 묶음 수정) · `{missing[]}`(+ `part_ids[]`) |
    | 409 | `121168` | `error.avatar.bundle.delete_not_draft` | 판매 중·판매 끝인 묶음 삭제 · `{sale_status}` |
    | 409 | `121169` | `error.avatar.part.in_bundle` | (부위 삭제) 묶음에 든 부위 · `{bundle_ids[]}` |

- **아바타 레벨 보상 `/api/internal/avatar/level-rewards`** — 레벨 획득 부위(`acquire_type = LEVEL`)는 그 레벨이 된 유저가 레벨업 때 받는다(`docs/FEATURES.md` "아바타 레벨 보상"). 이 API 는 **이미 그 레벨을 넘은 유저**에게 채워 주는 운영용 한 번짜리다.
  - `POST /backfill` — 본문 없음. **운영자가 배포 뒤 한 번 부른다**(서버 기동 때 자동 실행 없음). 레벨 획득 부위를 나중에 더 판매 중으로 바꿨을 때 다시 불러도 된다.
  - **무엇을 하나**: 판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 이상인 유저를 경험치 표에서 유저 ID 순으로 500명씩 끝까지 읽어, 유저마다 "획득 레벨 ≤ 그 유저의 레벨이고 아직 안 가진 판매 중 부위"를 모두 준다(레벨업 때와 같은 규칙). **알림은 보내지 않는다**(배포 직후 알림이 몰리지 않게). 탈퇴·정지 유저는 건너뛴다. 준비 중·판매 끝 부위는 주지 않는다.
  - **요청 한 번에 끝까지 돈다.** 유저마다 따로 커밋하므로 도중에 실패하면(5xx) 다시 부르면 된다 — 이미 준 것은 다시 주지 않는다. 다시 부르면 `granted_users`·`granted_parts` 가 0 이다. 걸리는 시간은 훑는 유저 수에 비례한다(유저마다 조회 한 번 + 새로 넣는 행 수만큼).
  - **응답** `value`:

    ```json
    {"lowest_acquire_level": 2, "scanned_users": 1840, "skipped_users": 12, "granted_users": 1771, "granted_parts": 5313}
    ```

    | 필드 | 뜻 |
    |---|---|
    | `lowest_acquire_level` | 판매 중인 레벨 획득 부위의 가장 낮은 획득 레벨 — 이 레벨 이상인 유저만 훑는다. 그런 부위가 없으면 `null`(나머지는 모두 0) |
    | `scanned_users` | 훑은 유저 수(건너뛴 유저 포함) |
    | `skipped_users` | 활성 유저가 아니어서(탈퇴·정지·유저 표에 없음) 건너뛴 유저 수 |
    | `granted_users` | 부위를 하나라도 새로 받은 유저 수 |
    | `granted_parts` | 새로 넣은 보유 행 수 |
  - 경험치 행이 없는 유저(한 번도 경험치를 얻지 않은 레벨 1)는 훑지 않는다. 획득 레벨 1 인 부위는 그 유저가 내 아바타·상점 목록을 열 때 채워진다.
  - 운영에서 부르는 법은 이 문서 맨 위 "인증" 절(서버에 들어가 `https://localhost:8443` + `X-Internal-Api-Key`).

- **아바타 통계·구매 이력 `/api/internal/avatar/stats`·`/api/internal/avatar/purchases`** — 어드민 화면용 읽기 전용 API. **스냅샷 없이 요청 때 집계한다.**
  - **공통 규칙**
    - 날짜 경계는 **한국 시간(KST)**. `from`·`to` 는 `YYYY-MM-DD`, 양끝 포함. 둘 다 비우면 전체 기간, 하나만 주면 400, `from > to` 는 바꿔 받는다. 요약(`summary`)은 기간이 꼭 있어야 하고 최대 400일이다.
    - **통계 제외 유저**(KPI 와 같은 목록 — 설정 `app.stats.activity.excluded-user-ids`)는 모든 수에서 뺀다. 구매 이력에는 그대로 나오고 `excluded: true` 로 표시한다.
    - **테스트 결제로 산 핑크**는 요약의 `pink_spent`·`diamonds_spent` 에서 뺀다: 유저의 다이아 결제를 결제한 순서대로 놓고 먼저 들어온 핑크부터 쓴 것으로 보아, 그 구매가 쓴 핑크 중 테스트 결제에서 온 몫만 뺀다(선물하기의 핑크 출처 계산과 같은 방식). 구매 건수·구매 유저 수에는 그대로 센다. 뺀 양은 `notes` 에 나온다.
    - "보유 유저 수"·"지금 착용한 유저 수"·"아바타를 만든 유저 수(전체)"는 **조회하는 순간의 값**이다(기간과 상관없다).
    - **탈퇴한 유저**: 탈퇴 때 아바타 구성만 지운다 — "지금 착용한 유저 수"·"아바타를 만든 유저 수"에서는 빠지고, 가진 부위·구매 기록은 남아 "보유 유저 수"·판매 수·다이아 합계·구매 이력에는 그대로 든다(`docs/FEATURES.md` "아바타 — 탈퇴·완전 삭제").
    - `notes` 는 수를 읽는 법을 적은 문장들이다(`Accept-Language` 의 언어).
  - **`GET /api/internal/avatar/stats/summary?from=&to=`** → `value`:

    ```json
    {"from": "2026-12-01", "to": "2026-12-31",
     "totals": {"purchase_count": 12, "part_purchase_count": 9, "bundle_purchase_count": 3,
                "diamonds_spent": 340, "blue_spent": 200, "pink_spent": 140, "buyer_count": 7,
                "level_grant_count": 55, "level_grant_user_count": 31,
                "avatar_created_user_count": 40, "avatar_user_total": 120},
     "daily": [{"date": "2026-12-01", "purchase_count": 0, "diamonds_spent": 0, "blue_spent": 0, "pink_spent": 0,
                "buyer_count": 0, "level_grant_count": 0, "avatar_created_user_count": 0}],
     "notes": ["…"]}
    ```
    - `purchase_count` = 구매 건수(낱개 + 묶음). `diamonds_spent` = `blue_spent + pink_spent`. `buyer_count` = 기간 안에 하나라도 산 유저 수(중복 없이) — `daily[].buyer_count` 는 그날 산 유저 수라 날짜끼리 더하면 합계보다 클 수 있다.
    - `level_grant_count` = 레벨 보상으로 지급된 부위 수, `level_grant_user_count` = 받은 유저 수(읽을 때 채우기·이미 넘은 유저 채우기로 들어간 것도 그 시각으로 센다).
    - `avatar_created_user_count` = 기간 안에 아바타를 처음 저장한 유저 수, `avatar_user_total` = 지금까지 만든 유저 전체.
    - `daily` 는 기간의 모든 날짜를 싣는다(0 포함, 날짜 오름차순).
  - **`GET /api/internal/avatar/stats/parts?from=&to=&slot=`** → `value`:

    ```json
    {"from": "2026-12-01", "to": "2026-12-31",
     "parts": [{"part_id": 31, "slot": "TOP", "name": "초록 후드", "acquire_type": "PURCHASE", "sale_status": "ON_SALE", "price": 30,
                "purchase_count": 5, "level_grant_count": 0, "owner_count": 9, "wearing_count": 4, "wear_rate": 0.4444}],
     "notes": ["…"]}
    ```
    - 준비 중을 뺀 모든 부위(판매 중·판매 끝). `slot`(선택)으로 거른다. 순서: 부위 → `sort_order` → `id`. 기간을 비우면 전체 기간이고 `from`·`to` 는 null 로 응답한다.
    - `purchase_count` = 기간 안에 그 부위가 구매로 지급된 수(**낱개 구매 + 묶음 구매로 받은 것**). `level_grant_count` = 기간 안에 레벨 보상으로 지급된 수.
    - `owner_count` = 지금 그 부위를 가진 유저 수 — **기본 제공 부위는 보유 행이 없어 null**. `wearing_count` = 지금 저장된 아바타에서 그 부위를 입은 유저 수. `wear_rate` = `wearing_count / owner_count`(소수 넷째 자리까지, `owner_count` 가 0 이거나 null 이면 null). `name` 은 한국어, `price` 는 다이아 구매 부위만.
  - **`GET /api/internal/avatar/purchases?user_id=&part_id=&bundle_id=&from=&to=&page=&size=`** → `value`:

    ```json
    {"content": [{"id": 812, "user_id": "u-123", "nickname": "달리는곰", "excluded": false,
                  "kind": "BUNDLE", "part_id": null, "bundle_id": 4, "item_name": "봄 나들이 한 벌",
                  "price": 50, "blue_spent": 10, "pink_spent": 40,
                  "granted_parts": [{"part_id": 44, "slot": "SHOES", "name": "흰 운동화"}],
                  "created_at": "2026-12-30T04:12:33Z"}],
     "page": 0, "size": 20, "total_elements": 1, "total_pages": 1, "first": true, "last": true}
    ```
    - 최신 먼저. 거르기는 모두 선택이다. `size` 기본 20·최대 100(넘으면 100 으로, 1 미만이면 20 으로 받는다).
    - **`part_id` 는 그 부위가 지급된 구매**다 — 낱개로 산 구매와, 그 부위를 받은 묶음 구매를 함께 준다(묶음으로 사면서 이미 가진 부위는 받지 않으므로 그 묶음 구매는 들지 않는다).
    - `kind`: `PART`(낱개) | `BUNDLE`(묶음). `item_name` 은 산 것의 한국어 이름. `granted_parts` = 그 구매로 받은 부위(낱개면 한 개). `price` 는 낸 다이아(묶음은 이미 가진 부위의 낱개 가격을 뺀 값), `pink_spent` 는 기록 그대로다(테스트 결제 핑크를 빼지 않는다).
    - `nickname` 은 유저 서비스가 주는 값 그대로다(탈퇴 유저는 익명 닉네임). 닉네임 조회가 실패하면 null 로 두고 목록은 응답한다.
  - **거절**(본문 `{code, message, value}`):

    | HTTP | code | message 키 | 언제 · `value` |
    |---|---|---|---|
    | 400 | `121102` | `error.avatar.request.invalid` | 날짜 형식(`YYYY-MM-DD` 가 아님)·숫자가 아닌 ID·쪽, 모르는 `slot` · `{field}` |
    | 400 | `121180` | `error.avatar.stats.period_incomplete` | `from`·`to` 중 하나만 줌 · `{field}`(빠진 쪽) |
    | 400 | `121181` | `error.avatar.stats.period_required` | 요약에 기간이 없음 · `{field}` |
    | 400 | `121182` | `error.avatar.stats.period_too_long` | 요약의 기간이 400일 초과 · `{max_days, days}` |

### notification-service (notification_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/push-campaigns` | 어드민 푸시 발송(전체/일부 유저) + 발송 이력. `POST`(`{title ≤100, body ≤500, action_url, target_type ALL\|USERS, user_ids}` — 이력 행 PENDING 커밋 후 비동기 발송, 표준 알림 파이프라인 `ADMIN_PUSH`) · `GET /` · `GET /{campaignId}`. 대상 없음 `140101` / 활성 유저 없음 `140102` / 캠페인 없음 `140103` | LUT-508 |

### stats-service (stats_db)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/stats/activity` | Redis `active:{KST날짜}` 활동 집합 수동 적재(스케줄러 00:20 대기 없이 배포 검증·누락 보정, 멱등). `POST /flush?date=YYYY-MM-DD` → `{date, flushed_rows, active_users, flushed_language_rows}` — LUT-900 부터 같은 날짜의 언어 집합(`active:lang:{날짜}:{언어}` → `user_daily_language`)도 함께 | LUT-598 · LUT-900 |
| `/api/internal/kpi` | KPI 스냅샷·코호트 조회 + 소급 재계산. `GET /daily?from&to` · `GET /retention?cohort_from&cohort_to[&source=REQUEST\|ATTENDANCE]` · `GET /revenue/cohorts?from_month&to_month` · `GET /signups/by-channel?from_month&to_month`(KST 월 × `signup_channel`, null→`unknown`, user_db 직접 집계 — 어드민 CAC 분모) · `POST /rebuild?from&to`(어제까지로 자르고 최대 400일, 넘으면 최근 400일만) | LUT-601 · LUT-602 · LUT-616 |
| `/api/internal/kpi/first-day-retention` | 첫날 행동별 리텐션(LUT-779) — `GET ?range=4w\|8w\|12w&platform=ALL\|IOS\|ANDROID\|WEB`(그룹 NOT_COMPLETED·SOLO·SOCIAL 의 D1·D7·D30 + D7 판정 `verdicts`, 허용값 밖 400 `100101`) · `POST /rebuild`(표를 비우고 처음부터). 집계는 00:50 KST 스케줄러, 상세 `docs/KPI_STATS.md` §3.8 | LUT-779 (2026-11-11) |
| `/api/internal/kpi/languages` | 언어별 사용자 수(LUT-900, 기본 5개 언어 밖 수요 측정 — 어드민 KPI 화면) — `GET ?from&to`(KST 날짜 양끝 포함·최대 400일, from>to 는 바꿔서, 400일 초과·형식 오류 400 `100101`, 누락 `100102`) → `{from, to, data_since, total_users, languages[{language, users, share, avg_dau, ui_language}], daily[{date, language, users}]}`. 언어 = 유효한 `X-Content-Language` 의 정규화 값(es·pt·zh-TW …), 없으면 화면 언어(ko·en·ja·ar, 중국어 간체 화면은 `zh-CN` 으로 기록 — LUT-918). `ui_language` = 5개 화면 언어(ko·en·ja·ar·zh-CN) 중 하나인가. 두 언어로 기록된 유저는 양쪽에 세어 `share` 합이 1 을 넘을 수 있다. `daily` 는 모든 날짜 × `languages` 의 언어(0 포함). 상세 `docs/KPI_STATS.md` §3.10 | LUT-900 (2026-12-03) |
| `/api/internal/mission-stats` | 미션 통계(LUT-790, 어드민 미션 통계 화면 LUT-791) — `GET /summary?from&to`(생성·완료·완료율·일별 추이·종류/수행 방식/카테고리별 표) · `GET /users?from&to[&page&size&sort&keyword]`(사용자별 완료 수·타이머 분·마지막 완료일 + 분포 1/2~4/5~9/10+). KST 날짜 양끝 포함·최대 400일, 완료 수는 KPI 미션 완료 수와 같은 SQL, 완료율은 예정일 기준(월간 리포트 정의). 형식·허용값 오류 400 `100101`. 상세 `docs/KPI_STATS.md` §3.9 | LUT-790 (2026-11-12) |
| `/api/internal/guild-stats` | 길드 주간 성과(어드민 길드 주간 성과 화면) — `GET /weekly[?week=YYYY-MM-DD]`. `week` 는 KST 날짜이고 그 날짜가 든 주(월~일)를 센다. 없으면 지난주, 아직 시작하지 않은 주·형식 오류는 400 `100101` → `{week_start, ref_date, week_complete, attribution_final, attribution_final_date, excluded_accounts{excluded_list, test, withdrawn}, total{…}, guilds[{…}]}`. 길드별 길드원·새 길드원·활동 길드원·7일/30일 출석·31일+ 재방문·주간 포인트·길드 미션 완료(그 주·30일)·데려온 가입과 전체 한 줄(사람은 중복 없이). 제외 목록·테스트 계정·탈퇴한 사람은 모든 값에서 빼고 뺀 수를 `excluded_accounts` 로 싣는다. 비율은 0~1 소수 넷째 자리, 분모 0 이면 null. `week_complete: false` 면 끝나지 않은 주, `attribution_final: false` 면 데려온 가입이 아직 늘 수 있다. 스냅샷 없이 요청 때 user·guild·mission·gamification DB 를 읽으며, SQL 레포의 운영 집계 스크립트 `guild_weekly_report` 와 같은 정의·같은 숫자다. 상세 `docs/KPI_STATS.md` §3.11 | 길드 주간 성과(2026-12) |

- 날짜는 ISO(`yyyy-MM-dd`), 월은 `yyyy-MM`. `from > to` 는 서로 바꿔 처리한다.
- **파라미터 오류는 400 (LUT-616)**: `StatsRequestExceptionHandler`(statsservice 패키지 한정 `HIGHEST_PRECEDENCE` 어드바이스) 가 형식 오류·enum 허용값 밖 → `100101`, 필수 파라미터 누락 → `100102` 로 응답한다. 이게 없으면 플랫폼 `RestExceptionHandler` 의 `Exception.class` 핸들러가 500(`000500`) 으로 바꾼다(`@WebMvcTest` 슬라이스엔 플랫폼 핸들러가 없어 테스트로는 안 보임).

### tower-service (tower_db, v1.1.5)

| 베이스 경로 | 용도 · 주요 엔드포인트 | 도입·변경 |
|---|---|---|
| `/api/internal/tower/floors` | 레벨업 탑 층 CRUD. `GET /`(전체, 비공개 포함, 층 번호 순) · `GET /{id}` · `POST /` · `PUT /{id}` · `DELETE /{id}` — 저장 규칙 7개(번호 중복·1층 입장 레벨·비로그인 허용 연속·공개 연속·입장 지점 마스크 안 등) 위반은 **400 `1501xx`**(`TowerExceptionHandler`), 없음 404 `150101`. LUT-835: 요청·응답에 `stairs_mask_url`(계단 영역 마스크 — 아바타가 닿으면 화면이 층 선택 시트를 연다. null = 그대로·빈 문자열 = 지움, 배경과 비율이 다르면 `150116`). `POST /images?kind=BACKGROUND\|MASK\|NPC\|NPC_MOTION`(multipart `file`, jpg·png·webp 15MB, 마스크는 PNG 만, NPC = 프로필 이미지 LUT-693, NPC_MOTION = NPC 움직이는 그림 시트 PNG·WebP 5MB LUT-864 — BGM·PIXEL 은 `150110`) → `{kind, url, width, height}` — url 은 절대 https 주소(prod CDN `tower/`, dev `https://dev.level-up-together.com:8443/uploads/tower/`)로 등록/수정 본문에 그대로 쓴다. 거절 `150110`·`150112`·`000012`. `POST /audio`(multipart `file`, mp3·aac·m4a 10MB, 헤더로 오디오 확인) → `{url, size_bytes, content_type}` — 등록/수정의 `bgm_url` 에 쓴다, 거절 `150113`. **공개 층은 `bgm_url` 필수**(`150114`). `POST /{id}/pixel-art {colors? 8~256, sharpness? 0~200}` = 픽셀 배경 재생성(보낸 값만 바꿈, 바로 대기 상태로 응답, 변환은 비동기, 층 없음 404 `150101`) | LUT-629 · LUT-635(이미지) · LUT-637(배경 음악) · LUT-727/728(픽셀아트) · LUT-835 · LUT-864 |
| `/api/internal/tower/floors/{floorId}/guide` | 층별 첫 방문 안내(층당 1행). `GET /` · `PUT / {enabled, npc_id, lines[](최대 5), show_mission_button, mission_button_label×5(zh 선택), reshow}` — 본문의 `reshow=true` 로 저장할 때만 버전을 올린다(다시 보여 주기). 거절 400 `150601`(NPC 없음·다른 층)·`150602`(2줄 초과)·`150603`(켰는데 문장 없음) | LUT-734 |
| `/api/internal/tower/floors/{floorId}/npcs` | 층별 NPC(층 주민) CRUD. `GET /`(비공개 포함, 정렬 순) · `POST /` · `PUT /{npcId}` · `DELETE /{npcId}` — 이름·상태 문구(선택)·대사 목록(1개 이상, 문장마다) 5개 언어(zh 선택, LUT-918), 프로필 이미지(`/images?kind=NPC`), 자리(배경 원본 픽셀), 공개. 층당 인원 제한 없음(LUT-836 — 예전 3명 제한 `150402` 는 없앴고 번호는 다시 쓰지 않는다). 거부 **400 `1504xx`**: 자리 배경 밖 `150403`(못 읽음 `150109`) · 대사 한 문장 160자 초과 `150404`(언어와 상관없이 유니코드 글자 수, LUT-751). 층 없음 404 `150101`, NPC 없음 404 `150401`. 수정은 다음 입장 스냅샷부터. **자동 말풍선**(LUT-732): `auto_bubble`·`bubble_interval_seconds`(5~60, 등록 때 비우면 10, 수정 때 비우면 그대로). **창 이미지·이동 링크**(LUT-733): `card{image_url, link{type SHOP_ITEM\|EVENT\|SUBSCRIPTION\|PATH, target_id, path}, link_label×5(zh 선택), starts_on, ends_on}` — 수정 때 없으면 그대로, 판매 중 아님·없는 이벤트 `150405`, 잘못된 앱 경로 `150406`, 기간 역전 `150407`. **움직이는 그림**(LUT-864): `motion{sheet_url, frames[], foot_x, foot_y, content_top, height, flip, play_mode, interval_seconds}` — 수정 때 없으면 그대로, `sheet_url` 이 비면 지움, 값 관계 오류 `150416`, 업로드 API 가 발급하지 않은 시트 `150417`. **구독자 전용**(LUT-882): `subscriber_only`·`locked_lines`(대체 대사, 대사와 같은 구조·길이 규칙 150404) — 수정 때 없으면 그대로, `locked_lines: []` = 비움(입장 스냅샷이 기본 문장을 쓴다). **산책 설정·걷기 그림**(LUT-879): `walk_motion`(걷는 동안의 그림 — `motion` 과 같은 모양·같은 검사 150416·150417, `sheet_url` 이 비면 지움) · `walk{enabled, range_type RADIUS\|MASK, radius 20~400, mask_url, speed 5~150, rest_min_seconds 0~60, rest_max_seconds 1~120, art_facing LEFT\|RIGHT}` — 수정 때 없으면 그대로, `walk` 는 있으면 통째로(빠진 값은 기본값 RADIUS·90·30·4~10초·LEFT), 응답의 `walk` 는 늘 채워서 준다. 켜진 설정에서 MASK 인데 마스크 없음·쉬는 시간 최소 > 최대 400 `150419`, 마스크 비율 불일치 400 `150420`(못 읽음 `150109`). | LUT-693 · LUT-732 · LUT-733 · LUT-751 · LUT-864 · LUT-879 · LUT-882 |
| `/api/internal/tower/npcs/{npcId}/entries` | NPC 수집함(LUT-760). `GET ?status=VISIBLE\|HIDDEN&reported&from&to&page&size`(KST 날짜, 최신 먼저, **이메일 포함** — 어드민 권한·감사 로그는 admin-service) · `GET /export`(전체, CSV 는 admin-service 가 만든다) · `PUT /{entryId}/status {status}`(숨기기/다시 공개 — 신고 3건 자동 숨김도 되살릴 수 있다) · `POST /seed {body}`(운영자 시드 글, 작성자 표시는 NPC 이름) · `DELETE /emails`(이메일 일괄 파기, 본문 유지 → `{purged_count}`). 입력 받기 **설정**은 NPC 등록·수정 요청의 `form` 객체(켬·본문 칸·문구×5(zh 선택)·최대 글자·로그인만·이메일·동의 문구·공개 방식·공개 영역 마스크 — 거부 400 `150408`·`150409`). NPC 없음 404 `150401`, 글 없음 404 `150415` | LUT-760 |
| `/api/internal/tower` (방문객) | 탑 방문객(비로그인) 운영. `GET /visitor-reports?page&size`(최신 먼저 — 신고자·방·방문객 번호·`visitor_tag`·마지막 입장 IP·기기 ID·User-Agent·사유·신고 시점 최근 원문 JSON) · `GET /visitor-sanctions?page&size` · `POST /visitor-sanctions {target_type IP\|DEVICE, target_value, sanction_type CHAT\|ENTRY, reason?, duration_minutes?, created_by?}`(기간 없으면 해제할 때까지, ENTRY 는 채팅도 막는다) · `DELETE /visitor-sanctions/{id}`(해제, 멱등, 이력 유지). 판정은 노드마다 30초 메모(저장한 노드는 즉시). 거부 400 `150505`, 없음 404 `150506`. 어드민 패스스루·화면은 후속 | LUT-705 |
| `/api/internal/tower/settings` | 탑 공통 설정. `GET /` · `PUT / {max_concurrent_users, npc_exposure_percent, auto_seat_floor}` — 동시 접속 상한(1 이상, null = 제한 없음, 대기열 LUT-701 판정 기준) · NPC 노출 유저 비율 0~100(A/B, 기본 100, **null 이면 바꾸지 않음**, LUT-693) · 자동 착석 지정 층(**없으면 바꾸지 않음** — 아래). 캐시 없이 읽어 저장 즉시 반영 | LUT-635 · LUT-693 · 자동 착석 지정 층(2026-12) |

- **`PUT /tower/settings` 에서 "값이 없음"의 뜻은 항목마다 다르다** — 한 화면이 한 항목만 저장할 때도 `max_concurrent_users` 는 지금 값을 함께 보내야 한다.

  | 항목 | 값이 없음(null·필드 없음) | 값이 있음 |
  |---|---|---|
  | `max_concurrent_users` | **제한 없음으로 바꾼다**(행 삭제) | 1 이상 — 그 값으로 |
  | `npc_exposure_percent` | 그대로 | 0~100 — 그 값으로 |
  | `auto_seat_floor` | 그대로 | 객체 — 그 안의 `floor_id` 로 바꾼다(`floor_id` null = 지정 해제) |

- **자동 착석 지정 층 `auto_seat_floor`** — 미션을 시작해 탑에 자동 착석하는 유저를 한 층에 모은다. 지정이 없으면 들어갈 수 있는 공개 층 중 사람이 가장 적은 층이다(어드민 화면의 "랜덤").
  - 요청: `"auto_seat_floor": {"floor_id": 12}` = 그 층으로 지정(층 **ID** — 층 번호는 바뀔 수 있다. 비공개 층도 받는다) · `"auto_seat_floor": {"floor_id": null}` = 지정 해제 · 필드가 없거나 `"auto_seat_floor": null` = 그대로(이 필드를 모르는 구 어드민의 저장이 지정을 지우지 않는다).
    `floor_id` 밖의 값은 무시하므로 조회 응답의 객체를 그대로 되돌려 보내도 된다. **패스스루 DTO 는 이 객체를 기본값으로 채우지 말 것** — 빈 객체 `{}` 는 `floor_id` 가 없어 지정 해제다.
  - 응답(`GET`·`PUT` 같음): `"auto_seat_floor": {"floor_id": 12, "floor_number": 1, "floor_name": "시작의 정원", "is_public": true}` 또는 `null`(지정 없음). `floor_name` 은 한국어 이름, `floor_number` 는 지금 번호.
    **`is_public: false`** = 지정은 남아 있지만 지금은 쓰이지 않는다(비공개 층에는 자동 착석하지 않는다 — 다시 공개하면 쓰인다). 화면이 이 값으로 경고한다.
  - 거절: `floor_id` 가 0 이하 → 400(요청 검증) · 없는 층 → **400 `150701`**(`error.tower.setting.auto_seat_floor_not_found`, 같은 요청의 다른 값도 저장하지 않는다).
  - 층 삭제(`DELETE /tower/floors/{id}`)는 그 층이 지정 층이어도 막지 않고 **지정을 함께 지운다**. 층을 비공개로 바꾸는 수정은 지정을 지우지 않는다.
  - 쓰이는 곳은 "미션 시작 → 자동 착석" 하나다. 지정 층에 들어갈 수 없는 유저(입장 레벨 부족)는 자동 착석을 건너뛰지 않고 사람이 가장 적은 층에 앉는다. 지정 층의 방이 다 차면 같은 층에 새 방을 연다(다른 층으로 넘기지 않는다). 직접 입장·방 이동·대기열·복귀는 이 값을 보지 않는다.

### 역방향 — MVP → Admin (`AdminInternalFeignClient`)

MVP 도 admin-service(`app.admin.api-url`) 의 내부 API 를 읽는다: `GET /api/internal/featured-content/{players,guilds,feeds}?category_id=`(추천 유저·길드·피드 ID) · `GET /api/internal/banners` · `GET /api/internal/banners/type/{bannerType}`. 호출처는 `HomeService`·`FeedQueryService`·`GuildQueryService`. 이 Feign 설정(`AdminInternalFeignConfig`)도 `AdminInternalApiKeyInterceptor` 로 `X-Internal-Api-Key` 를 붙인다(LUT-686, 키가 비면 생략).

### 참고 — `/api/internal` 밖의 "내부용" 경로

예전의 `DELETE /api/v1/bff/season/cache`(시즌 캐시 삭제)는 메서드 제한 없는 `permitAll` 이라 비로그인 누구나 호출할 수 있었고 호출처도 없어 **LUT-649(2026-10-30)에 엔드포인트와 permitAll 을 지웠다**. 운영에서 시즌 캐시를 비울 일이 생기면 `/api/internal/**` 아래(내부 키 보호)로 새로 만든다. 시즌 캐시는 어드민 시즌 변경 시 이미 evict 된다.

## 신고 처리 워크플로우 (Admin → MVP)

유저 신고는 admin-service 가 저장·심사하고, 조치(`ReportActionType`) 의 부수 효과만 MVP 내부 API 로 적용한다(`ContentReportAdminService.takeAction` — 외부 호출 실패 시 신고 처리 트랜잭션 전체 롤백).

| 단계 | 엔드포인트 | 처리 |
|---|---|---|
| 신고 접수 (User → MVP) | `POST /api/v1/reports` | `ReportService.createReport()` → admin-service `POST /api/admin/reports`(`AdminReportFeignClient`), `reportUnderReview` 캐시 evict |
| 신고 상태 확인 | `GET /api/v1/reports/check?targetType=&targetId=` | admin `GET /api/admin/reports/check` 결과를 `reportUnderReview` 캐시. 서킷브레이커 폴백은 `false` |
| **WARNING** (PR3) | `POST /api/internal/users/{userId}/warn-from-report` | `warning_count` +1. `suspension_threshold` 이상이면 카운트 리셋 후 `suspendFromReport` 로 자동 정지 전환 |
| **USER_SUSPENDED** (PR2) | `POST /api/internal/users/{userId}/suspend-from-report` | `suspension_count` +1. `permanent_ban_threshold` 이상이면 `PERMANENT_BAN`(`PERMANENTLY_BANNED`), 아니면 `duration_days` 일 `SUSPENSION`. 기존 활성 블랙리스트는 비활성화 |
| **CONTENT_DELETED** (PR1) | 대상 유형별 | `FEED` → `DELETE /api/internal/feeds/{id}` · `MISSION` → `DELETE /api/internal/missions/{id}` · `FEED_COMMENT` → `DELETE /api/internal/feed-comments/{commentId}` · `MISSION_COMMENT` → `DELETE /api/internal/mission-comments/{commentId}` · `GUILD` → `POST /api/internal/guilds/{guildId}/ban-from-report`(`is_banned`·`banned_at`·`banned_reason` 기록, 멤버·콘텐츠 후속 처리는 운영자 수동) · `GUILD_NOTICE` → `DELETE /api/internal/guilds/{guildId}/posts/{postId}`(soft, `target_guild_id` 필요) |

- 임계값·기간은 **요청 값**이다 — MVP 는 받은 값대로 판정하고, 현재 admin-service 상수는 경고 3회 → 30일 정지, 정지 누적 3회 → 영구강퇴(`UserWarningService`·`UserSuspensionService`).
- 길드 차단은 별도 조치 유형(`GUILD_BANNED`)이 아니라 `CONTENT_DELETED` + 대상 `GUILD` 다. `PROFILE_RESET` 조치는 신고 처리에서 MVP 를 호출하지 않으며, 프로필 이미지 초기화는 어드민 유저 관리의 `DELETE /api/internal/users/{userId}/profile-image` 로 따로 한다.

신고 처리 결과 알림은 MVP 내부에서 `NotificationService`로 발송 (`REPORT_WARNING_RECEIVED` / `REPORT_SUSPENDED` / `REPORT_PERMANENTLY_BANNED` — in-app 저장 + 실시간 + 푸시). 길드 차단·콘텐츠 삭제에는 신고 결과 알림이 없다.

1:1 문의 답변(`INQUIRY_REPLIED`)은 admin-service가 Redis Stream(`stream:app-push`)에 직접 발행 → MVP `AppPushMessageConsumer`가 소비 시점에 in-app 저장 + 유저 locale 재현지화 (QA-94).
