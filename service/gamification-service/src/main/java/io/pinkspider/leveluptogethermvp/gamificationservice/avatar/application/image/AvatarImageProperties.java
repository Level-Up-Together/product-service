package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 아바타 그림 저장 설정. prod 는 S3 {@code avatar/part/} 키 + CDN, 그 외는 로컬 폴더({@code {path}/part/}) + {@code
 * public-base-url} 로 절대 주소를 만든다. 파일 크기·캔버스 크기 같은 검사 값은 여기가 아니라 {@code AvatarPartProperties}({@code
 * avatar.part.*})에 있다.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.upload.avatar-image")
public class AvatarImageProperties {
    /** 로컬 저장 경로 (prod 미사용) — 부위 그림은 그 아래 {@code part/} 에 둔다 */
    private String path = "./uploads/avatar";

    /** 로컬 정적 서빙 URL 접두어 */
    private String urlPrefix = "/uploads/avatar";

    /**
     * 로컬 저장소가 절대 URL 을 만들 때 앞에 붙이는 공개 주소 (예 {@code https://dev.level-up-together.com:8443}). 기본값은 탑
     * 이미지와 같은 값({@code app.upload.tower-image.public-base-url})을 따른다(application.yml).
     */
    private String publicBaseUrl = "";
}
