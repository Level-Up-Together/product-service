package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.global.image.ImageContentValidator;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse.ContentBounds;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarPartImageService — 아바타 그림 올리기")
class AvatarPartImageServiceTest {

    private static final String URL =
            "https://images.level-up-together.com/avatar/part/0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b.png";

    @Mock private AvatarImageStorageService storage;
    private AvatarPartProperties properties;
    private AvatarPartImageService service;

    @BeforeEach
    void setUp() {
        properties = new AvatarPartProperties();
        // 형식 판정은 진짜 검증기로 — 파일 헤더를 실제로 읽는다
        service = new AvatarPartImageService(storage, new ImageContentValidator(), properties);
    }

    private static MockMultipartFile file(String name, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", name, contentType, bytes);
    }

    private AvatarException rejected(MultipartFile file, AvatarError error) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(() -> service.upload(file))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        verifyNoInteractions(storage);
        return caught[0];
    }

    @Test
    @DisplayName("기본 규격은 391x300 캔버스, 2MB")
    void defaults() {
        assertThat(properties.getCanvasWidth()).isEqualTo(391);
        assertThat(properties.getCanvasHeight()).isEqualTo(300);
        assertThat(properties.getImage().getMaxBytes()).isEqualTo(2L * 1024 * 1024);
    }

    @Test
    @DisplayName("통과한 그림을 그대로 저장하고 주소·크기·용량·보이는 범위를 돌려준다")
    void upload() {
        byte[] png = AvatarTestPngs.part(120, 40, 270, 294);
        when(storage.storePart(any())).thenReturn(URL);

        AvatarPartImageUploadResponse response = service.upload(file("hair.png", "image/png", png));

        verify(storage).storePart(png);
        assertThat(response.url()).isEqualTo(URL);
        assertThat(response.width()).isEqualTo(391);
        assertThat(response.height()).isEqualTo(300);
        assertThat(response.sizeBytes()).isEqualTo(png.length);
        assertThat(response.contentBounds()).isEqualTo(new ContentBounds(120, 40, 270, 294));
    }

    @Test
    @DisplayName("확장자·Content-Type 이 아니라 파일 헤더로 본다 — 이름이 jpg 여도 내용이 PNG 면 받는다")
    void headerDecidesNotExtension() {
        when(storage.storePart(any())).thenReturn(URL);

        assertThat(
                        service.upload(
                                        file(
                                                "hair.jpg",
                                                "image/jpeg",
                                                AvatarTestPngs.part(10, 10, 20, 20)))
                                .url())
                .isEqualTo(URL);
    }

    @Test
    @DisplayName("파일이 없거나 비었으면 400 121120")
    void fileRequired() {
        rejected(null, AvatarError.IMAGE_FILE_REQUIRED);
        rejected(file("hair.png", "image/png", new byte[0]), AvatarError.IMAGE_FILE_REQUIRED);
    }

    @Test
    @DisplayName("용량 상한을 넘으면 400 121122 — 상한과 실제 용량을 싣는다(상한과 같으면 통과)")
    void tooLarge() {
        byte[] png = AvatarTestPngs.part(10, 10, 20, 20);
        properties.getImage().setMaxBytes(png.length - 1L);

        AvatarException e =
                rejected(file("hair.png", "image/png", png), AvatarError.IMAGE_TOO_LARGE);
        assertThat(e.getDetail())
                .isEqualTo(Map.of("max_bytes", png.length - 1L, "size_bytes", (long) png.length));
        assertThat(e.getMessageArgs()).containsExactly(String.valueOf((png.length - 1L) / 1024));

        properties.getImage().setMaxBytes(png.length);
        when(storage.storePart(any())).thenReturn(URL);
        assertThat(service.upload(file("hair.png", "image/png", png)).url()).isEqualTo(URL);
    }

    @Test
    @DisplayName("PNG 가 아니면 400 121121 — 이름·Content-Type 이 png 여도 내용이 JPEG·글자면 거절")
    void notPng() {
        byte[] jpegHeader = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F'};
        rejected(file("hair.png", "image/png", jpegHeader), AvatarError.IMAGE_NOT_PNG);
        rejected(
                file("hair.png", "image/png", "not an image".getBytes()),
                AvatarError.IMAGE_NOT_PNG);
        rejected(
                file("hair.png", "image/png", AvatarTestPngs.corrupted()),
                AvatarError.IMAGE_NOT_PNG);
    }

    @Test
    @DisplayName("캔버스 크기는 설정값으로 본다 — 다르면 400 121123, 설정을 바꾸면 그 크기를 받는다")
    void canvasFromProperties() {
        byte[] small = AvatarTestPngs.sized(64, 64);

        AvatarException e =
                rejected(file("hair.png", "image/png", small), AvatarError.IMAGE_CANVAS_MISMATCH);
        assertThat(e.getDetail())
                .containsEntry("expected_width", 391)
                .containsEntry("actual_width", 64);

        properties.setCanvasWidth(64);
        properties.setCanvasHeight(64);
        when(storage.storePart(any())).thenReturn(URL);
        AvatarPartImageUploadResponse response =
                service.upload(file("hair.png", "image/png", small));
        assertThat(response.width()).isEqualTo(64);
        assertThat(response.contentBounds()).isEqualTo(new ContentBounds(1, 1, 62, 62));
    }

    @Test
    @DisplayName("투명 배경이 아니거나 빈 그림이면 저장하지 않는다 — 121124·121125·121126")
    void transparencyAndEmpty() {
        rejected(
                file("hair.png", "image/png", AvatarTestPngs.withoutAlpha()),
                AvatarError.IMAGE_NO_ALPHA);
        rejected(
                file("hair.png", "image/png", AvatarTestPngs.withPixel(0, 0, 0xFF000000)),
                AvatarError.IMAGE_CORNER_NOT_TRANSPARENT);
        rejected(file("hair.png", "image/png", AvatarTestPngs.empty()), AvatarError.IMAGE_EMPTY);
    }

    @Test
    @DisplayName("파일 내용을 읽다가 실패하면 400 121120")
    void readFailure() throws IOException {
        byte[] png = AvatarTestPngs.part(10, 10, 20, 20);
        MultipartFile broken = mock(MultipartFile.class);
        when(broken.isEmpty()).thenReturn(false);
        when(broken.getSize()).thenReturn((long) png.length);
        when(broken.getInputStream()).thenReturn(new ByteArrayInputStream(png));
        when(broken.getBytes()).thenThrow(new IOException("disk"));

        rejected(broken, AvatarError.IMAGE_FILE_REQUIRED);
    }

    @Test
    @DisplayName("저장소가 실패하면 그 오류(500 121127)가 그대로 나간다")
    void storageFailure() {
        when(storage.storePart(any())).thenThrow(AvatarException.of(AvatarError.IMAGE_SAVE_FAILED));

        assertThatThrownBy(
                        () ->
                                service.upload(
                                        file(
                                                "hair.png",
                                                "image/png",
                                                AvatarTestPngs.part(10, 10, 20, 20))))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(AvatarError.IMAGE_SAVE_FAILED);
                            assertThat(e.getStatus().value()).isEqualTo(500);
                        });
    }
}
