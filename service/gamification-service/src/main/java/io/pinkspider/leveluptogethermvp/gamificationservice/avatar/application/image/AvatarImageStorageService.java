package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import java.util.Optional;

/**
 * 아바타 아이템 그림 저장소. prod 는 S3 + CloudFront CDN({@code avatar/part/} 키), 그 외는 로컬 파일시스템 + 정적 서빙. 저장하는
 * 것은 {@code AvatarPartImageService} 가 검사를 마친 PNG 뿐이라 여기서는 형식을 다시 보지 않는다.
 */
public interface AvatarImageStorageService {

    /** 부위 그림이 놓이는 폴더 — 로컬 {@code {path}/part/}, S3 {@code avatar/part/} */
    String PART_FOLDER = "part";

    /** 검사를 마친 PNG 를 {@code {uuid}.png} 로 저장하고 URL 을 돌려준다. 실패는 500 {@code 121127}. */
    String storePart(byte[] png);

    /** 이 저장소가 발급한 부위 그림 주소인가 — 아이템에 붙일 수 있는 주소·지울 수 있는 주소의 기준 */
    boolean isOwned(String url);

    /** 이 저장소가 발급한 주소면 지운다 (그 밖의 주소는 무시, 실패는 warn 로그만) */
    void delete(String url);

    /**
     * 이 저장소가 발급한 주소의 파일 내용을 읽는다 — 아이템에 붙인 그림의 보이는 범위를 재는 데 쓴다. 발급한 주소가 아니거나 파일이 없거나 읽지 못하면 빈
     * 값이다(warn 로그만, 예외를 던지지 않는다).
     */
    Optional<byte[]> read(String url);
}
