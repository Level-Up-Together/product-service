package io.pinkspider.global.translation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ContentLocaleContextHolder — 요청의 기기·브라우저 언어 (LUT-895)")
class ContentLocaleContextHolderTest {

    @AfterEach
    void tearDown() {
        ContentLocaleContextHolder.reset();
    }

    @Test
    @DisplayName("유효한 헤더는 정규화해 담고, 번역 대상 언어는 Accept-Language 보다 그 값이 먼저다")
    void validHeaderWins() {
        ContentLocaleContextHolder.setFromHeader("es-MX");

        assertThat(ContentLocaleContextHolder.getRequested()).isEqualTo("es");
        assertThat(ContentLocaleContextHolder.targetLocale("ko")).isEqualTo("es");
        assertThat(ContentLocaleContextHolder.targetLocale(null)).isEqualTo("es");
    }

    @Test
    @DisplayName("헤더가 없거나 무효면 비우고 Accept-Language 로 정한다 — 이전 값이 남지 않는다")
    void missingOrInvalidHeaderFallsBack() {
        ContentLocaleContextHolder.setFromHeader("zh-Hant");
        ContentLocaleContextHolder.setFromHeader("../");

        assertThat(ContentLocaleContextHolder.getRequested()).isNull();
        assertThat(ContentLocaleContextHolder.targetLocale("ko-KR,ko;q=0.9")).isEqualTo("ko");

        ContentLocaleContextHolder.setFromHeader("zh-Hant");
        ContentLocaleContextHolder.setFromHeader(null);
        assertThat(ContentLocaleContextHolder.targetLocale(null)).isEqualTo("en");
    }

    @Test
    @DisplayName("reset 하면 비워진다")
    void reset() {
        ContentLocaleContextHolder.setFromHeader("pt-BR");
        ContentLocaleContextHolder.reset();

        assertThat(ContentLocaleContextHolder.getRequested()).isNull();
        assertThat(ContentLocaleContextHolder.targetLocale("ja")).isEqualTo("ja");
    }

    @Test
    @DisplayName("propagating — 맡길 때의 값을 작업 스레드로 옮기고, 끝나면 작업 스레드를 원래대로 비운다")
    void propagatesToWorkerThread() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Executor executor = ContentLocaleContextHolder.propagating(pool);

            ContentLocaleContextHolder.setFromHeader("zh-TW");
            String inWorker =
                    CompletableFuture.supplyAsync(
                                    () -> ContentLocaleContextHolder.targetLocale("en"), executor)
                            .get(5, TimeUnit.SECONDS);

            // 같은 작업 스레드를 실행기 없이 직접 다시 써 보면 값이 남아 있지 않다
            String afterInWorker =
                    pool.submit(ContentLocaleContextHolder::getRequested).get(5, TimeUnit.SECONDS);

            ContentLocaleContextHolder.reset();
            String withoutHeader =
                    CompletableFuture.supplyAsync(
                                    () -> ContentLocaleContextHolder.targetLocale("ko"), executor)
                            .get(5, TimeUnit.SECONDS);

            assertThat(inWorker).isEqualTo("zh-TW");
            assertThat(afterInWorker).isNull();
            assertThat(withoutHeader).isEqualTo("ko");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("propagating — 같은 스레드에서 바로 실행하는 실행기여도 작업 뒤 원래 값을 되돌린다(작업이 실패해도)")
    void restoresOnDirectExecutor() {
        Executor direct = ContentLocaleContextHolder.propagating(Runnable::run);
        ContentLocaleContextHolder.setFromHeader("es");

        direct.execute(() -> assertThat(ContentLocaleContextHolder.getRequested()).isEqualTo("es"));
        assertThatThrownBy(
                        () ->
                                direct.execute(
                                        () -> {
                                            throw new IllegalStateException("boom");
                                        }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(ContentLocaleContextHolder.getRequested()).isEqualTo("es");
    }
}
