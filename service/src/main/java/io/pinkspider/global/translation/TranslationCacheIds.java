package io.pinkspider.global.translation;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 문자열 ID(UUID 등)를 번역 캐시 ID({@code content_translation.content_id}, BIGINT)로 바꾼다 — ID 의 SHA-256 앞
 * 8바이트(양수 63비트). LUT-894 탑 채팅 메시지 ID 에서 처음 썼고, LUT-937 자기소개(유저 ID)도 같은 규칙이다.
 *
 * <p>두 ID 가 같은 값이 돼도 캐시는 원문 해시가 같을 때만 쓰이므로 다른 글의 번역이 나가지 않는다(서로의 캐시 행을 덮어 캐시가 한 번 빗나갈 뿐).
 */
public final class TranslationCacheIds {

    private TranslationCacheIds() {}

    public static long ofString(String id) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(id.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest, 0, Long.BYTES).getLong() & Long.MAX_VALUE;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 알고리즘을 사용할 수 없습니다.", e);
        }
    }
}
