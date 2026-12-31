package io.pinkspider.global.config;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.pinkspider.global.security.AuthEntryPointJwt;
import io.pinkspider.global.security.InternalApiKeyFilter;
import io.pinkspider.global.security.JwtAuthenticationFilter;
import io.pinkspider.global.security.JwtUtil;
import io.pinkspider.global.security.OAuth2Properties;
import io.pinkspider.global.security.TokenBlacklistChecker;
import io.pinkspider.global.security.UserExistenceChecker;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/**
 * SecurityConfig 의 경로 인가 규칙 회귀 가드.
 *
 * <p><b>왜 별도 테스트가 필요한가</b> — 이 저장소의 컨트롤러 테스트는 전부 {@code ControllerTestConfig} 를 import 하고, 그 안의
 * 테스트용 필터체인이 {@code anyRequest().permitAll()} 로 시큐리티를 통째로 끈다. 게다가 {@link SecurityConfig} 자체가
 * {@code @Profile("!test")} 라 {@code @ActiveProfiles("test")} 인 슬라이스 테스트에는 아예 올라오지 않는다. 즉 <b>컨트롤러
 * 테스트는 구조적으로 경로 인가 규칙을 검증할 수 없다.</b>
 *
 * <p>LUT-350 이 이 구멍에 빠졌다. 컨트롤러를 {@code @CurrentUser(required = false)} 로 열고 "비로그인 열람" 테스트까지 통과했지만,
 * 그 앞단 필터체인에 permitAll 을 추가하지 않아 개발서버에서는 계속 401 이 났다. {@code @CurrentUser} 는 argument resolver 라
 * 필터체인을 통과한 뒤에야 동작한다 — 비로그인 허용은 <b>필터(permitAll) + resolver(required=false)</b> 두 짝이 맞아야 완성된다.
 *
 * <p>그래서 이 테스트는 실제 {@link SecurityConfig} 만 올려 익명 요청의 인가 결과를 본다. 컨트롤러는 하나도 등록하지 않는다 — 보려는 것은 핸들러
 * 동작이 아니라 인가 판정뿐이다. 차단되면 {@link AuthEntryPointJwt} 가 401 을 쓰고, 허용되면 핸들러가 없으니 404 가 난다. 그래서 단언은 "401
 * 인가 아닌가"로 충분하다.
 */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(
        classes = {SecurityConfig.class, SecurityConfigPublicEndpointTest.SecurityTestBeans.class})
@ActiveProfiles("security-guard") // "test" 가 아니어야 @Profile("!test") 인 SecurityConfig 가 로드된다
@TestPropertySource(
        properties = {
            "management.endpoints.web.base-path=/actuator",
            "app.security.internal-api.key="
        })
class SecurityConfigPublicEndpointTest {

    @Autowired private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    /**
     * 비로그인 열람을 허용해야 하는 GET 경로 (browse-first).
     *
     * <p>SecurityConfig 의 "Browse-first" 블록과 짝을 이룬다. 여기서 빠지면 LUT-350 처럼 조용히 401 로 돌아간다.
     */
    @ParameterizedTest(name = "익명 GET 허용: {0}")
    @ValueSource(
            strings = {
                "/api/v1/bff/home",
                "/api/v1/bff/home/mvp",
                "/api/v1/bff/guild/list",
                "/api/v1/bff/guild/1",
                "/api/v1/bff/season/current", // LUT-804: 시즌 상세 — 웹 서버가 방문자에게 미리 그린다
                "/api/v1/bff/season/1", // LUT-804
                "/api/v1/feeds/public",
                "/api/v1/feeds/1",
                "/api/v1/feeds/1/comments",
                "/api/v1/feeds/search",
                "/api/v1/feeds/category/DAILY",
                "/api/v1/feeds/user/user-1",
                "/api/v1/guilds/public",
                "/api/v1/guilds/ranking", // LUT-483
                "/api/v1/guilds/search",
                "/api/v1/guilds/1",
                "/api/v1/guilds/1/posts",
                "/api/v1/guilds/1/members",
                "/api/v1/guild-invite-links/ABC123", // LUT-519: 비로그인 초대 링크 미리보기
                "/api/v1/mission-categories",
                "/api/v1/mypage/profile/user-1",
                "/api/v1/missions/executions/weekly/user-1",
                "/api/v1/mypage/nickname/check",
                "/api/v1/notices",
                "/api/v1/notices/1",
                "/api/v1/rankings",
                "/api/v1/rankings/missions",
                "/api/v1/rankings/level",
                "/api/v1/tower/floors", // LUT-629
                "/api/v1/tower/instances/1/presence", // LUT-631
                "/api/v1/tower/instances/1/mission-translations", // LUT-1006
                "/api/v1/tower/instances/1/chat", // LUT-633
                "/api/v1/tower/chat/reactions", // LUT-633
                "/api/v1/tower/queue/t-1", // LUT-701
                "/api/v1/tower/floors/1/instances", // LUT-738
                "/api/v1/tower/npcs/1/entries/random", // LUT-760
                "/api/v1/shop-items", // LUT-350
                "/api/v1/avatars/user-1", // 남의 아바타 — 비로그인 프로필에서도 그린다
                "/api/v1/avatar/catalog", // 아바타 상점 목록 — 비로그인은 구경만 한다
                "/api/v1/diamond-bundles", // LUT-356
                "/api/v1/support/inquiries/types" // 비로그인 문의 접수 폼의 문의 유형
            })
    void 익명_GET_은_401_이_아니어야_한다(String path) throws Exception {
        int status = mockMvc.perform(get(path)).andReturn().getResponse().getStatus();

        Assertions.assertThat(status)
                .as("%s 는 비로그인 열람이 허용돼야 한다 (SecurityConfig permitAll 누락 의심)", path)
                .isNotEqualTo(401);
    }

    /**
     * 반드시 인증을 요구해야 하는 경로 — 실수로 열리는 방향을 막는다.
     *
     * <p>QA-201 선례: {@code /api/v1/guilds/{guildId}} permitAll 패턴이 리터럴 "my" 를 매칭해 {@code
     * /api/v1/guilds/my} 가 인증 없이 뚫렸다. 공개 경로를 추가할 때 인접한 개인 데이터 경로가 같이 열리지 않는지 이 목록이 잡아낸다.
     */
    @ParameterizedTest(name = "익명 GET 차단: {0}")
    @ValueSource(
            strings = {
                "/api/v1/guilds/my",
                "/api/v1/guilds/1/invite-link", // LUT-519: 초대 링크 조회는 길드원(인증) 전용
                "/api/v1/rankings/my",
                "/api/v1/rankings/nearby",
                "/api/v1/rankings/friends", // LUT-833: 친구 랭킹은 로그인 유저만 — 랭킹 공개 GET 이 새지 않는지
                "/api/v1/mypage/profile",
                "/api/v1/diamonds/balance",
                "/api/v1/diamonds/me", // LUT-356: 잔액은 개인 데이터 — 묶음상품 permitAll 이 새지 않는지
                "/api/v1/tower/me", // LUT-713: 내 자리는 로그인 유저만 — 탑 공개 GET 이 새지 않는지
                // 내 아바타는 로그인 유저만 — 남의 아바타(/avatars/{userId}) 공개 GET 이 새지 않는지
                "/api/v1/avatar/me",
                // LUT-887: 받은 선물은 개인 데이터 — 상점 목록 공개 GET 이 새지 않는지
                "/api/v1/shop/gifts/received/unopened",
                // 내 문의 목록·상세는 로그인 유저만 — 문의 유형 GET·접수 POST 공개가 새지 않는지
                "/api/v1/support/inquiries",
                "/api/v1/support/inquiries/1"
            })
    void 익명_GET_은_401_이어야_한다(String path) throws Exception {
        int status = mockMvc.perform(get(path)).andReturn().getResponse().getStatus();

        Assertions.assertThat(status).as("%s 는 인증이 필요한 개인 데이터 경로다", path).isEqualTo(401);
    }

    /** LUT-350: 목록은 열되 구매는 잠근다. GET 한정 permitAll 이 POST 로 새지 않는지 확인한다. */
    @ParameterizedTest(name = "익명 POST 차단: {0}")
    @ValueSource(
            strings = {
                "/api/v1/shop-items/1/purchase",
                "/api/v1/guild-invite-links/ABC123/join", // LUT-519: 초대 링크 합류는 로그인 필수
                "/api/v1/subscriptions/verify", // LUT-451: 영수증 검증은 로그인 필수 — 웹훅 permitAll 이 새지 않는지
                "/api/v1/shop/gifts", // LUT-887: 선물 보내기는 로그인 필수
                "/api/v1/shop/gifts/1/open" // LUT-887: 선물 열기는 받는 사람(로그인) 전용
            })
    void 익명_POST_는_401_이어야_한다(String path) throws Exception {
        int status = mockMvc.perform(post(path)).andReturn().getResponse().getStatus();

        Assertions.assertThat(status).as("%s 는 로그인 필수다", path).isEqualTo(401);
    }

    /**
     * LUT-649: 비로그인으로 열려 있던 시즌 캐시 삭제(DELETE /api/v1/bff/season/cache)를 지웠다. 엔드포인트가 없어도 permitAll 이
     * 남아 있으면 404, 지워졌으면 401 이다 — 다시 열리지 않는지 본다.
     */
    @ParameterizedTest(name = "익명 DELETE 차단: {0}")
    @ValueSource(strings = {"/api/v1/bff/season/cache"})
    void 익명_DELETE_는_401_이어야_한다(String path) throws Exception {
        int status = mockMvc.perform(delete(path)).andReturn().getResponse().getStatus();

        Assertions.assertThat(status).as("%s 는 비로그인으로 열리면 안 된다", path).isEqualTo(401);
    }

    /**
     * LUT-452: 스토어 구독 웹훅 — 스토어 서버가 JWT 없이 호출한다. Apple 은 JWS 서명 검증, Google 은 Play API 재조회가 인증을 대신하므로
     * 필터체인에서는 열려 있어야 한다.
     */
    @ParameterizedTest(name = "익명 POST 허용(웹훅): {0}")
    @ValueSource(
            strings = {
                "/api/v1/webhooks/subscriptions/apple",
                "/api/v1/webhooks/subscriptions/google",
                // LUT-476: 소셜 연결 해제 웹훅 — kakao 는 어드민 키/SET, apple 은 JWS 가 인증을 대신
                "/api/v1/oauth/kakao/webhook/unlink",
                "/api/v1/oauth/apple/webhook"
            })
    void 웹훅_익명_POST_는_401_이_아니어야_한다(String path) throws Exception {
        int status = mockMvc.perform(post(path)).andReturn().getResponse().getStatus();

        Assertions.assertThat(status)
                .as("%s 는 스토어 서버 호출 경로다 (SecurityConfig permitAll 누락 의심)", path)
                .isNotEqualTo(401);
    }

    /**
     * SecurityConfig 가 요구하는 협력 빈들.
     *
     * <p>JwtAuthenticationFilter 는 실물을 쓴다 — 토큰 없는 요청은 아무것도 하지 않고 체인을 통과시키므로 익명 경로 판정을 그대로 재현한다.
     * 모킹하면 doFilter 가 체인을 이어주지 않아 요청이 필터에서 멈춰 테스트가 무의미해진다.
     */
    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    static class SecurityTestBeans {

        @Bean
        static PropertySourcesPlaceholderConfigurer propertySourcesPlaceholderConfigurer() {
            return new PropertySourcesPlaceholderConfigurer();
        }

        @Bean
        AuthEntryPointJwt authEntryPointJwt() {
            return new AuthEntryPointJwt();
        }

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter() {
            return new JwtAuthenticationFilter(
                    Mockito.mock(JwtUtil.class),
                    Mockito.mock(TokenBlacklistChecker.class),
                    Mockito.mock(UserExistenceChecker.class));
        }

        @Bean
        InternalApiKeyFilter internalApiKeyFilter() {
            return new InternalApiKeyFilter("");
        }

        @Bean
        OAuth2Properties oAuth2Properties() {
            return new OAuth2Properties();
        }
    }

    /** LUT-630: 탑 입장·퇴장은 방문객(비로그인)도 허용 층에 한해 들어온다 — 층 판정은 서비스 몫이라 필터는 열려 있어야 한다 */
    @ParameterizedTest(name = "탑 익명 POST 허용: {0}")
    @ValueSource(
            strings = {
                "/api/v1/tower/floors/1/enter",
                "/api/v1/tower/leave",
                "/api/v1/tower/instances/1/chat", // LUT-633
                "/api/v1/tower/instances/1/reactions", // LUT-633
                "/api/v1/tower/instances/1/move-in", // LUT-738
                "/api/v1/tower/npcs/1/entries", // LUT-760
                "/api/v1/tower/npcs/entries/1/reports", // LUT-760
                "/api/v1/translations" // LUT-894: 채팅 묶음 번역 — 탑 방문객(visitor_key)도 부른다
            })
    void 탑_익명_POST_는_401_이_아니어야_한다(String path) throws Exception {
        int status = mockMvc.perform(post(path)).andReturn().getResponse().getStatus();
        Assertions.assertThat(status)
                .as("%s 는 방문객(비로그인) 입장/퇴장이 허용돼야 한다 (LUT-630 permitAll POST 누락 의심)", path)
                .isNotEqualTo(401);
    }

    /**
     * 고객 문의 접수는 비로그인도 한다 — 로그인하지 못하는 계정 문제로 문의하는 사람이 있다. 이메일 필수·횟수 제한은 서비스가 본다(400 {@code
     * 000301}·429 {@code 000302}).
     */
    @Test
    void 문의_접수_익명_POST_는_401_이_아니어야_한다() throws Exception {
        int status =
                mockMvc.perform(post("/api/v1/support/inquiries"))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        Assertions.assertThat(status)
                .as("비로그인 문의 접수가 허용돼야 한다 (SecurityConfig permitAll POST 누락 의심)")
                .isNotEqualTo(401);
    }

    /** LUT-701: 대기 그만하기 — 방문객도 줄을 서므로 DELETE 도 열려 있어야 한다(표 = 본인 확인) */
    @Test
    void 탑_대기열_익명_DELETE_는_401_이_아니어야_한다() throws Exception {
        int status =
                mockMvc.perform(delete("/api/v1/tower/queue/t-1"))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        Assertions.assertThat(status).isNotEqualTo(401);
    }

    /**
     * LUT-705: 방문객(토큰 없음)이 보낸 미션 시작은 서버가 거부해야 한다 — 클라이언트 가드만으로는 우회된다. 방문객 신고도 로그인 유저만 보낸다(탑 채팅· 리액션
     * permitAll 과 같은 {@code /instances/*} 아래라 인접 경로가 같이 열리지 않는지 본다).
     */
    @ParameterizedTest(name = "익명 쓰기 차단: {0}")
    @ValueSource(
            strings = {
                "/api/v1/missions/1/executions/start",
                "/api/v1/missions/1/executions/2026-11-04/start",
                "/api/v1/missions/1/start"
            })
    void 방문객_미션_시작은_401(String path) throws Exception {
        int status =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .patch(path))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        Assertions.assertThat(status).as("%s 는 로그인이 필요하다", path).isEqualTo(401);
    }

    @Test
    void 방문객_신고는_로그인_필요() throws Exception {
        int status =
                mockMvc.perform(post("/api/v1/tower/instances/1/visitor-reports"))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        Assertions.assertThat(status).isEqualTo(401);
    }

    /**
     * 남의 아바타 조회(GET /avatars/{userId})만 비로그인에 열려 있다. 내 아바타 저장은 로그인이 필요하고, 남의 아바타 경로에 쓰기 메서드로 와도 열리지
     * 않는다(permitAll 은 GET 한정).
     */
    @ParameterizedTest(name = "익명 PUT 차단: {0}")
    @ValueSource(strings = {"/api/v1/avatar/me", "/api/v1/avatars/user-1"})
    void 아바타_저장은_로그인_필요(String path) throws Exception {
        int status =
                mockMvc.perform(
                                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                        .put(path))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        Assertions.assertThat(status).as("%s 는 로그인이 필요하다", path).isEqualTo(401);
    }

    /** 아바타 상점은 목록(GET /avatar/catalog)만 비로그인에 열려 있다. 구매는 로그인이 필요하고, 목록 경로에 쓰기 메서드로 와도 열리지 않는다. */
    @ParameterizedTest(name = "POST {0} → 401")
    @ValueSource(
            strings = {
                "/api/v1/avatar/parts/31/purchase",
                "/api/v1/avatar/bundles/4/purchase",
                "/api/v1/avatar/catalog"
            })
    void 아바타_구매는_로그인_필요(String path) throws Exception {
        int status = mockMvc.perform(post(path)).andReturn().getResponse().getStatus();
        Assertions.assertThat(status).as("%s 는 로그인이 필요하다", path).isEqualTo(401);
    }
}
