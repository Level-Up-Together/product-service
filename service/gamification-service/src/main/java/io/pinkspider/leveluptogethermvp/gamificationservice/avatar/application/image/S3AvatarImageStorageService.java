package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import io.pinkspider.global.config.s3.S3ImageProperties;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * S3 + CloudFront CDN 저장 (prod). 키 {@code avatar/part/{uuid}.png}, URL 은 {@code cdn-base-url} 기준.
 */
@Service
@Profile("prod")
@Primary
@Slf4j
@RequiredArgsConstructor
public class S3AvatarImageStorageService implements AvatarImageStorageService {
    static final String KEY_PREFIX = "avatar/" + PART_FOLDER + "/";

    private final S3Client s3Client;
    private final S3ImageProperties s3Properties;

    @Override
    public String storePart(byte[] png) {
        String key = KEY_PREFIX + AvatarImageFiles.newFilename();
        try {
            PutObjectRequest request =
                    PutObjectRequest.builder()
                            .bucket(s3Properties.getBucket())
                            .key(key)
                            .contentType(AvatarImageFiles.CONTENT_TYPE)
                            .cacheControl("public, max-age=31536000, immutable")
                            .build();
            s3Client.putObject(request, RequestBody.fromBytes(png));
            log.info("아바타 그림 S3 저장: key={}, size={}", key, png.length);
            return ownedPrefix() + key.substring(KEY_PREFIX.length());
        } catch (RuntimeException e) {
            log.error("아바타 그림 S3 저장 실패: key={}", key, e);
            throw AvatarException.of(AvatarError.IMAGE_SAVE_FAILED);
        }
    }

    @Override
    public boolean isOwned(String url) {
        return AvatarImageFiles.isIssued(url, ownedPrefix());
    }

    @Override
    public void delete(String url) {
        if (!isOwned(url)) {
            log.debug("아바타 그림 S3 삭제 대상 아님: {}", url);
            return;
        }
        String key = KEY_PREFIX + url.substring(ownedPrefix().length());
        try {
            s3Client.deleteObject(
                    DeleteObjectRequest.builder()
                            .bucket(s3Properties.getBucket())
                            .key(key)
                            .build());
            log.info("아바타 그림 S3 삭제: key={}", key);
        } catch (RuntimeException e) {
            log.warn("아바타 그림 S3 삭제 실패: key={}", key, e);
        }
    }

    @Override
    public Optional<byte[]> read(String url) {
        if (!isOwned(url)) {
            log.warn("아바타 그림 S3 읽기 대상 아님: {}", url);
            return Optional.empty();
        }
        String key = KEY_PREFIX + url.substring(ownedPrefix().length());
        try {
            return Optional.of(
                    s3Client.getObjectAsBytes(
                                    GetObjectRequest.builder()
                                            .bucket(s3Properties.getBucket())
                                            .key(key)
                                            .build())
                            .asByteArray());
        } catch (RuntimeException e) {
            log.warn("아바타 그림 S3 읽기 실패: key={}", key, e);
            return Optional.empty();
        }
    }

    private String ownedPrefix() {
        return s3Properties.getCdnBaseUrl() + "/" + KEY_PREFIX;
    }
}
