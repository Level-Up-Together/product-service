# 소셜 로그인 계정 라이프사이클 — 연동 해제 정합 (LUT-476/477)

회원 탈퇴와 소셜(apple/kakao/google) 연동 해제가 **양방향**으로 정합을 이루도록 하는 구조 정리.
코드는 dev/prod 동일하며 환경 차이는 **콘솔 등록·config 값**뿐이다.

## 1. 방향별 요약

| | 우리 → 소셜 (탈퇴 시 발신) | 소셜 → 우리 (수신 웹훅) |
|---|---|---|
| **Apple** | `/auth/revoke` — **App Store 5.1.1(v) 필수**. **구현 완료 (LUT-477)** — 로그인 code 교환으로 refresh token 확보·암호화 저장 후 탈퇴 시 revoke | S2S Notification — **구현·prod 등록 완료** (`POST /api/v1/oauth/apple/webhook`) |
| **Kakao** | 어드민 키 `POST /v1/user/unlink` — **구현 완료** (best-effort) | 연결 끊기 웹훅 + SSF — **구현·dev/prod 등록 완료** |
| **Google** | token revoke — **의도적 생략** (토큰 미저장, 필수 아님. 유저가 구글 계정 설정에서 자체 해제 가능) | RISC(Cross-Account Protection) — **선택사항, 미구현 결정** |

"탈퇴 시 애플에 알림을 줘야 한다"의 정확한 실체는 ① `/auth/revoke` 호출(발신)이고,
S2S Notification Endpoint는 ② 반대 방향(Apple→우리, 유저가 Apple ID 설정에서 연결 해제/계정 삭제 시 통지)이다.

## 2. 유저 매핑 — `users.provider_user_id` (V006)

웹훅에는 이메일 없이 **공급자 사용자 ID**(kakao 회원번호 / apple·google sub)만 오므로 매핑 컬럼이 필요하다.

- 저장 시점: **가입 시**(`SignupSessionData.providerUserId` → INSERT) + **로그인 시 백필**(`Oauth2Service.findExistingUser`)
- 컬럼 신설 전 가입자는 다음 로그인까지 null → 그 사이 수신된 웹훅은 매핑 실패로 **로그만 남긴다** (커버리지는 시간이 지나며 수렴)
- 조회: `UserRepository.findActiveByProviderAndProviderUserId` (인덱스 `idx_users_provider_user_id`)

## 3. 탈퇴 플로우 (발신)

`MyPageService.withdrawUser()` → `SocialUnlinkService.unlinkOnWithdrawal(user)`

어드민 즉시 탈퇴(`POST /api/internal/users/{userId}/withdraw` → `withdrawUserByAdmin`, LUT-584)도 같은 내부 `withdraw()` 를 타므로
unlink/revoke·전 기기 로그아웃이 동일하다. 차이는 `users.withdrawal_cooldown_exempt=true`(재가입 cool-down 면제)뿐.

- **전부 best-effort**: 예외를 삼키고 탈퇴는 계속 진행 (소셜 측 설정·수신 웹훅으로도 정합이 맞춰짐)
- kakao: `KakaoAdminFeignClient.unlink("KakaoAK {adminKey}", "user_id", 회원번호)` — 어드민 키/회원번호 미보유 시 스킵(로그)
- apple: 저장된 refresh token(AES) 복호화 → `AppleTokenService.revoke` (LUT-477). 토큰/client_id 미보유(구 클라이언트 로그인 유저)면 스킵(로그)
- google: 스킵 + 로그 (설계상 생략)

## 4. 수신 웹훅

### 4.1 Kakao — `KakaoWebhookController` (`/api/v1/oauth/kakao/webhook`)

| 엔드포인트 | 메서드 | 인증 | 처리 |
|---|---|---|---|
| `/unlink` | GET/POST | `Authorization: KakaoAK {adminKey}` + app_id 검증 | 연결 해제 → **탈퇴 처리** (`withdrawUser` 재사용, 멱등) |
| `/status` | POST (`application/secevent+jwt`) | SET(JWT) 서명·iss·aud 검증 | SSF 이벤트 분기 |

SSF 이벤트 매핑:
- `USER_UNLINKED` → 탈퇴 처리 (unlink 웹훅과 동일)
- `ACCOUNT_DISABLED` / `TOKENS_REVOKED` / `SESSIONS_REVOKED` / `CREDENTIAL_*` → **전 기기 로그아웃만** (탈퇴 아님)
- `ACCOUNT_ENABLED` 등 → no-op

### 4.2 Apple — `AppleWebhookController` (`POST /api/v1/oauth/apple/webhook`)

- 본문: `{"payload": "<JWS>"}` (방어적으로 `signedPayload` 키도 허용)
- 검증: Apple JWKS(https://appleid.apple.com/auth/keys, kid 캐시)로 RS256 서명 + `iss=https://appleid.apple.com` + exp
  + aud는 `app.oauth2.apple-webhook.audiences` **설정 시에만** 검증 (kakao appId null-스킵 관례)
- `events` 클레임은 이벤트 하나를 담은 **JSON 문자열**: `{"type","sub","event_time"}`
- `consent-revoked` / `account-delete` → sub 매핑 탈퇴 처리. `email-disabled/enabled` 등 → 로그만
- 위조/파싱 실패는 `000720` + `error.apple.webhook.*` 로 거부

### 4.3 보안 설정

- SecurityConfig permitAll: `/api/v1/oauth/kakao/webhook/**`(메서드 무제한), `POST /api/v1/oauth/apple/webhook`
  — 페이로드 자체 검증(어드민 키/SET/JWS)이 인증을 대신한다. `SecurityConfigPublicEndpointTest`에 가드 등록됨

## 5. 콘솔·config 등록 현황 (2026-09-08)

### 등록된 URL

| 대상 | prod | dev |
|---|---|---|
| Kakao 연결 끊기 (GET) | `https://api.level-up-together.com/api/v1/oauth/kakao/webhook/unlink` | `https://dev.level-up-together.com:8443/...` |
| Kakao SSF (POST, User Unlinked+Tokens Revoked) | `.../webhook/status` | `.../webhook/status` |
| Apple S2S | `https://api.level-up-together.com/api/v1/oauth/apple/webhook` | **등록 불가** |

- ⚠️ **Apple S2S는 443 포트만 허용** — dev(8443)는 콘솔이 거부한다("invalid Port '8443', Expected: 443").
  dev 검증은 단위 테스트(서명 검증 포함)로 갈음, 실동작 확인은 prod
- 카카오는 8443 포트 허용 (dev 등록 정상)
- 콘솔 위치: Kakao Developers > 앱 > 웹훅 / Apple Developer > Identifiers > App ID > Sign in with Apple 편집

### config (config-repository, `app.oauth2.*`)

```yaml
kakao-webhook:
  admin-key: "{cipher}..."   # 각 환경 config-server /encrypt 로 암호화 (prod 는 외부 접근 불가 — SSM 으로 lut-ec2-1 내부에서)
  rest-api-key: ...          # SSF aud 검증용
  app-id: "1380711"          # prod=1380711 / dev=1379072
apple-webhook:               # prod 만 (dev 는 Apple 등록 불가라 불필요)
  audiences:
    - com.level-up-together.prod
```

미설정 시 동작: admin-key 없으면 unlink 발신 스킵 + 웹훅 인증 실패, app-id/audiences 없으면 해당 검증만 생략.

## 6. Apple 탈퇴 revoke 상세 (LUT-477)

로그인 시 refresh token 을 미리 확보해 두었다가 탈퇴 시 `/auth/revoke` 를 호출하는 구조.
전 과정 **best-effort** — 어느 단계가 실패해도 로그인/탈퇴 자체는 막지 않는다.

### 로그인 시 캡처 (`Oauth2Service.captureAppleTokens`)

1. 클라이언트가 id_token 과 함께 **authorization code** 를 전달
   - 웹: 기존 콜백이 이미 code+id_token 을 서버로 보냄 — **프론트 변경 없음**
   - RN iOS: 네이티브 `authorizationCode` (redirect_uri 없이 교환)
   - RN Android: 웹 기반 SIWA code + 발급 시 redirect_uri (`authorization_code_redirect_uri`)
   - code 를 안 보내는 구 클라이언트는 그냥 로그인만 진행 (필드 optional — 하위호환)
2. client_id 는 **id_token 의 aud 에서 추출** — code 발급 주체(웹=서비스 ID, iOS=번들 ID)와 자동 일치
3. `AppleTokenService.exchangeRefreshToken`: SIWA 키로 서명한 client_secret(ES256 JWT, TTL 5분)로
   `POST /auth/token` 교환
4. refresh token 은 `CryptoUtils.encryptAes` 로 암호화해 `users.apple_refresh_token` 에,
   client_id 는 `users.apple_client_id` 에 저장 (V007). 신규 유저는 `SignupSessionData` 에 담아
   `completeSignup` 시 INSERT
5. 탈퇴 시: 복호화 → `POST /auth/revoke` → `withdraw()` 가 두 컬럼 모두 NULL 처리

### 자격증명 (config `app.oauth2.apple.*`)

```yaml
apple:              # dev/prod 동일 키 (SIWA 키는 팀 소속 — 모든 client_id 서명 가능)
  team-id: Z53YTTRR32
  key-id: ...                 # SIWA 서버 키(.p8) ID — 2026-12-29 새 키로 교체. APNs 키와 별개
  private-key: "{cipher}..."  # p8 base64 본문 한 줄 암호화
```

미설정이면 `AppleTokenService.isConfigured()=false` → 교환/revoke 전부 no-op (로그인·탈퇴 정상).

## 7. 알려진 한계·후속

1. **백필 전 유저**: provider_user_id 가 없는 유저의 웹훅은 처리 불가(로그만) — 로그인 백필로 자연 해소
2. **apple refresh token 없는 기존 유저**: LUT-477 배포 전 로그인만 한 유저는 탈퇴 시 revoke 스킵 —
   다음 apple 로그인 때 code 가 오면 자동 확보
3. **config push 가 반영되지 않을 때**: dev·prod config-server 의 설정 복사본은 `/tmp` 밖 전용 폴더(`basedir`)에 있고 `force-pull: true` 로 원격을 따라간다. 의심스러우면 config-server 레포 `CLAUDE.md` "설정 레포 복사본 위치" 절을 따라 확인한다
4. Google RISC 는 보안 강화가 필요해지면 별도 티켓으로 도입

## 8. 운영 점검 결과 — 카카오 unlink 는 prod 에서 한 번도 성공한 적이 없다 (LUT-561, 2026-10-14)

prod 로그 기준 `카카오 연결 해제 완료` 0건, 실패는 `[401 Unauthorized] ... {"msg":"no authentication key!","code":-401}`.
카카오가 `Authorization: KakaoAK …` 헤더를 인식하지 못한다는 뜻이라 **config 의 admin-key 값 자체**(복호화 결과에 `value=` 접두사·개행이
섞였거나 다른 앱의 키)가 의심된다 — 코드는 `trim()` + 형식(32자 hex) 경고만 추가했고(LUT-561), 값 교정은 config-repository 에서
재암호화해야 한다(prod 는 SSM 으로 lut-ec2-1 내부 `/encrypt`). 확인 방법: 탈퇴 후 로그에 `카카오 연결 해제 완료` 가 찍히는지.
2026-12-29 에 dev·prod 의 admin-key 를 새 키로 교체했다(config-repository). 교체 뒤 unlink 가 성공하는지는 확인 필요.

탈퇴 시 **기기 쪽** 소셜 SDK 세션 정리는 RN 이 맡는다(LUT-561): `useAuth.logout({unlinkSocial})` → `clearSocialSessions` —
탈퇴면 카카오 `unlink()`, 그 외 로그아웃은 카카오 `logout()`, 구글은 `signOut()`. 카카오 SDK 는 토큰을 기기에 영구 보관하므로 서버 세션만
지우면 탈퇴 뒤에도 이전 카카오 세션이 남는다. 서버는 어떤 경로로도 WITHDRAWN 유저에게 토큰을 발급하지 않는다
(`Oauth2Service.findExistingUser` — 활성 계정만 조회, 탈퇴 이력은 cool-down 판정: `app.user.withdrawal.cool-down-days` 기본 7일,
기간 중 같은 이메일+provider 재가입은 `030001`. 최신 탈퇴 행이 `withdrawal_cooldown_exempt=true`(어드민 즉시 탈퇴, LUT-584)면 면제.
수신 웹훅 탈퇴는 `withdrawUser` 경로라 cool-down 이 적용된다).
