package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 아바타 아이템 그림의 규격. 한 부위의 그림 한 장은 <b>캔버스 전체 크기</b>의 투명 배경 PNG 다 — 그 부위만 그리고 나머지는 투명하다. 자리 값이 따로 없고 같은
 * 캔버스를 포개면 맞는다. 규격이 바뀌면 여기 값만 바꾼다(이미 올라간 그림은 다시 검사하지 않는다).
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "avatar.part")
public class AvatarPartProperties {

    /** 캔버스 가로 (픽셀) */
    private int canvasWidth = 391;

    /** 캔버스 세로 (픽셀) */
    private int canvasHeight = 300;

    private Image image = new Image();

    @Getter
    @Setter
    public static class Image {
        /** 그림 파일 용량 상한 (바이트) */
        private long maxBytes = 2L * 1024 * 1024;
    }
}
