package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.image.AvatarImageStorageService;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartLayerRepository;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 아이템 수정·삭제로 더는 쓰지 않는 그림 파일(이 저장소가 발급한 것만)을 <b>커밋 뒤에</b> 지운다. 다른 아이템이 같은 주소를 쓰면 남긴다. 롤백되면 아무것도 지우지
 * 않는다(트랜잭션 밖이면 바로 지운다). 탑 {@code TowerStoredFileCleaner} 와 같은 방식이다.
 *
 * <p>파일 정리는 저장이 끝난 뒤의 뒷정리다 — 여기서 난 오류는 요청을 실패시키지 않는다(warn 로그, 파일은 남는다).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AvatarStoredFileCleaner {

    private final AvatarImageStorageService imageStorage;
    private final AvatarPartLayerRepository layerRepository;

    /**
     * @param previous 바꾸기 전에 그 아이템이 쓰던 그림 주소
     * @param stillUsed 바꾼 뒤에도 그 아이템이 쓰는 그림 주소 (삭제면 빈 목록)
     */
    public void scheduleCleanup(Collection<String> previous, Collection<String> stillUsed) {
        Set<String> candidates = new LinkedHashSet<>();
        for (String url : previous) {
            if (!stillUsed.contains(url) && imageStorage.isOwned(url)) {
                candidates.add(url);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            deleteUnreferenced(candidates);
                        }
                    });
        } else {
            deleteUnreferenced(candidates);
        }
    }

    private void deleteUnreferenced(Set<String> candidates) {
        for (String url : candidates) {
            try {
                if (layerRepository.countByImageUrl(url) > 0) {
                    log.info("아바타 그림 유지(다른 아이템이 사용): {}", url);
                    continue;
                }
                imageStorage.delete(url);
            } catch (RuntimeException e) {
                log.warn("아바타 그림 정리 실패(파일은 남는다): {}", url, e);
            }
        }
    }
}
