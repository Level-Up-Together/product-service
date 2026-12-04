package io.pinkspider.leveluptogethermvp.feedservice.event.listener;

import static io.pinkspider.global.config.AsyncConfig.EVENT_EXECUTOR;

import io.pinkspider.global.event.UserProfileChangedEvent;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.ActivityFeedRepository;
import io.pinkspider.leveluptogethermvp.feedservice.infrastructure.FeedCommentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 사용자 프로필 변경 시 Feed DB 스냅샷 동기화 MSA 전환 시 Kafka Consumer로 대체 예정 */
@Component
@Slf4j
@RequiredArgsConstructor
public class FeedProfileSnapshotEventListener {

    private final ActivityFeedRepository activityFeedRepository;
    private final FeedCommentRepository feedCommentRepository;

    // LUT-276: 레벨은 작성 당시 스냅샷을 유지한다 (닉네임/프로필 사진만 동기화).
    // P2-2(32f11c5d)에서 레벨까지 현재값으로 덮었으나, 피드는 "작성 시점의 유저 레벨"을
    // 보여주는 것으로 제품 정책이 확정됨 — event.level() 은 피드에서는 사용하지 않는다.
    @Async(EVENT_EXECUTOR)
    // LUT-653: 레벨업 경로는 UserLevelUpProfileSyncListener 가 AFTER_COMMIT 콜백 안(트랜잭션 동기화 해제 뒤)에서 재발행한다 —
    // fallbackExecution 이 없으면 "활성 트랜잭션 없음"으로 버려져 레벨 스냅샷이 갱신되지 않았다
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleUserProfileChanged(UserProfileChangedEvent event) {
        try {
            // LUT-904: 공개 국가(국기 표시를 켠 경우에만 코드)도 이 이벤트 값으로 덮는다 — 발행하는 쪽이 늘 지금 공개 값을 싣는다
            int feedCount =
                    activityFeedRepository.updateUserProfileByUserId(
                            event.userId(),
                            event.nickname(),
                            event.profileImageUrl(),
                            event.countryCode());
            int commentCount =
                    feedCommentRepository.updateUserProfileByUserId(
                            event.userId(),
                            event.nickname(),
                            event.profileImageUrl(),
                            event.countryCode());
            log.info(
                    "Feed 스냅샷 동기화: userId={}, feeds={}, comments={}",
                    event.userId(),
                    feedCount,
                    commentCount);
        } catch (Exception e) {
            log.error("FeedProfileSync 실패: {}", e.getMessage(), e);
        }
    }
}
