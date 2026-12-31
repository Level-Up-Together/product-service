package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;

/** 테스트 안에서 만드는 작은 PNG — 실제 파일을 저장소에 두지 않는다 */
public final class AvatarTestPngs {

    public static final int CANVAS_WIDTH = 391;
    public static final int CANVAS_HEIGHT = 300;

    /** 불투명한 파란색 */
    private static final int OPAQUE = 0xFF3366CC;

    private AvatarTestPngs() {}

    /** 투명 배경 위에 (left, top)~(right, bottom) 을 양끝 포함으로 칠한 캔버스 크기 그림 */
    public static byte[] part(int left, int top, int right, int bottom) {
        return encode(filled(CANVAS_WIDTH, CANVAS_HEIGHT, left, top, right, bottom));
    }

    /** 크기가 다른 투명 배경 그림 */
    public static byte[] sized(int width, int height) {
        return encode(filled(width, height, 1, 1, width - 2, height - 2));
    }

    /** 보이는 픽셀이 하나도 없는 캔버스 크기 그림 */
    public static byte[] empty() {
        return encode(new BufferedImage(CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_INT_ARGB));
    }

    /** 알파 채널이 없는 캔버스 크기 그림 */
    public static byte[] withoutAlpha() {
        BufferedImage image =
                new BufferedImage(CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_INT_RGB);
        image.setRGB(10, 10, 0x3366CC);
        return encode(image);
    }

    /** 투명 배경인데 한 점만 다른 값(알파 포함 ARGB)으로 찍은 그림 */
    public static byte[] withPixel(int x, int y, int argb) {
        BufferedImage image = filled(CANVAS_WIDTH, CANVAS_HEIGHT, 100, 100, 120, 120);
        image.setRGB(x, y, argb);
        return encode(image);
    }

    /** 팔레트(색 번호) PNG — 0번 색이 투명, 1번 색이 불투명. (left, top)~(right, bottom) 을 1번 색으로 칠한다 */
    public static byte[] palette(int left, int top, int right, int bottom) {
        byte[] red = {0, (byte) 0x33};
        byte[] green = {0, (byte) 0x66};
        byte[] blue = {0, (byte) 0xCC};
        byte[] alpha = {0, (byte) 0xFF};
        IndexColorModel colors = new IndexColorModel(1, 2, red, green, blue, alpha);
        BufferedImage image =
                new BufferedImage(
                        CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_BYTE_BINARY, colors);
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                image.getRaster().setSample(x, y, 0, 1);
            }
        }
        return encode(image);
    }

    /** 앞 8바이트만 PNG 이고 나머지는 쓰레기인 파일 */
    public static byte[] corrupted() {
        byte[] bytes = new byte[64];
        byte[] signature = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(signature, 0, bytes, 0, signature.length);
        for (int i = signature.length; i < bytes.length; i++) {
            bytes[i] = (byte) (i * 7);
        }
        return bytes;
    }

    private static BufferedImage filled(
            int width, int height, int left, int top, int right, int bottom) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                image.setRGB(x, y, OPAQUE);
            }
        }
        return image;
    }

    private static byte[] encode(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", out)) {
                throw new IllegalStateException("PNG writer not found");
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
