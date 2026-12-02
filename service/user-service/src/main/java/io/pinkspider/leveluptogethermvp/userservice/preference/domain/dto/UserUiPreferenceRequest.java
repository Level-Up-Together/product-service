package io.pinkspider.leveluptogethermvp.userservice.preference.domain.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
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
}
