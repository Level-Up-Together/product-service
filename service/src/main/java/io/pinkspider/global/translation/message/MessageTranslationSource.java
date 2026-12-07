package io.pinkspider.global.translation.message;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * LUT-894: 채팅 종류별 번역 원문 공급자 — 메시지를 가진 서비스(chat·tower)가 구현한다. 묶음 번역 API 는 이 인터페이스로만 메시지를 읽어 다른 서비스의
 * 저장소를 직접 보지 않는다.
 *
 * <p>구현 규칙: 요청자가 그 scope 의 메시지를 볼 수 있는지 먼저 확인하고(안 되면 {@link MessageTranslationException}), 요청한 ID 중
 * 그 scope 에 있고 지금 보이는(삭제·이력 만료되지 않은) 메시지만 돌려준다 — 없는 ID 는 오류 없이 빠진다.
 */
public interface MessageTranslationSource {

    MessageTranslationType type();

    /**
     * @param scopeId 길드 ID·대화방 ID·탑 인스턴스 ID ({@link MessageTranslationType} 참고)
     * @param ids 요청한 메시지 ID (중복 없음)
     * @throws MessageTranslationException 로그인 필요(401) 또는 볼 수 없는 scope(403)
     */
    List<TranslatableMessage> load(
            Long scopeId, List<String> ids, MessageTranslationRequester requester);

    /** 숫자 ID 만 골라낸다 (DB 메시지용) — 숫자가 아닌 ID 는 그 scope 에 없는 메시지처럼 빠진다 */
    static List<Long> numericIds(Collection<String> ids) {
        List<Long> result = new ArrayList<>(ids.size());
        for (String id : ids) {
            try {
                result.add(Long.valueOf(id.strip()));
            } catch (NumberFormatException e) {
                // 그 scope 에 없는 메시지와 같다 — 오류 아님
            }
        }
        return result;
    }
}
