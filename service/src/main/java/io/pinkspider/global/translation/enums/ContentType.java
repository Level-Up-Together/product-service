package io.pinkspider.global.translation.enums;

/**
 * 번역 대상 콘텐츠 타입 — 번역 캐시({@code content_translation.content_type}, Redis 키)의 구분자. 이름을 바꾸면 쌓인 캐시를 못
 * 찾는다(추가만 한다).
 */
public enum ContentType {
    FEED, // 활동 피드
    FEED_COMMENT, // 피드 댓글
    GUILD_POST, // 길드 게시글
    GUILD_COMMENT, // 길드 댓글
    GUILD, // LUT-894: 길드 (제목 = 길드 이름, 본문 = 길드 소개)
    MISSION, // LUT-894: 미션 (제목·설명)
    GUILD_CHAT, // LUT-894: 길드 채팅 메시지
    DM, // LUT-894: 길드 1:1 DM 메시지
    TOWER_CHAT, // LUT-894: 탑 채팅 메시지 (캐시 ID 는 메시지 ID(UUID 문자열)에서 만든 63비트 값)
    FRIEND_REQUEST, // LUT-938: 받은 친구 요청 메시지 (캐시 ID = friendship.id)
    GIFT_MESSAGE, // LUT-939: 받은 선물 메시지 (캐시 ID = shop_gift.id)
    GUILD_INVITATION, // LUT-944: 받은 길드 초대 메시지 (캐시 ID = guild_invitation.id)
    USER_BIO, // LUT-937: 다른 사람 프로필의 자기소개 (캐시 ID = 유저 ID(UUID 문자열)의 TranslationCacheIds 값)
    TOWER_NPC_ENTRY // LUT-940: 탑 NPC 입력 받기 공개 글 (캐시 ID = tower_npc_entry.id)
}
