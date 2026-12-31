package io.pinkspider.leveluptogethermvp.guildservice.domain.enums;

/**
 * 초대 링크 참여 결과 — 응답 {@code status} 로 이름 그대로 나간다(웹과 약속한 값이라 이름을 바꾸지 않는다, 값은 추가만).
 *
 * <ul>
 *   <li>{@link #JOINED} — 바로 가입됐거나 이미 길드원이다
 *   <li>{@link #PENDING} — 마스터 승인 대기(이번에 신청을 만들었거나, 이미 대기 중인 신청이 있다)
 * </ul>
 */
public enum GuildInviteJoinStatus {
    JOINED,
    PENDING
}
