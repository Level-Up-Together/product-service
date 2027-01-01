# ADR-010: Internal API Authentication with Shared Secret and ALB Source Restriction

**Date:** 2026-12-08 (사후 기록)
**Status:** Accepted (Implemented — 사후 기록, 결정은 LUT-244 2026-07-18. 확장: LUT-605 2026-10-24 · LUT-686 2026-10-30 · LUT-673 2026-11-02)
**Deciders:** Backend Team

## Context

product-service 와 admin-service 는 서로의 HTTP API 를 부른다.

- admin-service → product-service: `/api/internal/**` (2027-01-01 기준 베이스 경로 59개, `docs/INTERNAL_API.md`). 어드민 화면의 거의 모든 조회·수정이 이 경로를 지난다.
- product-service → admin-service: 유저 1:1 문의 `/api/v1/inquiries/**`, 신고 등록·검토 확인, admin 의 `/api/internal/**`.
- 운영자 수동 호출: KPI 소급(`/api/internal/kpi/rebuild`)·활동 flush·구독 reconcile·백필 API.

이 경로들은 유저 JWT 가 없다. 그래서 `SecurityConfig` 가 `/api/internal/**` 를 `permitAll` 로 둔다. 신원은 `X-Admin-Id`·`X-User-Id` 같은 헤더로만 전달된다.

### 드러난 문제

| 시점 | 티켓 | 문제 |
|---|---|---|
| 2026-07-18 | LUT-244 | 내부 API 가 `permitAll` + 네트워크 격리에만 기대고 있었다. dev 는 공인망에 노출돼 누구나 부를 수 있었다 |
| 2026-10-24 | LUT-605 | 액추에이터(운영 base-path `/showmethemoney`)도 `permitAll` 이고 노출이 `*` 였다. 운영 `/env`·`/beans`·`/heapdump` 가 인증 없이 열려 있었다 |
| 2026-10-28 | LUT-622 (admin) | admin 의 IP 허용 목록에 첫 행을 넣자 ALB 헬스체크와 공개 API 가 403 이 됐다. 빈 목록은 "전부 허용"이었고, 헬스체크 경로가 예외에 없었다 |
| 2026-10-30 | LUT-686 | admin 의 product 전용 경로는 IP 허용 목록(비면 전부 허용)에만 기댔다. 누구나 `X-User-Id` 만 바꿔 남의 1:1 문의를 읽고 쓸 수 있었다 |
| 2026-11-02 | LUT-673 | 운영 `/api/internal/**` 는 product·admin 모두 공개 도메인으로 닿았다. 공유 키 필터 하나에만 기대고 있었다 |

### 요구사항

- 네트워크 구성과 상관없이 앱 단에서 막을 것 (dev 는 ALB 가 없다).
- 기존 호출자(admin Feign·운영자 스크립트·Prometheus 스크레이퍼)가 쉽게 붙일 수 있을 것.
- 설정을 먼저 배포하지 않아도 무중단으로 켤 수 있을 것.
- 운영은 한 겹 더 막을 것.

## Decision

**공유 시크릿 헤더 `X-Internal-Api-Key` 를 양방향 서비스 호출의 인증으로 쓴다. 운영은 ALB 가 내부 경로의 출발지를 우리 EC2 로 한 번 더 제한한다.**

```
 admin-service ──Feign + X-Internal-Api-Key──▶ ALB ─(규칙 7: EC2 EIP 출발만)─▶ product InternalApiKeyFilter ─▶ /api/internal/**
 product       ──Feign + X-Internal-Api-Key──▶ ALB ─(규칙 8: EC2 EIP 출발만)─▶ admin   ProductCallKeyFilter  ─▶ 문의·신고·/api/internal/**
 그 밖의 출발지 ─────────────────────────────▶ ALB ─(규칙 9: 경로만 보고 404)
 운영자        ── SSH → 서버 안 https://localhost:8443 + 키
```

### 1. product 의 키 필터 (LUT-244)

- `global/security/InternalApiKeyFilter` 가 `/api/internal/**` 에 키를 요구한다. 설정 키는 `app.security.internal-api.key` 다.
- `SecurityConfig` 가 이 필터를 `JwtAuthenticationFilter` 앞에 둔다. JWT 해석 전에 끊는다.
- 비교는 `MessageDigest.isEqual` 상수시간 비교다. 타이밍 공격을 막는다.
- 실패하면 401 과 `{code: "000401"}` 를 준다.
- 키가 비어 있으면 검사를 건너뛴다(fail-open). 설정을 먼저 배포하지 않아도 되고, 키를 넣은 환경부터 방어가 켜진다.
- 키 값은 config-repository 에 `{cipher}` 암호문으로 둔다(dev·prod 모두).
- 필터는 `@Profile("!test")` 다. 컨트롤러 테스트는 영향이 없다.

### 2. 액추에이터도 같은 키 (LUT-605)

- 같은 필터가 `{management.endpoints.web.base-path}/**` 도 막는다. `/health`(와 그 하위)만 공개로 둔다 — ALB 헬스체크와 배포 스크립트가 부른다.
- 키는 헤더 또는 **HTTP Basic 의 비밀번호**(사용자명 무관)로 받는다. Prometheus·Grafana Alloy 스크레이퍼가 커스텀 헤더를 못 붙이는 경우가 있어서다. 플랫폼 `JwtAuthenticationFilter` 는 `Bearer` 만 보므로 충돌하지 않는다.
- 경로는 디스패처와 같은 방식으로 정규화해 비교한다(`UrlPathHelper`, 중복 슬래시 축약). `%`·`;`·`..`·역슬래시가 섞인 보호 접두사 요청은 해석과 상관없이 키를 요구한다(fail-closed, `51fe5140`).
- 노출 자체도 줄였다. product 설정의 `management.endpoints.web.exposure.include` 는 `health,info,prometheus` 다(dev 2026-10-30 LUT-675, prod 2026-11-03 v1.1.4 설정 `1d8d138`). 공개 `/health` 는 상세를 숨긴다(LUT-672).
- admin-service 도 같은 방식의 `ActuatorKeyFilter` 를 둔다(LUT-625, 2026-10-28).

### 3. product → admin 도 같은 키 (LUT-686)

- product 의 `global/feign/admin/AdminInternalApiKeyInterceptor` 가 admin 을 부르는 Feign 설정 3개(`AdminFeignConfig`·`ReportFeignConfig`·`AdminInternalFeignConfig`)에서 `@Bean` 으로 등록된다.
- admin 의 `ProductCallKeyFilter` 가 그 경로에서 키를 요구한다. admin 이 product 를 부를 때 쓰는 `app.mvp.internal-api-key` 와 같은 값이라 새 설정이 필요 없다.
- 키로 보호되는 경로는 admin 의 IP 허용 목록 검사에서 뺀다. IP 목록은 사람(관리자)용이다. 첫 행이 들어가는 순간 product 호출이 막혔던 LUT-622 사고를 되풀이하지 않는다.
- 이 Feign 설정 클래스에는 `@Configuration` 을 붙이지 않는다(LUT-571). 붙이면 인터셉터가 카카오·구글 같은 외부 호출에도 전역 적용돼 내부 키가 밖으로 나간다. `FeignClientConfigIsolationTest`·`FeignClientConfigScopeIntegrationTest` 가 막는다.

### 4. 운영 ALB 출발지 제한 (LUT-673)

- infra `alb.tf` 의 리스너 규칙 3개다.
  - 규칙 7: `api` 호스트 + 내부 경로 + EC2 EIP 2개 출발 → product 타깃 그룹.
  - 규칙 8: `admin-api` 호스트 + 내부 경로 + EC2 EIP 2개 출발 → admin 타깃 그룹. admin 은 ec2-2 에서 돌지만, 인스턴스를 옮겨도 되게 둘 다 허용한다.
  - 규칙 9: 내부 경로면 **호스트와 상관없이** 고정 404.
- 차단 규칙에 Host 조건을 두지 않는다. Host 헤더를 ALB DNS 이름 같은 다른 값으로 보내면 호스트 규칙을 모두 비켜 기본 액션(product)으로 흘러 들어가기 때문이다(보안 리뷰 지적).
- 401 이 아니라 404 를 준다. 경로가 있다는 사실도 드러내지 않는다.
- dev(홈 서버)는 ALB 가 없다. 키 필터만으로 막는다.
- 운영자 수동 호출은 SSH 로 서버에 들어가 `https://localhost:8443` 에 키를 붙여 부른다. 노트북에서 공개 도메인으로 부르면 404 가 정상이다.

### 5. 배포 순서

- 키를 보내는 쪽을 먼저 배포하고, 키를 요구하는 쪽을 나중에 배포한다. LUT-686 은 product(키 전송) → admin(키 요구) 순서였다.

## Consequences

### Positive

- **네트워크와 무관한 방어**: dev 처럼 공인망에 노출된 환경도 키 없이는 못 부른다.
- **운영은 두 겹**: 키가 새도 EC2 밖에서는 ALB 에서 끝난다. ALB 규칙이 잘못돼도 키가 남는다.
- **붙이기 쉽다**: Feign 인터셉터 하나, 스크립트는 헤더 하나, 스크레이퍼는 Basic 인증이면 된다.
- **무중단 도입**: fail-open 덕분에 설정·코드 배포 순서를 맞추지 않아도 됐다.

### Negative

- **공유 키 하나**: product·admin·운영자·스크레이퍼가 같은 키를 쓴다. 호출자를 구분하지 못하고, 하나가 새면 전부 바꿔야 한다.
- **로테이션 절차가 수동이다**: config-repository 암호문을 바꾸고 양쪽 서비스를 재기동해야 한다. 그사이 짧은 불일치 구간이 생긴다.
- **fail-open 위험**: 키 설정이 빠진 채 배포되면 조용히 열린다. 에러가 나지 않는다.
- **신원은 여전히 헤더**: `X-Admin-Id`·`X-User-Id` 는 키를 가진 호출자가 마음대로 넣을 수 있다. 키가 곧 신뢰의 경계다.
- **EIP 결합**: 서비스를 EC2 밖(컨테이너 등)으로 옮기면 규칙 7·8 의 출발 IP 를 같이 바꿔야 한다.

### Risks & Mitigations

| Risk | Mitigation |
|---|---|
| 키 미설정 배포로 조용히 열림 | 환경별 config 에 키가 있는지 배포 전에 확인. 운영에서 노트북 → 공개 도메인 호출이 404 인지 확인(LUT-673 적용 뒤 확인 절차) |
| Feign 인터셉터가 외부 호출에 섞임 | Feign 설정에 `@Configuration` 금지 + 격리 테스트 2개(LUT-571) |
| 경로 표기 우회(`%65nv`, `;`, `..`) | 정규화 비교 + 의심 표기는 무조건 키 요구 |
| IP 허용 목록 첫 행이 서비스 호출을 막음 | 키 보호 경로를 IP 검사에서 제외(LUT-686), 헬스체크·공개 API 예외(LUT-622) |
| Host 헤더 조작으로 ALB 규칙 우회 | 차단 규칙은 Host 조건 없이 경로만 본다 |

## Alternatives Considered

> 당시 티켓에 비교 기록이 남은 것은 LUT-673 의 "출발 IP 제한" 선택(유저 결정 (c), 2026-11-02)뿐이다. 나머지는 이 ADR 작성 시점에 정리했다.

### 1. IP 허용 목록만

- **Pros**: 코드 변경이 적다.
- **Cons**: dev 처럼 출발지가 고정되지 않는 환경에 맞지 않는다. admin 의 목록은 "비면 전부 허용"이라 초기 설정 전에 열려 있었고, 첫 행을 넣자 헬스체크가 막혔다(LUT-622).
- **Rejected**: 앱 단 인증이 있어야 한다. 운영에서는 ALB 출발지 제한으로 보조 수단으로만 쓴다.

### 2. VPC 내부 신뢰만

- **Cons**: 내부 경로가 공개 도메인으로 닿고 있었다(LUT-673). dev 는 VPC 가 없다.
- **Rejected**

### 3. mTLS (서비스 인증서)

- **Pros**: 호출자별 신원, 키 유출에 강하다.
- **Cons**: 인증서 발급·갱신·배포 체계가 필요하다. ALB 에서 TLS 가 끝나는 지금 구조에 맞지 않는다.
- **Not chosen**: 서비스 2개 규모에 비해 운영 비용이 크다.

### 4. 서비스용 JWT (짧은 수명 토큰)

- **Pros**: 만료·호출자 구분·범위 제한이 가능하다.
- **Cons**: 발급자·키 배포·검증 코드가 양쪽에 필요하다. 스크레이퍼·운영자 스크립트가 쓰기 어렵다.
- **Not chosen**: 지금은 공유 키 + ALB 제한으로 충분하다. 호출자가 늘면 다시 본다.

## Future Considerations

- 호출자별 키 분리(admin·운영자·스크레이퍼)와 키 로테이션 절차 문서화 ❓ 미착수
- 키 미설정을 기동 시 경고하거나, prod 프로필에서는 fail-closed 로 바꾸는 방안 ❓ 미착수
- MSA 전환 때 API Gateway 의 서비스 인증으로 옮길 수 있다(ADR-006 Phase 5)

## References

- `service/src/main/java/io/pinkspider/global/security/InternalApiKeyFilter.java` · 테스트 `InternalApiKeyFilterTest`
- `service/src/main/java/io/pinkspider/global/config/SecurityConfig.java` — `/api/internal/**` permitAll, 필터 순서
- `service/src/main/java/io/pinkspider/global/feign/admin/AdminInternalApiKeyInterceptor.java`, `AdminInternalFeignConfig.java` · notice `AdminFeignConfig` · support `ReportFeignConfig`
- admin-service `global/security/ProductCallKeyFilter.java`(LUT-686) · `ActuatorKeyFilter.java`(LUT-625)
- infra `level-up-together-infra/alb.tf` — `product_internal_allow`·`admin_internal_allow`·`internal_block`(LUT-673)
- 커밋: `8869cf4a` (LUT-244, 2026-07-18) · `214d1e81`·`51fe5140` (LUT-605, 2026-10-24) · `2648c81d` (LUT-686, 2026-10-30) · infra `4d828c8`·`42c1d6e` (LUT-673, 2026-11-02)
- `docs/INTERNAL_API.md` — 인증 절·경로 목록 · CLAUDE.md "Internal API (Admin Backend ↔ MVP)"

## Related ADRs

- [ADR-006: MSA Architecture and Admin Service Strategy](ADR-006-MSA%20Architecture%20and%20Admin%20Service%20Strategy-20260212.md) — admin-service 분리, Feign 기반 내부 API
- [ADR-004: BFF API Aggregation Strategy](ADR-004-BFF%20%28Backend%20for%20Frontend%29%20API%20Aggregation%20Strategy-20260130.md)
