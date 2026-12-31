package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.config.s3.S3ImageProperties;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@ExtendWith(MockitoExtension.class)
@DisplayName("S3AvatarImageStorageService")
class S3AvatarImageStorageServiceTest {
    private static final String CDN = "https://images.level-up-together.com";
    private static final String UUID = "0b6f8c1e-5d2a-4f0e-9a7b-3c1d2e4f5a6b";

    @Mock private S3Client s3Client;
    private S3AvatarImageStorageService storage;

    @BeforeEach
    void setUp() {
        S3ImageProperties s3Properties = new S3ImageProperties();
        s3Properties.setBucket("lut-images-prod");
        s3Properties.setCdnBaseUrl(CDN);
        storage = new S3AvatarImageStorageService(s3Client, s3Properties);
    }

    @Test
    @DisplayName("저장: avatar/part/{uuid}.png 키로 올리고 CDN 절대 URL 을 돌려준다")
    void store() {
        String url = storage.storePart(new byte[] {1, 2});

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));
        assertThat(captor.getValue().key()).matches("avatar/part/[0-9a-f-]{36}\\.png");
        assertThat(captor.getValue().bucket()).isEqualTo("lut-images-prod");
        assertThat(captor.getValue().contentType()).isEqualTo("image/png");
        assertThat(captor.getValue().cacheControl()).contains("immutable");
        assertThat(url).isEqualTo(CDN + "/" + captor.getValue().key());
        assertThat(storage.isOwned(url)).isTrue();
    }

    @Test
    @DisplayName("S3 가 실패하면 500 121127")
    void storeFailure() {
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(SdkClientException.create("network"));

        assertThatThrownBy(() -> storage.storePart(new byte[] {1}))
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> assertThat(e.getError()).isEqualTo(AvatarError.IMAGE_SAVE_FAILED));
    }

    @Test
    @DisplayName("발급한 주소만 내 것 — 다른 키·경로 문자·다른 호스트는 아니다")
    void isOwned() {
        assertThat(storage.isOwned(CDN + "/avatar/part/" + UUID + ".png")).isTrue();
        assertThat(storage.isOwned(null)).isFalse();
        assertThat(storage.isOwned(CDN + "/shop-items/" + UUID + ".png")).isFalse();
        assertThat(storage.isOwned(CDN + "/avatar/part/../" + UUID + ".png")).isFalse();
        assertThat(storage.isOwned(CDN + "/avatar/part/" + UUID + ".webp")).isFalse();
        assertThat(storage.isOwned("https://evil.example.com/avatar/part/" + UUID + ".png"))
                .isFalse();
    }

    @Test
    @DisplayName("삭제: 발급한 주소면 그 키를 지우고, 남의 주소는 S3 를 부르지 않는다")
    void delete() {
        storage.delete(CDN + "/avatar/part/" + UUID + ".png");

        ArgumentCaptor<DeleteObjectRequest> captor =
                ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client).deleteObject(captor.capture());
        assertThat(captor.getValue().key()).isEqualTo("avatar/part/" + UUID + ".png");
        assertThat(captor.getValue().bucket()).isEqualTo("lut-images-prod");

        storage.delete(CDN + "/tower/npc/" + UUID + ".png");
        storage.delete(null);
        verify(s3Client).deleteObject(any(DeleteObjectRequest.class)); // 여전히 한 번
    }

    @Test
    @DisplayName("삭제 실패는 warn 로그만 남긴다")
    void deleteFailureIsSwallowed() {
        doThrow(SdkClientException.create("network"))
                .when(s3Client)
                .deleteObject(any(DeleteObjectRequest.class));

        storage.delete(CDN + "/avatar/part/" + UUID + ".png");

        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
        verify(s3Client, never()).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }
}
