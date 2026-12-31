package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartLayerRepository;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarStoredFileCleaner — 안 쓰게 된 아바타 그림 정리")
class AvatarStoredFileCleanerTest {

    private static final String A = "https://cdn/avatar/part/a.png";
    private static final String B = "https://cdn/avatar/part/b.png";
    private static final String C = "https://cdn/avatar/part/c.png";

    @Mock private AvatarImageStorageService imageStorage;
    @Mock private AvatarPartLayerRepository layerRepository;
    @InjectMocks private AvatarStoredFileCleaner cleaner;

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("트랜잭션 밖이면 바로 지운다 — 아직 쓰는 주소와 다른 아이템이 쓰는 주소는 남긴다")
    void deletesUnusedImmediately() {
        when(imageStorage.isOwned(anyString())).thenReturn(true);
        when(layerRepository.countByImageUrl(A)).thenReturn(0L);
        when(layerRepository.countByImageUrl(C)).thenReturn(1L); // 다른 아이템이 같은 그림을 쓴다

        cleaner.scheduleCleanup(List.of(A, B, C), List.of(B));

        verify(imageStorage).delete(A);
        verify(imageStorage, never()).delete(B);
        verify(imageStorage, never()).delete(C);
        verify(layerRepository, never()).countByImageUrl(B);
    }

    @Test
    @DisplayName("이 저장소가 발급하지 않은 주소는 건드리지 않는다")
    void ignoresForeignUrls() {
        when(imageStorage.isOwned(A)).thenReturn(false);

        cleaner.scheduleCleanup(List.of(A), List.of());

        verify(imageStorage, never()).delete(anyString());
        verifyNoInteractions(layerRepository);
    }

    @Test
    @DisplayName("바뀐 것이 없으면 아무것도 하지 않는다")
    void nothingToClean() {
        cleaner.scheduleCleanup(List.of(), List.of());
        cleaner.scheduleCleanup(List.of(A), List.of(A));

        verifyNoInteractions(imageStorage, layerRepository);
    }

    @Test
    @DisplayName("트랜잭션 안이면 커밋 뒤에 지운다 — 커밋 전에는 파일을 건드리지 않는다")
    void deletesAfterCommit() {
        when(imageStorage.isOwned(A)).thenReturn(true);
        TransactionSynchronizationManager.initSynchronization();

        cleaner.scheduleCleanup(List.of(A), List.of());

        verify(imageStorage, never()).delete(anyString());
        verifyNoInteractions(layerRepository);
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();

        // 롤백이면 afterCommit 이 불리지 않는다 — 불렸을 때만 지운다
        when(layerRepository.countByImageUrl(A)).thenReturn(0L);
        synchronizations.forEach(TransactionSynchronization::afterCommit);

        verify(imageStorage).delete(A);
    }

    @Test
    @DisplayName("정리하다 난 오류는 삼킨다 — 저장은 이미 끝났고 나머지 파일은 계속 정리한다")
    void swallowsCleanupFailure() {
        when(imageStorage.isOwned(anyString())).thenReturn(true);
        when(layerRepository.countByImageUrl(A)).thenThrow(new IllegalStateException("db"));
        when(layerRepository.countByImageUrl(B)).thenReturn(0L);
        when(layerRepository.countByImageUrl(C)).thenReturn(0L);
        doThrow(new IllegalStateException("s3")).when(imageStorage).delete(B);

        assertThatCode(() -> cleaner.scheduleCleanup(List.of(A, B, C), List.of()))
                .doesNotThrowAnyException();

        verify(imageStorage, never()).delete(A);
        verify(imageStorage).delete(B);
        verify(imageStorage).delete(C);
    }
}
