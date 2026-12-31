package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarContentBounds;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPartLayer;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarLayerBoundsMeasurer — 그림의 보이는 범위 채우기")
class AvatarLayerBoundsMeasurerTest {

    @Mock private AvatarImageStorageService imageStorage;
    private AvatarLayerBoundsMeasurer measurer;

    @BeforeEach
    void setUp() {
        measurer = new AvatarLayerBoundsMeasurer(imageStorage, new AvatarPartProperties());
    }

    private static AvatarPart hatWith(String frontUrl, String sideUrl) {
        AvatarPart part =
                AvatarPart.builder()
                        .slot(AvatarSlot.HAT)
                        .saleStatus(AvatarSaleStatus.DRAFT)
                        .sortOrder(0)
                        .build();
        part.replaceLayers(
                List.of(
                        new AvatarPartLayerSpec(
                                AvatarGender.UNISEX,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.HAT,
                                frontUrl),
                        new AvatarPartLayerSpec(
                                AvatarGender.UNISEX,
                                AvatarDirection.SIDE,
                                AvatarLayerPosition.HAT,
                                sideUrl)));
        return part;
    }

    private static AvatarPartLayer layer(AvatarPart part, AvatarDirection direction) {
        return part.getLayers().stream()
                .filter(l -> l.getDirection() == direction)
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("범위가 비어 있는 그림을 저장소에서 읽어 잰다 — 그림 올리기와 같은 값이다")
    void fillsMissing() {
        AvatarPart part = hatWith("/a.png", "/b.png");
        when(imageStorage.read("/a.png"))
                .thenReturn(Optional.of(AvatarTestPngs.part(150, 8, 240, 60)));
        when(imageStorage.read("/b.png"))
                .thenReturn(Optional.of(AvatarTestPngs.part(10, 20, 30, 40)));

        measurer.fillMissing(part);

        assertThat(AvatarContentBounds.of(layer(part, AvatarDirection.FRONT)))
                .isEqualTo(new AvatarContentBounds(150, 8, 240, 60));
        assertThat(AvatarContentBounds.of(layer(part, AvatarDirection.SIDE)))
                .isEqualTo(new AvatarContentBounds(10, 20, 30, 40));
    }

    @Test
    @DisplayName("범위가 이미 있는 그림은 다시 읽지 않는다 — 주소가 바뀌면 범위가 비워져 다시 잰다")
    void skipsMeasured() {
        AvatarPart part = hatWith("/a.png", "/b.png");
        layer(part, AvatarDirection.FRONT).changeContentBounds(1, 2, 3, 4);
        layer(part, AvatarDirection.SIDE).changeContentBounds(5, 6, 7, 8);

        measurer.fillMissing(part);

        verifyNoInteractions(imageStorage);
        assertThat(AvatarContentBounds.of(layer(part, AvatarDirection.FRONT)))
                .isEqualTo(new AvatarContentBounds(1, 2, 3, 4));

        // 정면 그림만 바꾼다 — 그 그림의 범위만 비워지고 다시 잰다
        part.replaceLayers(
                List.of(
                        new AvatarPartLayerSpec(
                                AvatarGender.UNISEX,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.HAT,
                                "/c.png"),
                        new AvatarPartLayerSpec(
                                AvatarGender.UNISEX,
                                AvatarDirection.SIDE,
                                AvatarLayerPosition.HAT,
                                "/b.png")));
        assertThat(layer(part, AvatarDirection.FRONT).hasContentBounds()).isFalse();
        assertThat(layer(part, AvatarDirection.SIDE).hasContentBounds()).isTrue();
        when(imageStorage.read("/c.png"))
                .thenReturn(Optional.of(AvatarTestPngs.part(9, 9, 19, 19)));

        measurer.fillMissing(part);

        assertThat(AvatarContentBounds.of(layer(part, AvatarDirection.FRONT)))
                .isEqualTo(new AvatarContentBounds(9, 9, 19, 19));
        assertThat(AvatarContentBounds.of(layer(part, AvatarDirection.SIDE)))
                .isEqualTo(new AvatarContentBounds(5, 6, 7, 8));
        verify(imageStorage, never()).read("/b.png");
    }

    @Test
    @DisplayName("재지 못해도 예외를 내지 않고 범위를 비워 둔다 — 파일 없음·캔버스 크기 다름·저장소 오류")
    void leavesNullOnFailure() {
        AvatarPart missing = hatWith("/missing.png", "/wrong-size.png");
        when(imageStorage.read("/missing.png")).thenReturn(Optional.empty());
        when(imageStorage.read("/wrong-size.png"))
                .thenReturn(Optional.of(AvatarTestPngs.sized(64, 64)));

        measurer.fillMissing(missing);

        assertThat(missing.getLayers()).noneMatch(AvatarPartLayer::hasContentBounds);
        assertThat(AvatarContentBounds.of(layer(missing, AvatarDirection.FRONT))).isNull();

        AvatarPart broken = hatWith("/boom.png", "/ok.png");
        when(imageStorage.read(anyString())).thenThrow(new IllegalStateException("s3 down"));

        measurer.fillMissing(broken);

        assertThat(broken.getLayers()).noneMatch(AvatarPartLayer::hasContentBounds);
    }
}
