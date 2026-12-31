package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.global.image.ImageContentValidator;
import io.pinkspider.global.image.ImageContentValidator.ImageFormat;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPartImageInspector.Inspection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartImageUploadResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 어드민 아바타 아이템 그림 올리기. 검사 순서: 파일 있음 → 용량 → PNG(확장자·Content-Type 이 아니라 파일 헤더) → 캔버스 크기 → 투명 배경 → 보이는
 * 픽셀. 통과한 그림만 저장하고, 응답의 {@code url} 만 아이템의 {@code layers[].image_url} 로 쓸 수 있다.
 *
 * <p>어드민 내부 업로드라 {@code @ModerateImage} 검수가 없다 — 형식 검사를 여기서 직접 한다.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AvatarPartImageService {
    private final AvatarImageStorageService storage;
    private final ImageContentValidator imageContentValidator;
    private final AvatarPartProperties properties;

    public AvatarPartImageUploadResponse upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw AvatarException.of(AvatarError.IMAGE_FILE_REQUIRED);
        }
        long maxBytes = properties.getImage().getMaxBytes();
        if (file.getSize() > maxBytes) {
            log.warn("아바타 그림 용량 초과: size={}, max={}", file.getSize(), maxBytes);
            throw AvatarException.of(
                    AvatarError.IMAGE_TOO_LARGE,
                    new Object[] {String.valueOf(maxBytes / 1024)},
                    "max_bytes",
                    maxBytes,
                    "size_bytes",
                    file.getSize());
        }
        if (imageContentValidator.detect(file).filter(ImageFormat.PNG::equals).isEmpty()) {
            log.warn("아바타 그림 형식 거절: file={}", file.getOriginalFilename());
            throw AvatarException.of(AvatarError.IMAGE_NOT_PNG);
        }
        byte[] png = readBytes(file);
        Inspection inspection =
                AvatarPartImageInspector.inspect(
                        png, properties.getCanvasWidth(), properties.getCanvasHeight());
        String url = storage.storePart(png);
        log.info(
                "아바타 그림 업로드: url={}, bytes={}, bounds={}",
                url,
                png.length,
                inspection.contentBounds());
        return new AvatarPartImageUploadResponse(
                url,
                inspection.width(),
                inspection.height(),
                png.length,
                inspection.contentBounds());
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            log.warn("아바타 그림 읽기 실패: file={}, error={}", file.getOriginalFilename(), e.getMessage());
            throw AvatarException.of(AvatarError.IMAGE_FILE_REQUIRED);
        }
    }
}
