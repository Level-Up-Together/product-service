package io.pinkspider.leveluptogethermvp.userservice.preference;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.leveluptogethermvp.userservice.preference.application.UserUiPreferenceService;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceRequest;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto.UserUiPreferenceResponse;
import io.pinkspider.leveluptogethermvp.userservice.preference.domain.entity.UserUiPreference;
import io.pinkspider.leveluptogethermvp.userservice.preference.infrastructure.UserUiPreferenceRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * UI 환경설정의 레벨업 구독 권유 기록 3개(나중에 횟수 · 마지막 자동 이동 시각 · 권유한 레벨)가 실제로 저장되고 부분 수정되는지 확인한다.
 *
 * <p>새 칸 셋은 형태가 다 다르다 — 숫자(NOT NULL 기본 0), 시각(NULL 허용), 쉼표 구분 목록(변환기, 비면 NULL). Mockito 단위 테스트는
 * 엔티티에 값을 넣는 데까지만 보므로, 여기서는 요청마다 트랜잭션을 커밋하고 <b>다른 트랜잭션에서 다시 읽어</b> 칸 매핑·변환기·칸 길이·시각 왕복을 본다(테스트 메서드에
 * {@code @Transactional} 을 붙이지 않는다). 웹이 실제로 보내는 본문은 서버의 ObjectMapper 빈으로 읽고, 응답도 그 빈으로 써서 웹이 읽는
 * 모양(세 필드가 늘 있는가, 시각 형식)을 확인한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("UI 환경설정 — 레벨업 구독 권유 기록 통합 테스트")
class UserUiPreferenceSubscriptionOfferIntegrationTest {

    private static final String PREFIX = "lut967-";
    private static final LocalDateTime AUTO_AT = LocalDateTime.of(2026, 12, 18, 1, 23, 45);

    @Autowired private UserUiPreferenceService preferenceService;
    @Autowired private UserUiPreferenceRepository preferenceRepository;
    @Autowired private ObjectMapper objectMapper;

    private final List<String> userIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        userIds.forEach(
                userId ->
                        preferenceRepository
                                .findByUserId(userId)
                                .ifPresent(preferenceRepository::delete));
        userIds.clear();
    }

    @Test
    @DisplayName("저장된 설정이 없는 유저는 0 · 없음 · 빈 목록으로 읽히고, 응답 JSON 에 세 필드가 다 있다 (시각은 null 로)")
    void noRow_defaultsWithAllThreeFieldsInJson() throws Exception {
        String userId = newUserId();

        UserUiPreferenceResponse response = preferenceService.getPreferences(userId);

        assertThat(response.subscriptionOfferDismissCount()).isZero();
        assertThat(response.subscriptionOfferLastAutoAt()).isNull();
        assertThat(response.subscriptionOfferShownLevels()).isEmpty();
        assertThat(preferenceRepository.findByUserId(userId)).isEmpty();

        JsonNode json = toJson(response);
        assertThat(json.has("subscription_offer_dismiss_count")).isTrue();
        assertThat(json.get("subscription_offer_dismiss_count").asInt()).isZero();
        assertThat(json.has("subscription_offer_last_auto_at")).isTrue();
        assertThat(json.get("subscription_offer_last_auto_at").isNull()).isTrue();
        assertThat(json.has("subscription_offer_shown_levels")).isTrue();
        assertThat(json.get("subscription_offer_shown_levels").isArray()).isTrue();
        assertThat(json.get("subscription_offer_shown_levels")).isEmpty();
    }

    @Test
    @DisplayName("웹이 보내는 본문 그대로 — 보낸 필드만 바뀌고, 목록은 통째로 바뀌며, 다시 읽어도 같은 값이다")
    void webPayloads_partialUpdatesArePersisted() throws Exception {
        String userId = newUserId();

        // 레벨 2 자동 이동 — 설정이 없던 유저라 행이 만들어진다
        UserUiPreferenceResponse auto =
                put(
                        userId,
                        "{\"subscription_offer_shown_levels\":[2],"
                                + "\"subscription_offer_last_auto_at\":\"2026-12-18T01:23:45\"}");
        assertThat(auto.subscriptionOfferShownLevels()).containsExactly(2L);
        assertThat(auto.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        assertThat(auto.subscriptionOfferDismissCount()).isZero();
        assertThat(preferenceService.getPreferences(userId)).isEqualTo(auto);

        // "나중에" 첫 번째 — 횟수만 바뀐다
        put(userId, "{\"subscription_offer_dismiss_count\":1}");
        UserUiPreferenceResponse afterDismiss = preferenceService.getPreferences(userId);
        assertThat(afterDismiss.subscriptionOfferDismissCount()).isEqualTo(1);
        assertThat(afterDismiss.subscriptionOfferShownLevels()).containsExactly(2L);
        assertThat(afterDismiss.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);

        // 레벨 20 버튼 — 목록만 통째로 바뀌고 시각·횟수는 그대로다
        put(userId, "{\"subscription_offer_shown_levels\":[2,10,20]}");
        UserUiPreferenceResponse afterButton = preferenceService.getPreferences(userId);
        assertThat(afterButton.subscriptionOfferShownLevels()).containsExactly(2L, 10L, 20L);
        assertThat(afterButton.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        assertThat(afterButton.subscriptionOfferDismissCount()).isEqualTo(1);

        // 세 필드를 모르는 구앱·구웹의 요청 — 권유 기록은 그대로, 보낸 설정만 바뀐다
        put(userId, "{\"auto_translate\":false}");
        UserUiPreferenceResponse afterOldClient = preferenceService.getPreferences(userId);
        assertThat(afterOldClient.autoTranslate()).isFalse();
        assertThat(afterOldClient.subscriptionOfferShownLevels()).containsExactly(2L, 10L, 20L);
        assertThat(afterOldClient.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        assertThat(afterOldClient.subscriptionOfferDismissCount()).isEqualTo(1);

        // 권유 기록을 바꿔도 다른 설정은 그대로다
        put(userId, "{\"subscription_offer_dismiss_count\":2}");
        UserUiPreferenceResponse last = preferenceService.getPreferences(userId);
        assertThat(last.subscriptionOfferDismissCount()).isEqualTo(2);
        assertThat(last.autoTranslate()).isFalse();
        assertThat(last.towerAutoSeat()).isTrue();

        // 저장된 행 — 유저당 하나, 값이 칸에 들어 있다
        UserUiPreference row = preferenceRepository.findByUserId(userId).orElseThrow();
        assertThat(row.getSubscriptionOfferDismissCount()).isEqualTo(2);
        assertThat(row.getSubscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        assertThat(row.getSubscriptionOfferShownLevels()).containsExactly(2L, 10L, 20L);

        // 응답 JSON — 시각은 이 프로젝트의 다른 시각 필드처럼 UTC + Z 로 나간다
        JsonNode json = toJson(last);
        assertThat(json.get("subscription_offer_dismiss_count").asInt()).isEqualTo(2);
        assertThat(json.get("subscription_offer_last_auto_at").asText())
                .isEqualTo("2026-12-18T01:23:45Z");
        assertThat(json.get("subscription_offer_shown_levels").toString()).isEqualTo("[2,10,20]");
    }

    @Test
    @DisplayName("다듬은 값이 저장된다 — 레벨은 양수만·중복 없이·오름차순, 횟수는 0~상한, 시각은 초 단위")
    void sanitizedValuesArePersisted() {
        String userId = newUserId();

        preferenceService.updatePreferences(
                userId,
                UserUiPreferenceRequest.builder()
                        .subscriptionOfferShownLevels(
                                Arrays.asList(20L, 2L, null, 0L, -1L, 10L, 2L, 100_000L))
                        .subscriptionOfferDismissCount(-5L)
                        .subscriptionOfferLastAutoAt(AUTO_AT.plusNanos(987_654_321))
                        .build());

        UserUiPreferenceResponse stored = preferenceService.getPreferences(userId);
        assertThat(stored.subscriptionOfferShownLevels()).containsExactly(2L, 10L, 20L);
        assertThat(stored.subscriptionOfferDismissCount()).isZero();
        assertThat(stored.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);

        preferenceService.updatePreferences(
                userId,
                UserUiPreferenceRequest.builder()
                        .subscriptionOfferDismissCount(Long.MAX_VALUE)
                        .build());

        assertThat(preferenceService.getPreferences(userId).subscriptionOfferDismissCount())
                .isEqualTo(9_999);
    }

    @Test
    @DisplayName("빈 배열은 목록을 비운다 — 다시 읽으면 빈 목록이고 시각·횟수는 남는다")
    void emptyListClearsOnlyLevels() {
        String userId = newUserId();
        preferenceService.updatePreferences(
                userId,
                UserUiPreferenceRequest.builder()
                        .subscriptionOfferShownLevels(List.of(2L, 10L))
                        .subscriptionOfferLastAutoAt(AUTO_AT)
                        .subscriptionOfferDismissCount(1L)
                        .build());

        preferenceService.updatePreferences(
                userId,
                UserUiPreferenceRequest.builder().subscriptionOfferShownLevels(List.of()).build());

        UserUiPreferenceResponse stored = preferenceService.getPreferences(userId);
        assertThat(stored.subscriptionOfferShownLevels()).isEmpty();
        assertThat(stored.subscriptionOfferLastAutoAt()).isEqualTo(AUTO_AT);
        assertThat(stored.subscriptionOfferDismissCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("가장 긴 목록(다섯 자리 레벨 300개)도 칸에 들어가고, 더 보내면 높은 레벨 300개만 남는다")
    void longestListFitsTheColumn() {
        String userId = newUserId();
        List<Long> tooMany = LongStream.rangeClosed(99_600, 99_999).boxed().toList();
        List<Long> highest300 = LongStream.rangeClosed(99_700, 99_999).boxed().toList();

        preferenceService.updatePreferences(
                userId,
                UserUiPreferenceRequest.builder().subscriptionOfferShownLevels(tooMany).build());

        assertThat(preferenceService.getPreferences(userId).subscriptionOfferShownLevels())
                .containsExactlyElementsOf(highest300);
    }

    // ---------- 공통 ----------

    /** 웹이 보낸 JSON 본문을 서버의 ObjectMapper 로 읽어 저장한다 — 컨트롤러가 하는 일과 같다 */
    private UserUiPreferenceResponse put(String userId, String body) throws Exception {
        return preferenceService.updatePreferences(
                userId, objectMapper.readValue(body, UserUiPreferenceRequest.class));
    }

    /** 응답을 서버의 ObjectMapper 로 쓴 모양 — 웹이 받는 {@code value} */
    private JsonNode toJson(UserUiPreferenceResponse response) throws Exception {
        return objectMapper.readTree(objectMapper.writeValueAsString(response));
    }

    private String newUserId() {
        String userId = PREFIX + UUID.randomUUID();
        userIds.add(userId);
        return userId;
    }
}
