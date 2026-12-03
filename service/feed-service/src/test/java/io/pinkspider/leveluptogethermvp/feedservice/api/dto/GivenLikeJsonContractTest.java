package io.pinkspider.leveluptogethermvp.feedservice.api.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.component.LmObjectMapper;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * LUT-890: 좋아요 응답의 JSON 모양을 고정한다 — 웹이 같은 계약으로 따로 개발한다. 추가된 것은 {@code given_like} 하나뿐이고 기존 필드 이름은
 * 그대로여야 한다(구앱 호환). 댓글 좋아요 응답의 기존 필드는 {@code is_liked} 가 아니라 {@code liked} 였고(Lombok {@code
 * isLiked()} 게터 — LUT-890 이전부터), LUT-897 이 웹이 읽는 {@code is_liked} 를 같은 값으로 더했다({@code liked} 는 유지).
 */
@DisplayName("좋아요 응답 JSON 계약 (LUT-890)")
class GivenLikeJsonContractTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    @Test
    @DisplayName("피드 좋아요: is_liked · like_count 는 그대로, given_like 5개 필드가 snake_case 로 나간다")
    void feedLikeResponse() throws Exception {
        JsonNode json =
                mapper.readTree(
                        mapper.writeValueAsString(
                                new FeedLikeResponse(
                                        true, 5, new GivenLikeResponse(true, 10, 50, 40, true))));

        assertThat(fieldNames(json))
                .containsExactlyInAnyOrder("is_liked", "like_count", "given_like");
        assertThat(json.get("is_liked").asBoolean()).isTrue();
        assertThat(json.get("like_count").asInt()).isEqualTo(5);
        JsonNode givenLike = json.get("given_like");
        assertThat(fieldNames(givenLike))
                .containsExactlyInAnyOrder(
                        "counted", "total", "next_required", "remaining", "achieved");
        assertThat(givenLike.get("counted").asBoolean()).isTrue();
        assertThat(givenLike.get("total").asLong()).isEqualTo(10);
        assertThat(givenLike.get("next_required").asInt()).isEqualTo(50);
        assertThat(givenLike.get("remaining").asInt()).isEqualTo(40);
        assertThat(givenLike.get("achieved").asBoolean()).isTrue();
    }

    @Test
    @DisplayName(
            "댓글 좋아요: 기존 liked · like_count 는 그대로, is_liked(LUT-897) 가 같은 값으로 붙고 given_like 가 같은"
                    + " 모양으로 붙는다")
    void feedCommentLikeResponse() throws Exception {
        JsonNode json =
                mapper.readTree(
                        mapper.writeValueAsString(
                                new FeedCommentLikeResponse(
                                        true, 1, new GivenLikeResponse(true, 47, 50, 3, false))));

        assertThat(fieldNames(json))
                .containsExactlyInAnyOrder("liked", "is_liked", "like_count", "given_like");
        assertThat(json.get("liked").asBoolean()).isTrue();
        assertThat(json.get("is_liked").asBoolean()).isTrue();
        assertThat(json.get("like_count").asInt()).isEqualTo(1);
        assertThat(fieldNames(json.get("given_like")))
                .containsExactlyInAnyOrder(
                        "counted", "total", "next_required", "remaining", "achieved");
        assertThat(json.get("given_like").get("achieved").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("LUT-897 댓글 좋아요 취소: liked · is_liked 가 둘 다 false (서비스 ObjectMapper 기준)")
    void feedCommentUnlikeResponse() throws Exception {
        LmObjectMapper serviceMapper = new LmObjectMapper();
        JsonNode json =
                serviceMapper.readTree(
                        serviceMapper.writeValueAsString(new FeedCommentLikeResponse(false, 0)));

        assertThat(fieldNames(json))
                .containsExactlyInAnyOrder("liked", "is_liked", "like_count", "given_like");
        assertThat(json.get("liked").asBoolean()).isFalse();
        assertThat(json.get("is_liked").asBoolean()).isFalse();
        assertThat(json.get("like_count").asInt()).isZero();
    }

    @Test
    @DisplayName("다음 단계가 없으면 next_required · remaining 은 생략되지 않고 null 로 나간다")
    void noNextStep() throws Exception {
        JsonNode givenLike =
                mapper.readTree(
                        mapper.writeValueAsString(
                                GivenLikeResponse.from(
                                        GivenLikeProgressDto.of(true, 100, null, true))));

        assertThat(givenLike.has("next_required")).isTrue();
        assertThat(givenLike.get("next_required").isNull()).isTrue();
        assertThat(givenLike.has("remaining")).isTrue();
        assertThat(givenLike.get("remaining").isNull()).isTrue();
        // 마지막 단계를 달성한 요청
        assertThat(givenLike.get("achieved").asBoolean()).isTrue();
        assertThat(givenLike.get("total").asLong()).isEqualTo(100);
    }

    @Test
    @DisplayName("게이미피케이션 처리가 실패한 응답: given_like 필드는 있고 값이 null (두 응답 모두)")
    void givenLikeNull() throws Exception {
        JsonNode feed = mapper.readTree(mapper.writeValueAsString(new FeedLikeResponse(true, 5)));
        JsonNode comment =
                mapper.readTree(mapper.writeValueAsString(new FeedCommentLikeResponse(true, 1)));

        assertThat(feed.has("given_like")).isTrue();
        assertThat(feed.get("given_like").isNull()).isTrue();
        assertThat(comment.has("given_like")).isTrue();
        assertThat(comment.get("given_like").isNull()).isTrue();
    }
}
