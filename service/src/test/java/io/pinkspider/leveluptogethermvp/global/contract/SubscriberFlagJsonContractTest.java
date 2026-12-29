package io.pinkspider.leveluptogethermvp.global.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.facade.dto.EquippedItemRarityDto;
import io.pinkspider.global.facade.dto.SeasonMvpPlayerDto;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.BffSeasonPlayerResponse;
import io.pinkspider.leveluptogethermvp.chatservice.domain.dto.DirectConversationResponse;
import io.pinkspider.leveluptogethermvp.feedservice.api.dto.FeedCommentResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.LevelRankingResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildMemberResponse;
import io.pinkspider.leveluptogethermvp.userservice.friend.domain.dto.FriendResponse;
import io.pinkspider.leveluptogethermvp.userservice.home.api.dto.TodayPlayerResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

/**
 * LUT-1037: 웹(LUT-1036)이 구독자 썸네일 테두리를 그리려고 읽는 구독자 여부 필드의 JSON 이름을 고정한다.
 *
 * <p>Lombok {@code boolean isSubscriber} 는 게터가 {@code isSubscriber()} 라 Jackson 이름이 {@code
 * subscriber} 가 된다 — 이름이 조용히 어긋나도 서버 테스트는 통과하고 웹에서만 테두리가 안 보인다. 그래서 응답마다 실제 직렬화 결과에 ① 약속한 이름이 있고 ②
 * 이름에 "subscriber" 가 든 다른 필드가 없으며 ③ 구독자가 아니어도 필드가 빠지지 않고 {@code false} 로 나가는지 본다.
 *
 * <p>서비스의 ObjectMapper({@link LmObjectMapper}, 전역 snake_case)와 아무 설정 없는 ObjectMapper 양쪽에서 본다 — 이름이
 * 전역 설정에 기대지 않고 DTO 의 선언만으로 정해져야 한다.
 */
@DisplayName("구독자 여부 응답 JSON 계약 (LUT-1037)")
class SubscriberFlagJsonContractTest {

    private static final ObjectMapper SERVICE_MAPPER = new LmObjectMapper();
    private static final ObjectMapper PLAIN_MAPPER = new ObjectMapper();

    private static final SeasonMvpPlayerDto SEASON_PLAYER =
            new SeasonMvpPlayerDto(
                    "user-1",
                    "닉네임",
                    "https://example.com/p.jpg",
                    7,
                    "용감한 모험가",
                    TitleRarity.RARE,
                    "용감한",
                    TitleRarity.RARE,
                    "모험가",
                    TitleRarity.EPIC,
                    1200L,
                    1,
                    List.of(new EquippedItemRarityDto("HEAD", TitleRarity.EPIC)),
                    "KR");

    /** 응답 DTO 이름, 약속한 JSON 이름, 구독자 응답, 비구독자 응답, 값을 채우지 않은(기본값) 응답 */
    static Stream<Arguments> responses() {
        return Stream.of(
                Arguments.of(
                        "피드 댓글·대댓글 FeedCommentResponse",
                        "is_subscriber",
                        FeedCommentResponse.builder().id(1L).isSubscriber(true).build(),
                        FeedCommentResponse.builder().id(1L).isSubscriber(false).build(),
                        FeedCommentResponse.builder().id(1L).build()),
                Arguments.of(
                        "레벨 랭킹(실시간·주간·월간·친구·내 랭킹) LevelRankingResponse",
                        "is_subscriber",
                        LevelRankingResponse.builder().userId("u").isSubscriber(true).build(),
                        LevelRankingResponse.builder().userId("u").isSubscriber(false).build(),
                        LevelRankingResponse.builder().userId("u").build()),
                Arguments.of(
                        "홈 MVP TodayPlayerResponse",
                        "is_subscriber",
                        TodayPlayerResponse.builder().userId("u").isSubscriber(true).build(),
                        TodayPlayerResponse.builder().userId("u").isSubscriber(false).build(),
                        TodayPlayerResponse.builder().userId("u").build()),
                Arguments.of(
                        "시즌 랭킹 BffSeasonPlayerResponse",
                        "is_subscriber",
                        BffSeasonPlayerResponse.of(SEASON_PLAYER, true),
                        BffSeasonPlayerResponse.of(SEASON_PLAYER, false),
                        BffSeasonPlayerResponse.of(SEASON_PLAYER, false)),
                Arguments.of(
                        "길드원 GuildMemberResponse",
                        "is_subscriber",
                        GuildMemberResponse.builder().userId("u").isSubscriber(true).build(),
                        GuildMemberResponse.builder().userId("u").isSubscriber(false).build(),
                        GuildMemberResponse.builder().userId("u").build()),
                Arguments.of(
                        "DM 대화 상대 DirectConversationResponse",
                        "other_user_is_subscriber",
                        DirectConversationResponse.builder()
                                .otherUserId("u")
                                .otherUserIsSubscriber(true)
                                .build(),
                        DirectConversationResponse.builder()
                                .otherUserId("u")
                                .otherUserIsSubscriber(false)
                                .build(),
                        DirectConversationResponse.builder().otherUserId("u").build()),
                Arguments.of(
                        "친구·차단 목록 FriendResponse",
                        "friend_is_subscriber",
                        FriendResponse.builder().friendId("u").friendIsSubscriber(true).build(),
                        FriendResponse.builder().friendId("u").friendIsSubscriber(false).build(),
                        FriendResponse.builder().friendId("u").build()));
    }

    private static List<String> subscriberFieldNames(JsonNode json) {
        List<String> names = new ArrayList<>();
        json.fieldNames()
                .forEachRemaining(
                        name -> {
                            if (name.toLowerCase(Locale.ROOT).contains("subscriber")) {
                                names.add(name);
                            }
                        });
        return names;
    }

    private static JsonNode toJson(ObjectMapper mapper, Object response) throws Exception {
        return mapper.readTree(mapper.writeValueAsString(response));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("responses")
    @DisplayName("약속한 이름 하나로만 나가고(subscriber 같은 다른 이름 없음) 구독자는 true, 비구독자·기본값은 false 다")
    void subscriberFlagName(
            String label,
            String jsonName,
            Object subscriber,
            Object nonSubscriber,
            Object notFilled)
            throws Exception {
        for (ObjectMapper mapper : List.of(SERVICE_MAPPER, PLAIN_MAPPER)) {
            JsonNode subscriberJson = toJson(mapper, subscriber);
            JsonNode nonSubscriberJson = toJson(mapper, nonSubscriber);
            JsonNode notFilledJson = toJson(mapper, notFilled);

            // 이름에 subscriber 가 든 필드는 약속한 이름 하나뿐이다
            assertThat(subscriberFieldNames(subscriberJson)).as(label).containsExactly(jsonName);
            assertThat(subscriberFieldNames(nonSubscriberJson)).as(label).containsExactly(jsonName);
            assertThat(subscriberFieldNames(notFilledJson)).as(label).containsExactly(jsonName);

            // 값은 JSON boolean — 비구독자·채우지 않은 응답도 필드가 빠지거나 null 이 아니라 false
            assertThat(subscriberJson.get(jsonName).isBoolean()).as(label).isTrue();
            assertThat(subscriberJson.get(jsonName).booleanValue()).as(label).isTrue();
            assertThat(nonSubscriberJson.get(jsonName).isBoolean()).as(label).isTrue();
            assertThat(nonSubscriberJson.get(jsonName).booleanValue()).as(label).isFalse();
            assertThat(notFilledJson.get(jsonName).isBoolean()).as(label).isTrue();
            assertThat(notFilledJson.get(jsonName).booleanValue()).as(label).isFalse();
        }
    }

    @Test
    @DisplayName("시즌 랭킹 BFF 응답은 파사드 DTO(SeasonMvpPlayerDto)와 같은 필드·같은 값에 is_subscriber 하나만 더한 모양이다")
    void bffSeasonPlayer_sameShapeAsFacadeDtoPlusSubscriber() throws Exception {
        JsonNode facadeJson = toJson(SERVICE_MAPPER, SEASON_PLAYER);
        ObjectNode bffJson =
                (ObjectNode)
                        toJson(SERVICE_MAPPER, BffSeasonPlayerResponse.of(SEASON_PLAYER, true));

        assertThat(bffJson.get("is_subscriber").booleanValue()).isTrue();
        // is_subscriber 를 빼면 파사드 DTO 를 그대로 내리던 예전 응답과 같다 — kernel 레코드에 칸이 늘었는데 BFF 응답에 안 옮기면 여기서
        // 걸린다
        bffJson.remove("is_subscriber");
        assertThat(bffJson).isEqualTo(facadeJson);
        assertThat(facadeJson.has("user_id")).isTrue();
        assertThat(facadeJson.has("equipped_item_rarities")).isTrue();
    }

    @Test
    @DisplayName(
            "홈 MVP 캐시(todayPlayers): 새 필드가 든 목록이 Redis 캐시 직렬화를 왕복하고, 필드가 없는 예전 캐시 값은 false 로 읽힌다")
    void todayPlayer_redisCacheRoundTrip() throws Exception {
        // platform RedisConfig.redisCacheManager 와 같은 설정의 캐시 직렬화기
        ObjectMapper cacheObjectMapper = new ObjectMapper();
        cacheObjectMapper.registerModule(new JavaTimeModule());
        cacheObjectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        cacheObjectMapper.activateDefaultTyping(
                cacheObjectMapper.getPolymorphicTypeValidator(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);
        GenericJackson2JsonRedisSerializer serializer =
                new GenericJackson2JsonRedisSerializer(cacheObjectMapper);

        List<TodayPlayerResponse> players = new ArrayList<>();
        players.add(
                TodayPlayerResponse.builder()
                        .userId("subscriber")
                        .nickname("구독자")
                        .rank(1)
                        .equippedItemRarities(
                                List.of(new EquippedItemRarityDto("HEAD", TitleRarity.EPIC)))
                        .isSubscriber(true)
                        .build());
        players.add(TodayPlayerResponse.builder().userId("plain").nickname("일반").rank(2).build());

        // when - 새 값 왕복
        byte[] cached = serializer.serialize(players);
        Object restored = serializer.deserialize(cached);

        // then
        assertThat(restored).isInstanceOf(List.class);
        @SuppressWarnings("unchecked")
        List<TodayPlayerResponse> restoredPlayers = (List<TodayPlayerResponse>) restored;
        assertThat(restoredPlayers)
                .extracting(TodayPlayerResponse::getUserId)
                .containsExactly("subscriber", "plain");
        assertThat(restoredPlayers)
                .extracting(TodayPlayerResponse::getIsSubscriber)
                .containsExactly(true, false);

        // when - 배포 전에 저장된 캐시 값(is_subscriber 없음)
        ArrayNode root = (ArrayNode) PLAIN_MAPPER.readTree(cached);
        ArrayNode elements = (ArrayNode) root.get(1);
        elements.forEach(element -> ((ObjectNode) element).remove("is_subscriber"));
        assertThat(elements.get(0).has("is_subscriber")).isFalse();
        Object restoredOld = serializer.deserialize(PLAIN_MAPPER.writeValueAsBytes(root));

        // then - 오류 없이 읽히고 false (TTL 2분 안에 새 값으로 바뀐다)
        @SuppressWarnings("unchecked")
        List<TodayPlayerResponse> oldPlayers = (List<TodayPlayerResponse>) restoredOld;
        assertThat(oldPlayers)
                .extracting(TodayPlayerResponse::getIsSubscriber)
                .containsExactly(false, false);
        assertThat(oldPlayers.get(0).getEquippedItemRarities()).hasSize(1);
    }
}
