package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 아이템에 붙인 그림의 보이는 범위({@code content_bounds})를 채운다. 범위가 비어 있는 그림만 — 새로 들어온 그림, 주소가 바뀐 그림({@link
 * AvatarPartLayer} 가 주소를 바꿀 때 범위를 비운다), 예전에 재지 못한 그림 — 저장소에서 파일을 다시 읽어 그림 올리기와 같은 검사기로 잰다. 범위가 이미
 * 있는 그림은 읽지 않는다.
 *
 * <p><b>재지 못해도 아이템 저장을 막지 않는다</b>: 파일을 못 읽었거나 검사에 걸리면 범위를 비워 둔다(warn 로그) — 화면은 그 그림을 캔버스 전체로 본다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AvatarLayerBoundsMeasurer {

    private final AvatarImageStorageService imageStorage;
    private final AvatarPartProperties properties;

    /** 범위가 비어 있는 그림을 재서 채운다 */
    public void fillMissing(AvatarPart part) {
        for (AvatarPartLayer layer : part.getLayers()) {
            if (layer.hasContentBounds()) {
                continue;
            }
            ContentBounds bounds = measure(layer.getImageUrl());
            if (bounds != null) {
                layer.changeContentBounds(
                        bounds.left(), bounds.top(), bounds.right(), bounds.bottom());
            }
        }
    }

    /** 그림의 보이는 범위 — 읽지 못했거나 잴 수 없으면 null */
    private ContentBounds measure(String imageUrl) {
        try {
            byte[] png = imageStorage.read(imageUrl).orElse(null);
            if (png == null) {
                log.warn("아바타 그림의 보이는 범위를 재지 못함(파일을 읽지 못함): url={}", imageUrl);
                return null;
            }
            return AvatarPartImageInspector.inspect(
                            png, properties.getCanvasWidth(), properties.getCanvasHeight())
                    .contentBounds();
        } catch (RuntimeException e) {
            log.warn("아바타 그림의 보이는 범위를 재지 못함: url={}", imageUrl, e);
            return null;
        }
    }
}
