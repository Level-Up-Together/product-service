package io.pinkspider.leveluptogethermvp.notificationservice;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationPreferenceRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 알림 설정 행이 없는 유저에게 알림 여러 건이 동시에 만들어져도 <b>한 건도 사라지지 않는지</b> 실제 DB(H2)·실제 트랜잭션으로 확인한다.
 *
 * <p>알림 설정 행은 유저당 하나이고 첫 알림을 만들 때 "없으면" 만든다. 예전에는 알림을 저장하는 트랜잭션 안에서 만들어, 겹친 요청 중 늦은 쪽이 유니크 제약에 걸리면
 * 그 알림 트랜잭션 전체가 되돌아갔다(레벨업 한 번에 레벨업 알림과 아바타 레벨 보상 알림이 함께 나갈 때 한 건이 오류 로그만 남기고 사라졌다). 지금은 전용 빈({@code
 * NotificationPreferenceCreator})이 별도 트랜잭션에서 만든다 — 가짜 저장소로는 이 경합이 보이지 않는다.
 *
 * <p>기본 스프링 컨텍스트를 그대로 쓴다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("알림 설정 행 생성 경합 통합 테스트")
class NotificationPreferenceCreateRaceIntegrationTest {

    private static final int ROUNDS = 5;
    private static final int THREADS = 4;

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationPreferenceRepository preferenceRepository;

    private final List<String> users = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (String userId : users) {
            notificationRepository.deleteAll(
                    notificationRepository
                            .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 100))
                            .getContent());
            preferenceRepository.findByUserId(userId).ifPresent(preferenceRepository::delete);
        }
    }

    @Test
    @DisplayName("설정 행이 없는 유저의 첫 알림 네 건이 동시에 와도 네 건이 모두 남고 설정 행은 하나다")
    void concurrentFirstNotificationsAllSurvive() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            // 경합은 타이밍에 달려 있어 새 유저로 여러 번 되풀이한다
            for (int round = 0; round < ROUNDS; round++) {
                String userId = "lut994-race-" + System.nanoTime();
                users.add(userId);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> futures = new ArrayList<>();
                for (int i = 0; i < THREADS; i++) {
                    long referenceId = 100 + i;
                    futures.add(
                            pool.submit(
                                    () -> {
                                        start.await();
                                        notificationService.sendNotification(
                                                userId,
                                                NotificationType.AVATAR_PART_GRANTED,
                                                referenceId,
                                                null,
                                                "초록 후드",
                                                userId,
                                                0,
                                                "0");
                                        return null;
                                    }));
                }
                start.countDown();
                for (Future<?> future : futures) {
                    try {
                        future.get(30, TimeUnit.SECONDS);
                    } catch (ExecutionException e) {
                        throw new AssertionError("알림 생성이 실패했다: " + e.getCause(), e.getCause());
                    }
                }

                assertThat(notificationRepository.findUnreadByUserId(userId))
                        .extracting(Notification::getReferenceId)
                        .containsExactlyInAnyOrder(100L, 101L, 102L, 103L);
                assertThat(preferenceRepository.findByUserId(userId)).isPresent();
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
