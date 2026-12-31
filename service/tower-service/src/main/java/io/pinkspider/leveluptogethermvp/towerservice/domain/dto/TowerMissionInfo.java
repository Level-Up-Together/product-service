package io.pinkspider.leveluptogethermvp.towerservice.domain.dto;

import io.pinkspider.global.event.MissionExecutionStartedEvent;
import io.pinkspider.global.facade.dto.InProgressMissionDto;
import org.springframework.lang.Nullable;

/**
 * LUT-632: 자리에 연결되는 미션 수행 정보. {@code visibility} 가 PUBLIC 일 때만 다른 유저에게 미션명·카테고리를 내보낸다(비공개는 "미션
 * 중"만).
 */
public record TowerMissionInfo(
        Long missionId,
        Long executionId,
        String executionKind,
        String title,
        Long categoryId,
        String visibility) {

    public static TowerMissionInfo from(MissionExecutionStartedEvent e) {
        return new TowerMissionInfo(
                e.missionId(),
                e.executionId(),
                e.executionKind(),
                e.missionTitle(),
                e.categoryId(),
                e.visibility());
    }

    /** LUT-749: 입장 때 조회한 진행 중 미션 — 실행 ID·종류는 모른다(방송·presence 에는 미션명·카테고리만 쓴다) */
    public static TowerMissionInfo from(InProgressMissionDto dto) {
        return new TowerMissionInfo(
                dto.missionId(), null, null, dto.title(), dto.categoryId(), dto.visibility());
    }

    public boolean isPublic() {
        return "PUBLIC".equals(visibility);
    }

    /** 다른 유저에게 보낼 수 있는 정보만 — 비공개 미션은 null */
    @Nullable
    public TowerInstanceEvent.MissionInfo toBroadcast() {
        return isPublic() ? new TowerInstanceEvent.MissionInfo(title, categoryId) : null;
    }

    /**
     * LUT-1006: presence 에 <b>서버만 보게</b> 둘 미션 ID — 다른 사람의 '미션 중' 카드 이름을 읽는 사람 언어로 번역할 때 미션을 찾는다. 공개
     * 미션만이고 비공개 미션은 null(이름을 내보내지 않는 미션의 ID 도 남기지 않는다). 화면으로 나가는 값에는 싣지 않는다.
     */
    @Nullable
    public Long broadcastMissionId() {
        return isPublic() ? missionId : null;
    }
}
