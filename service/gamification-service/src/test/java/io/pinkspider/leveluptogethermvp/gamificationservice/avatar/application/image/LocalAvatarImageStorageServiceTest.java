package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("LocalAvatarImageStorageService")
class LocalAvatarImageStorageServiceTest {
    private static final String BASE = "https://dev.level-up-together.com:8443";

    @TempDir Path tempDir;
    private AvatarImageProperties properties;
    private LocalAvatarImageStorageService storage;

    @BeforeEach
    void setUp() {
        properties = new AvatarImageProperties();
        properties.setPath(tempDir.toString());
        properties.setPublicBaseUrl(BASE + "/");
        storage = new LocalAvatarImageStorageService(properties);
    }

    private Path fileOf(String url) {
        return tempDir.resolve("part").resolve(url.substring(url.lastIndexOf('/') + 1));
    }

    @Test
    @DisplayName("기본 설정 — uploads/avatar 폴더와 /uploads/avatar 접두어")
    void defaults() {
        AvatarImageProperties defaults = new AvatarImageProperties();

        assertThat(defaults.getPath()).isEqualTo("./uploads/avatar");
        assertThat(defaults.getUrlPrefix()).isEqualTo("/uploads/avatar");
        assertThat(defaults.getPublicBaseUrl()).isEmpty();
    }

    @Test
    @DisplayName("저장: {path}/part/{uuid}.png 로 쓰고 공개 주소 + 접두어로 절대 URL 을 돌려준다")
    void store() throws IOException {
        String url = storage.storePart(new byte[] {1, 2, 3});

        assertThat(url)
                .matches(
                        "https://dev\\.level-up-together\\.com:8443/uploads/avatar/part/[0-9a-f-]{36}\\.png");
        assertThat(Files.readAllBytes(fileOf(url))).containsExactly(1, 2, 3);
        assertThat(storage.isOwned(url)).isTrue();
        // 두 번 올리면 주소가 다르다
        assertThat(storage.storePart(new byte[] {1, 2, 3})).isNotEqualTo(url);
    }

    @Test
    @DisplayName("공개 주소가 비면 상대 경로를 돌려준다 (경고 로그)")
    void storeWithoutBaseUrl() {
        properties.setPublicBaseUrl(null);
        String relative = storage.storePart(new byte[] {1});
        assertThat(relative).startsWith("/uploads/avatar/part/");
        assertThat(storage.isOwned(relative)).isTrue();

        properties.setPublicBaseUrl("  ");
        assertThat(storage.storePart(new byte[] {1})).startsWith("/uploads/avatar/part/");
    }

    @Test
    @DisplayName("발급한 주소만 내 것 — 다른 호스트·다른 폴더·경로 문자·다른 확장자는 아니다")
    void isOwned() {
        String uuid = "0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b";
        String prefix = BASE + "/uploads/avatar/part/";

        assertThat(storage.isOwned(prefix + uuid + ".png")).isTrue();
        assertThat(storage.isOwned(null)).isFalse();
        assertThat(storage.isOwned("")).isFalse();
        assertThat(storage.isOwned("https://evil.example.com/uploads/avatar/part/" + uuid + ".png"))
                .isFalse();
        assertThat(storage.isOwned(BASE + "/uploads/tower/npc/" + uuid + ".png")).isFalse();
        assertThat(storage.isOwned(prefix + "../" + uuid + ".png")).isFalse();
        assertThat(storage.isOwned(prefix + "sub/" + uuid + ".png")).isFalse();
        assertThat(storage.isOwned(prefix + uuid + ".jpg")).isFalse();
        assertThat(storage.isOwned(prefix + uuid + ".png?x=1")).isFalse();
        assertThat(storage.isOwned(prefix + "hair.png")).isFalse();
        assertThat(storage.isOwned(prefix)).isFalse();
    }

    @Test
    @DisplayName("삭제: 발급한 주소의 파일만 지운다 — 없는 파일·남의 주소는 조용히 넘어간다")
    void delete() {
        String url = storage.storePart(new byte[] {1});
        Path file = fileOf(url);
        assertThat(file).exists();

        storage.delete("https://evil.example.com/x.png");
        storage.delete(null);
        assertThat(file).exists();

        storage.delete(url);
        assertThat(file).doesNotExist();
        // 이미 없는 파일
        storage.delete(url);
    }

    @Test
    @DisplayName("삭제 실패(폴더라 지울 수 없음)는 warn 로그만 남긴다")
    void deleteFailureIsSwallowed() throws IOException {
        String url = storage.storePart(new byte[] {1});
        Path file = fileOf(url);
        Files.delete(file);
        // 같은 이름의 비어 있지 않은 폴더 → deleteIfExists 가 IOException
        Files.createDirectories(file.resolve("child"));

        storage.delete(url);

        assertThat(file).exists();
    }

    @Test
    @DisplayName("저장 실패(폴더를 만들 수 없음)는 500 121127")
    void storeFailure() throws IOException {
        // path 가 폴더가 아니라 파일이면 그 아래 part/ 를 만들 수 없다
        Path blocker = Files.createFile(tempDir.resolve("blocker"));
        properties.setPath(blocker.toString());

        assertThatThrownBy(() -> storage.storePart(new byte[] {1}))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(AvatarError.IMAGE_SAVE_FAILED);
                            assertThat(e.getCode()).isEqualTo("121127");
                            assertThat(e.getStatus().value()).isEqualTo(500);
                        });
    }
}
