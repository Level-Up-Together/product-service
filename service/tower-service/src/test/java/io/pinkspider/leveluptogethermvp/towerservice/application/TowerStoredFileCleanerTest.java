package io.pinkspider.leveluptogethermvp.towerservice.application;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.towerservice.application.image.TowerImageStorageService;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorPixelArtRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerFloorRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcFormRepository;
import io.pinkspider.leveluptogethermvp.towerservice.infrastructure.TowerNpcRepository;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TowerStoredFileCleanerTest {

    private static final String SHEET = "https://cdn.test/tower/npc-motion/cat.webp";

    @Mock private TowerImageStorageService imageStorage;
    @Mock private TowerFloorRepository towerFloorRepository;
    @Mock private TowerNpcRepository towerNpcRepository;
    @Mock private TowerNpcFormRepository towerNpcFormRepository;
    @Mock private TowerFloorPixelArtRepository towerFloorPixelArtRepository;

    @InjectMocks private TowerStoredFileCleaner cleaner;

    @Test
    @DisplayName("LUT-864: 다른 NPC 가 움직이는 그림 시트로 쓰는 파일은 남기고, 아무도 안 쓰면 지운다(트랜잭션 밖이면 바로)")
    void motionSheetReference() {
        when(imageStorage.isOwned(SHEET)).thenReturn(true);
        when(towerNpcRepository.countByMotionSheetUrl(SHEET)).thenReturn(1L);
        cleaner.scheduleCleanup(Set.of(SHEET), Set.of());
        verify(imageStorage, never()).delete(SHEET);

        when(towerNpcRepository.countByMotionSheetUrl(SHEET)).thenReturn(0L);
        cleaner.scheduleCleanup(Set.of(SHEET), Set.of());
        verify(imageStorage).delete(SHEET);
    }

    @Test
    @DisplayName(
            "LUT-879: 걷는 그림 시트·산책 영역 마스크로 쓰는 파일은 남긴다 — 서 있는 그림에서 빠진 시트도 걷는 그림이 쓰면 유지, 아무도 안"
                    + " 쓰면 지운다")
    void walkReferences() {
        String mask = "https://cdn.test/tower/mask/walk.png";
        when(imageStorage.isOwned(SHEET)).thenReturn(true);
        when(imageStorage.isOwned(mask)).thenReturn(true);

        // 서 있는 그림으로는 아무도 안 쓰지만(0) 걷는 그림으로 쓰는 NPC 가 있다
        when(towerNpcRepository.countByWalkMotionSheetUrl(SHEET)).thenReturn(1L);
        cleaner.scheduleCleanup(Set.of(SHEET), Set.of());
        verify(imageStorage, never()).delete(SHEET);

        when(towerNpcRepository.countByWalkMaskUrl(mask)).thenReturn(1L);
        cleaner.scheduleCleanup(Set.of(mask), Set.of());
        verify(imageStorage, never()).delete(mask);

        when(towerNpcRepository.countByWalkMotionSheetUrl(SHEET)).thenReturn(0L);
        cleaner.scheduleCleanup(Set.of(SHEET), Set.of());
        verify(imageStorage).delete(SHEET);

        when(towerNpcRepository.countByWalkMaskUrl(mask)).thenReturn(0L);
        cleaner.scheduleCleanup(Set.of(mask), Set.of());
        verify(imageStorage).delete(mask);
    }

    @Test
    @DisplayName("아직 쓰는 주소(stillUsed)·우리 저장소가 아닌 주소는 후보가 아니다")
    void notCandidates() {
        cleaner.scheduleCleanup(Set.of(SHEET), Set.of(SHEET));
        when(imageStorage.isOwned("https://other.cdn/cat.webp")).thenReturn(false);
        cleaner.scheduleCleanup(Set.of("https://other.cdn/cat.webp"), Set.of());
        verify(imageStorage, never()).delete(org.mockito.ArgumentMatchers.anyString());
    }
}
