package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * 로컬 파일시스템 저장 (prod 외). {@code {path}/part/{uuid}.png} 에 두고 {@code AvatarImageWebConfig} 가 정적 서빙한다.
 */
@Service
@Profile("!prod")
@Slf4j
@RequiredArgsConstructor
public class LocalAvatarImageStorageService implements AvatarImageStorageService {
    private final AvatarImageProperties properties;

    @Override
    public String storePart(byte[] png) {
        String filename = AvatarImageFiles.newFilename();
        try {
            Path dir = partDir();
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            Files.write(target, png);
            String url = ownedPrefix() + filename;
            if (baseUrl().isEmpty()) {
                log.warn(
                        "app.upload.avatar-image.public-base-url 이 비어 있어 상대 경로를 돌려준다 — 화면이 다른 출처에서"
                                + " 그림을 읽으려면 절대 주소가 필요하다: {}",
                        url);
            }
            log.info("아바타 그림 저장: path={}, size={}", target, png.length);
            return url;
        } catch (IOException e) {
            log.error("아바타 그림 저장 실패", e);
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
            log.debug("아바타 그림 삭제 대상 아님: {}", url);
            return;
        }
        // isOwned 가 {uuid}.png 한 단계만 통과시키므로 업로드 폴더 밖을 가리킬 수 없다
        Path target = partDir().resolve(url.substring(ownedPrefix().length()));
        try {
            if (Files.deleteIfExists(target)) {
                log.info("아바타 그림 삭제: path={}", target);
            }
        } catch (IOException e) {
            log.warn("아바타 그림 삭제 실패: path={}", target, e);
        }
    }

    @Override
    public Optional<byte[]> read(String url) {
        if (!isOwned(url)) {
            log.warn("아바타 그림 읽기 대상 아님: {}", url);
            return Optional.empty();
        }
        Path target = partDir().resolve(url.substring(ownedPrefix().length()));
        try {
            return Optional.of(Files.readAllBytes(target));
        } catch (IOException e) {
            log.warn("아바타 그림 읽기 실패: path={}", target, e);
            return Optional.empty();
        }
    }

    private Path partDir() {
        return Paths.get(properties.getPath(), PART_FOLDER);
    }

    private String ownedPrefix() {
        return baseUrl() + properties.getUrlPrefix() + "/" + PART_FOLDER + "/";
    }

    private String baseUrl() {
        String base = properties.getPublicBaseUrl();
        if (base == null) {
            return "";
        }
        base = base.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }
}
