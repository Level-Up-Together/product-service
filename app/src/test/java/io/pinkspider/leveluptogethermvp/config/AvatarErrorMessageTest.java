package io.pinkspider.leveluptogethermvp.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.api.ApiResult;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.api.exception.AvatarExceptionHandler;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.http.ResponseEntity;

/**
 * 아바타 아이템 오류 문구 — 어드민 화면은 서버가 준 문구를 그대로 보여 주므로 모든 오류 코드의 문구가 5개 언어 번들에 있어야 하고, 문구 안의 자리({@code
 * {0}}…)가 값으로 채워져 나가야 한다. 실제 번들을 {@code MessageConfig} 와 같은 설정으로 읽어 실제 {@code
 * AvatarExceptionHandler} 가 내는 응답을 확인한다.
 */
class AvatarErrorMessageTest {

    private static ReloadableResourceBundleMessageSource messageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:i18n/errors");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }

    private static ApiResult<?> respond(String language, AvatarException exception) {
        // LocaleInterceptor 가 Accept-Language 로 정해 두는 값과 같은 모양
        LocaleContextHolder.setLocale(Locale.forLanguageTag(language));
        ResponseEntity<Object> response =
                new AvatarExceptionHandler(messageSource()).handle(exception);
        assertThat(response.getStatusCode()).isEqualTo(exception.getStatus());
        return (ApiResult<?>) response.getBody();
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"ko", "en", "ja", "ar", "zh"})
    @DisplayName("모든 오류 코드의 문구가 그 언어 번들에 있고, 자리에 값이 채워져 나간다")
    void everyErrorHasMessage(String language) {
        // 가장 많은 자리를 쓰는 문구가 넷({0}~{3})이라 넷을 넘긴다 — 숫자도 문자열로
        Object[] args = {"391", "300", "512", "640"};
        for (AvatarError error : AvatarError.values()) {
            ApiResult<?> body = respond(language, new AvatarException(error, args, null));

            assertThat(body.getCode()).as(error.name()).isEqualTo(error.code());
            assertThat(body.getMessage())
                    .as(language + " " + error.name())
                    .isNotBlank()
                    .isNotEqualTo(error.messageKey())
                    .doesNotContain("{0}", "{1}", "{2}", "{3}")
                    .doesNotContain("error.avatar");
        }
    }

    @Test
    @DisplayName("오류 코드는 1211 로 시작하고 서로 겹치지 않는다")
    void codesAreUnique() {
        List<String> codes =
                java.util.Arrays.stream(AvatarError.values()).map(AvatarError::code).toList();

        assertThat(codes).doesNotHaveDuplicates().allMatch(code -> code.matches("1211\\d{2}"));
        assertThat(java.util.Arrays.stream(AvatarError.values()).map(AvatarError::messageKey))
                .doesNotHaveDuplicates()
                .allMatch(key -> key.startsWith("error.avatar."));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            value = {
                "ko|그림 크기가 캔버스와 다릅니다. 391x300 이어야 하는데 올린 그림은 512x640 입니다.",
                "en|The image size does not match the canvas. It must be 391x300, but the uploaded"
                        + " image is 512x640.",
                "ja|画像サイズがキャンバスと異なります。391x300 である必要がありますが、アップロードした画像は 512x640 です。",
                "ar|حجم الصورة لا يطابق اللوحة. يجب أن يكون 391x300، لكن الصورة المرفوعة 512x640.",
                "zh|图片尺寸与画布不一致。应为 391x300，但上传的图片为 512x640。"
            },
            delimiter = '|')
    @DisplayName("캔버스 크기가 다르면 기대 크기와 실제 크기가 문구에 그대로(자릿수 구분 없이) 들어간다")
    void canvasMismatch(String language, String expected) throws Exception {
        ApiResult<?> body =
                respond(
                        language,
                        AvatarException.of(
                                AvatarError.IMAGE_CANVAS_MISMATCH,
                                new Object[] {"391", "300", "512", "640"},
                                "expected_width",
                                391,
                                "expected_height",
                                300,
                                "actual_width",
                                512,
                                "actual_height",
                                640));

        assertThat(body.getCode()).isEqualTo("121123");
        assertThat(body.getMessage()).isEqualTo(expected);
        assertThat(body.getValue())
                .isEqualTo(
                        Map.of(
                                "expected_width", 391,
                                "expected_height", 300,
                                "actual_width", 512,
                                "actual_height", 640));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            value = {
                "ko|판매 중이 되려면 채워야 할 항목이 있습니다: NAME_EN, PRICE",
                "en|Some items are required before this can be on sale: NAME_EN, PRICE",
                "ja|販売中にするには、次の項目が必要です: NAME_EN, PRICE",
                "ar|هناك عناصر مطلوبة قبل العرض للبيع: NAME_EN, PRICE",
                "zh|上架前需要补充以下项目：NAME_EN, PRICE"
            },
            delimiter = '|')
    @DisplayName("판매 조건이 모자라면 모자란 항목이 문구와 value.missing 에 실린다")
    void notReady(String language, String expected) throws Exception {
        ApiResult<?> body =
                respond(
                        language,
                        AvatarException.of(
                                AvatarError.NOT_READY_FOR_SALE,
                                new Object[] {"NAME_EN, PRICE"},
                                "missing",
                                List.of("NAME_EN", "PRICE")));

        assertThat(body.getCode()).isEqualTo("121112");
        assertThat(body.getMessage()).isEqualTo(expected);
        assertThat(body.getValue()).isEqualTo(Map.of("missing", List.of("NAME_EN", "PRICE")));
    }

    @Test
    @DisplayName("용량 초과 문구의 숫자는 큰 값이어도 자릿수 구분 기호 없이 나간다")
    void tooLargeKeepsDigits() throws Exception {
        ApiResult<?> body =
                respond(
                        "en",
                        AvatarException.of(
                                AvatarError.IMAGE_TOO_LARGE,
                                new Object[] {"2048"},
                                "max_bytes",
                                2_097_152L,
                                "size_bytes",
                                3_000_000L));

        assertThat(body.getMessage())
                .isEqualTo("The file is too large. You can upload up to 2048 KB.");
        // getValue() 는 JSON 으로 한 번 옮긴 값이라 작은 정수는 int 로 읽힌다
        assertThat(body.getValue())
                .isEqualTo(Map.of("max_bytes", 2_097_152, "size_bytes", 3_000_000));
    }
}
