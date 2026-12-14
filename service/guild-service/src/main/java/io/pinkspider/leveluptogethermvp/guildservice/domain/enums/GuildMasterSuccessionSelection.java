package io.pinkspider.leveluptogethermvp.guildservice.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** LUT-969: 새 길드 마스터를 무엇으로 골랐는가 */
@Getter
@RequiredArgsConstructor
public enum GuildMasterSuccessionSelection {
    ACTIVITY("최근 길드 미션 참여 횟수(같으면 얻은 경험치)"),
    SENIORITY("활동한 길드원이 없어 부길드마스터·가입 순(회원 탈퇴 때만)");

    private final String description;
}
