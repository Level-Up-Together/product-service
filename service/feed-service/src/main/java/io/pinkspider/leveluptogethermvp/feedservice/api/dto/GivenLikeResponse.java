package io.pinkspider.leveluptogethermvp.feedservice.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.pinkspider.global.facade.dto.GivenLikeProgressDto;

/**
 * LUT-890: 좋아요 응답에 싣는 "좋아요 주기" 업적 진행도 ({@code given_like}).
 *
 * @param counted 이번 요청으로 +1 됐을 때만 true (재클릭·취소·내 댓글은 false)
 * @param total 지금 누적 수 — 좋아요를 누른 서로 다른 게시물 수 + 서로 다른 댓글 수
 * @param nextRequired 활성 "좋아요 주기" 업적의 달성 기준 중 total 보다 큰 가장 작은 값. 전부 달성했거나 업적이 없으면 null
 * @param remaining nextRequired − total. nextRequired 가 null 이면 null
 * @param achieved 이번 요청으로 +1 된 결과 total 이 활성 "좋아요 주기" 업적의 달성 기준 중 하나와 정확히 같아졌는가(= 이번 좋아요로 한 단계 달성).
 *     counted 가 false 면 항상 false. 웹은 true 면 "n개 남았어요" 토스트를 띄우지 않는다(칭호 획득 모달만)
 */
public record GivenLikeResponse(
        @JsonProperty("counted") boolean counted,
        @JsonProperty("total") long total,
        @JsonProperty("next_required") Integer nextRequired,
        @JsonProperty("remaining") Integer remaining,
        @JsonProperty("achieved") boolean achieved) {

    public static GivenLikeResponse from(GivenLikeProgressDto progress) {
        return new GivenLikeResponse(
                progress.counted(),
                progress.total(),
                progress.nextRequired(),
                progress.remaining(),
                progress.achieved());
    }
}
