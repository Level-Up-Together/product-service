package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartImageInspector.Inspection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AvatarPartImageInspector — 아바타 그림 치수 검사")
class AvatarPartImageInspectorTest {

    private static final int W = AvatarTestPngs.CANVAS_WIDTH;
    private static final int H = AvatarTestPngs.CANVAS_HEIGHT;

    private static Inspection inspect(byte[] png) {
        return AvatarPartImageInspector.inspect(png, W, H);
    }

    private static AvatarException rejected(byte[] png, AvatarError error) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(() -> inspect(png))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Test
    @DisplayName("통과 — 크기와 보이는 픽셀의 범위(양끝 포함)를 돌려준다. bottom 이 발끝 위치다")
    void bounds() {
        Inspection inspection = inspect(AvatarTestPngs.part(120, 40, 270, 294));

        assertThat(inspection.width()).isEqualTo(391);
        assertThat(inspection.height()).isEqualTo(300);
        assertThat(inspection.contentBounds()).isEqualTo(new ContentBounds(120, 40, 270, 294));
    }

    @Test
    @DisplayName("점 하나만 있어도 통과한다 — 범위는 그 점 하나")
    void singlePixel() {
        assertThat(inspect(AvatarTestPngs.part(200, 150, 200, 150)).contentBounds())
                .isEqualTo(new ContentBounds(200, 150, 200, 150));
    }

    @Test
    @DisplayName("반투명 픽셀(알파 1)도 보이는 픽셀로 센다 — 범위가 그 점까지 넓어진다")
    void translucentPixelCounts() {
        // 본체는 (100,100)~(120,120), 떨어진 곳에 알파 1 인 점 하나
        Inspection inspection = inspect(AvatarTestPngs.withPixel(300, 250, 0x01FFFFFF));

        assertThat(inspection.contentBounds()).isEqualTo(new ContentBounds(100, 100, 300, 250));
    }

    @Test
    @DisplayName("모서리 바로 안쪽까지 그린 그림은 통과한다 — 네 모서리 픽셀만 투명하면 된다")
    void contentNextToCorners() {
        assertThat(inspect(AvatarTestPngs.part(1, 0, W - 2, H - 1)).contentBounds())
                .isEqualTo(new ContentBounds(1, 0, W - 2, H - 1));
    }

    @Test
    @DisplayName("팔레트 PNG 도 투명색이 있으면 통과한다")
    void palettePng() {
        assertThat(inspect(AvatarTestPngs.palette(50, 60, 70, 80)).contentBounds())
                .isEqualTo(new ContentBounds(50, 60, 70, 80));
    }

    @Test
    @DisplayName("캔버스 크기가 다르면 400 121123 — 기대 크기와 실제 크기를 싣는다")
    void canvasMismatch() {
        AvatarException e =
                rejected(AvatarTestPngs.sized(390, 300), AvatarError.IMAGE_CANVAS_MISMATCH);

        assertThat(e.getStatus().value()).isEqualTo(400);
        assertThat(e.getMessageArgs()).containsExactly("391", "300", "390", "300");
        assertThat(e.getDetail())
                .isEqualTo(
                        Map.of(
                                "expected_width", 391,
                                "expected_height", 300,
                                "actual_width", 390,
                                "actual_height", 300));

        // 세로만 다른 경우
        assertThat(
                        rejected(AvatarTestPngs.sized(391, 301), AvatarError.IMAGE_CANVAS_MISMATCH)
                                .getDetail())
                .containsEntry("actual_height", 301);
    }

    @Test
    @DisplayName("알파 채널이 없으면 400 121124")
    void noAlpha() {
        rejected(AvatarTestPngs.withoutAlpha(), AvatarError.IMAGE_NO_ALPHA);
    }

    @Test
    @DisplayName("네 모서리 중 하나라도 완전히 투명하지 않으면 400 121125")
    void cornerNotTransparent() {
        int opaque = 0xFF000000;
        rejected(AvatarTestPngs.withPixel(0, 0, opaque), AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
        rejected(
                AvatarTestPngs.withPixel(W - 1, 0, opaque),
                AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
        rejected(
                AvatarTestPngs.withPixel(0, H - 1, opaque),
                AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
        rejected(
                AvatarTestPngs.withPixel(W - 1, H - 1, opaque),
                AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
        // 반투명도 "완전히 투명"이 아니다
        rejected(
                AvatarTestPngs.withPixel(0, 0, 0x10FFFFFF),
                AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
    }

    @Test
    @DisplayName("보이는 픽셀이 하나도 없으면 400 121126")
    void empty() {
        rejected(AvatarTestPngs.empty(), AvatarError.IMAGE_EMPTY);
    }

    @Test
    @DisplayName("앞머리만 PNG 이고 내용이 깨진 파일은 400 121121")
    void corrupted() {
        rejected(AvatarTestPngs.corrupted(), AvatarError.IMAGE_NOT_PNG);
        rejected(new byte[0], AvatarError.IMAGE_NOT_PNG);
    }
}
