package io.pinkspider.global.translation.message;

import io.pinkspider.global.translation.enums.ContentType;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * LUT-894: 묶음 번역 API({@code POST /api/v1/translations})가 받는 채팅 종류. {@code scope_id} 의 뜻이 종류마다 다르다 —
 * 길드 채팅 = 길드 ID, DM = 대화방 ID, 탑 채팅 = 탑 인스턴스 ID.
 */
@Getter
@RequiredArgsConstructor
public enum MessageTranslationType {
    GUILD_CHAT(ContentType.GUILD_CHAT),
    DM(ContentType.DM),
    TOWER_CHAT(ContentType.TOWER_CHAT);

    /** 번역 캐시 구분자 */
    private final ContentType contentType;
}
