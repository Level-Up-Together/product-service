package io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** LUT-437: UI 환경설정 부분 업데이트 요청 — null 필드는 변경하지 않는다 (알림 설정과 동일 방식). */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class UserUiPreferenceRequest {

    private Boolean missionCompletedSectionCollapsed;

    /** LUT-548: 홈 피드 카테고리 필터. null=변경 없음, 빈 배열=전체(필터 해제). 존재하지 않는 ID 는 무시된다. */
    private List<Long> homeFeedCategoryIds;

    /** LUT-632: 탑 자동 착석 (null=변경 없음) */
    private Boolean towerAutoSeat;

    /** LUT-632/713: 탑 자동 착석 첫 안내 확인 (null=변경 없음) */
    private Boolean towerAutoSeatNoticeSeen;

    /**
     * LUT-877: 나의 미션에서 접어 둔 길드 묶음의 길드 ID. null=변경 없음, 빈 배열=모두 펼침. 통째로 바꾼다. 탈퇴·해체된 길드 ID 가 섞여 있어도 오류
     * 없이 그대로 저장한다(화면이 지금 있는 길드만 쓴다).
     */
    private List<Long> missionCollapsedGuildIds;

    /** LUT-893: 자동 번역 — 사용자 글의 번역문을 기본으로 보여 줄지 (null=변경 없음) */
    private Boolean autoTranslate;

    /**
     * 레벨업 구독 권유 — 구독 화면의 "나중에" 를 누른 횟수. null=변경 없음, 보낸 값으로 바꾼다. 범위 밖 값은 거절하지 않고 맞춘다(음수 → 0, 상한 초과 →
     * 상한).
     */
    private Long subscriptionOfferDismissCount;

    /**
     * 레벨업 구독 권유 — 마지막으로 구독 화면에 자동 이동한 시각. UTC, 시간대 표시 없이({@code 2026-12-18T01:23:45}, 끝의 {@code Z}
     * 는 받는다). null=변경 없음(지울 수 없다). 초 아래는 버리고 저장한다.
     */
    private LocalDateTime subscriptionOfferLastAutoAt;

    /**
     * 레벨업 구독 권유 — 이미 권유한 레벨 목록. null=변경 없음, 빈 배열=없음. 통째로 바꾼다. 레벨로 볼 수 없는 값(null·0 이하·상한 초과)과 중복은 빼고
     * 오름차순으로 저장한다.
     */
    private List<Long> subscriptionOfferShownLevels;
}
