package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import java.util.UUID;
import java.util.regex.Pattern;

/** 로컬·S3 저장소가 같이 쓰는 파일 이름 규칙 */
final class AvatarImageFiles {

    static final String CONTENT_TYPE = "image/png";

    /** 서버가 지은 이름만 — {@code {uuid}.png}. 경로 문자(슬래시·점 두 개)가 들어갈 수 없다 */
    private static final Pattern FILENAME =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.png");

    private AvatarImageFiles() {}

    /** UUID 파일 이름 — 내용이 바뀌지 않으므로 CDN·브라우저가 오래 캐시해도 된다(바꾸면 주소가 바뀐다) */
    static String newFilename() {
        return UUID.randomUUID() + ".png";
    }

    /** {@code prefix} 로 시작하고 나머지가 서버가 지은 파일 이름인가 */
    static boolean isIssued(String url, String prefix) {
        return url != null
                && url.startsWith(prefix)
                && FILENAME.matcher(url.substring(prefix.length())).matches();
    }
}
