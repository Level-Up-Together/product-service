package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * 아바타 아이템 그림 한 장의 치수 검사(순수 함수). 순서대로 본다:
 *
 * <ol>
 *   <li>캔버스 크기 — 헤더만 읽어 견준다. 크기가 다른 그림은 픽셀을 풀지 않는다(용량은 작아도 픽셀 수가 큰 그림으로 메모리를 채우지 못하게).
 *   <li>투명 배경 — 알파 채널이 있고 네 모서리 픽셀이 완전히 투명하다.
 *   <li>보이는 픽셀(알파 &gt; 0)이 하나 이상 있고, 그 범위를 잰다.
 * </ol>
 */
final class AvatarPartImageInspector {

    private AvatarPartImageInspector() {}

    /** 검사를 통과한 그림의 크기와 보이는 픽셀의 범위 */
    record Inspection(int width, int height, ContentBounds contentBounds) {}

    /**
     * @param png 헤더로 PNG 임을 확인한 파일 내용
     * @throws AvatarException 읽을 수 없는 PNG {@code 121121} · 캔버스 크기 다름 {@code 121123} · 알파 채널 없음
     *     {@code 121124} · 모서리가 투명하지 않음 {@code 121125} · 보이는 픽셀 없음 {@code 121126}
     */
    static Inspection inspect(byte[] png, int canvasWidth, int canvasHeight) {
        BufferedImage image = decode(png, canvasWidth, canvasHeight);
        int width = image.getWidth();
        int height = image.getHeight();
        if (!image.getColorModel().hasAlpha()) {
            throw AvatarException.of(AvatarError.IMAGE_NO_ALPHA);
        }
        int[] argb = image.getRGB(0, 0, width, height, null, 0, width);
        if (alpha(argb[0]) != 0
                || alpha(argb[width - 1]) != 0
                || alpha(argb[(height - 1) * width]) != 0
                || alpha(argb[height * width - 1]) != 0) {
            throw AvatarException.of(AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
        }
        int left = width;
        int top = height;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                if (alpha(argb[row + x]) == 0) {
                    continue;
                }
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = y; // y 는 늘어나기만 하므로 마지막으로 본 줄이 가장 아래다
            }
        }
        if (right < 0) {
            throw AvatarException.of(AvatarError.IMAGE_EMPTY);
        }
        return new Inspection(width, height, new ContentBounds(left, top, right, bottom));
    }

    /** 헤더의 크기가 캔버스와 같을 때만 픽셀을 푼다 */
    private static BufferedImage decode(byte[] png, int canvasWidth, int canvasHeight) {
        try (ImageInputStream input =
                ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
            ImageReader reader = ImageIO.getImageReadersByFormatName("png").next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width != canvasWidth || height != canvasHeight) {
                    throw AvatarException.of(
                            AvatarError.IMAGE_CANVAS_MISMATCH,
                            new Object[] {
                                String.valueOf(canvasWidth),
                                String.valueOf(canvasHeight),
                                String.valueOf(width),
                                String.valueOf(height)
                            },
                            "expected_width",
                            canvasWidth,
                            "expected_height",
                            canvasHeight,
                            "actual_width",
                            width,
                            "actual_height",
                            height);
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (AvatarException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // 헤더 8바이트만 PNG 이고 나머지가 깨진 파일
            throw AvatarException.of(AvatarError.IMAGE_NOT_PNG);
        }
    }

    private static int alpha(int argb) {
        return argb >>> 24;
    }
}
