package io.pinkspider.leveluptogethermvp.gamificationservice.stats.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.PracticeShieldLog;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.PracticeShieldLogRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserStatsRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.stats.application.PracticeShieldNotifyTxService.Outcome;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.domain.entity.UserSubscription;
import io.pinkspider.leveluptogethermvp.gamificationservice.subscription.infrastructure.UserSubscriptionRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * LUT-924: 연속 실천 방어권 배치 — 방어권이 쓰이는 시점을 "놓친 날이 끝난 직후"로 정한다.
 *
 * <p>예전(LUT-723)에는 방어권을 미리 쓰지 않았다. 조회할 때는 계산만 하고, 다음 미션을 완료할 때 차감·저장했다. 그래서 "쓰인 순간"이 없어 알릴 수도, 캘린더에
 * 표시할 수도 없었다. 이 배치가 두 가지를 한다.
 *
 * <ol>
 *   <li><b>방어</b> — 구독자 중 놓친 날이 있는 유저를 골라, 유저 로컬 하루가 끝난 뒤({@code dayEndGraceMinutes} 지남) 그 날을 방어권으로
 *       덮고 {@code practice_shield_log} 에 남긴다. 규칙은 그대로다(연속 최대 2일·그날 구독 중·한 달 2개). 덮을 수 없으면 아무것도 하지
 *       않는다.
 *   <li><b>알림</b> — 알림 대기 기록을, 방어된 다음 날 아침(유저 로컬 {@code notifyHour} 시 이후)에 알린다.
 * </ol>
 *
 * <p>몇 번을 돌려도 결과가 같다(이미 덮인 날은 다시 덮지 않고, 알린 기록은 다시 알리지 않는다). 유저 한 명의 실패는 다른 유저를 막지 않는다. 실천이 배치보다 먼저
 * 오면 완료 반영 쪽({@code UserStatsService.recordMissionPractice})이 같은 규칙으로 덮고 같은 기록을 남긴다.
 */
@Service
@Slf4j
public class PracticeShieldBatchService {

    /** 놓친 날이 끝날 때 구독 중이었는지 봐야 하므로, 며칠 전에 끝난 구독도 후보에 넣는다 */
    static final int ENTITLED_LOOKBACK_DAYS = 3;

    private static final int CHUNK_SIZE = 500;

    private final UserSubscriptionRepository userSubscriptionRepository;
    private final UserStatsRepository userStatsRepository;
    private final PracticeShieldLogRepository practiceShieldLogRepository;
    private final UserStatsService userStatsService;
    private final PracticeShieldNotifyTxService notifyTxService;
    private final int dayEndGraceMinutes;
    private final int notifyHour;

    public PracticeShieldBatchService(
            UserSubscriptionRepository userSubscriptionRepository,
            UserStatsRepository userStatsRepository,
            PracticeShieldLogRepository practiceShieldLogRepository,
            UserStatsService userStatsService,
            PracticeShieldNotifyTxService notifyTxService,
            @Value("${app.practice-shield.day-end-grace-minutes:30}") int dayEndGraceMinutes,
            @Value("${app.practice-shield.notify-hour:9}") int notifyHour) {
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.userStatsRepository = userStatsRepository;
        this.practiceShieldLogRepository = practiceShieldLogRepository;
        this.userStatsService = userStatsService;
        this.notifyTxService = notifyTxService;
        this.dayEndGraceMinutes = dayEndGraceMinutes;
        this.notifyHour = notifyHour;
    }

    /** 한 번 실행한 결과 — 새로 방어한 날 수, 낸 알림 수 */
    public record Result(int shieldedDays, int notified) {}

    public Result run(Instant now) {
        return new Result(shieldMissedDays(now), notifyPending(now));
    }

    /** 놓친 날이 있는 구독자의 그 날을 방어권으로 덮는다 */
    int shieldMissedDays(Instant now) {
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        List<String> subscriberIds =
                userSubscriptionRepository
                        .findAllEntitled(nowUtc.minusDays(ENTITLED_LOOKBACK_DAYS))
                        .stream()
                        .map(UserSubscription::getUserId)
                        .distinct()
                        .toList();
        // 놓친 날이 1~2일인 유저 = 연속이 이어진 마지막 날이 (오늘-3)~(오늘-2). 유저 시간대의 오늘은 UTC 날짜와 하루까지 다를 수 있어 양쪽으로 넓힌다
        LocalDate utcToday = nowUtc.toLocalDate();
        LocalDate from = utcToday.minusDays(4);
        LocalDate to = utcToday.minusDays(1);

        int shieldedDays = 0;
        for (int start = 0; start < subscriberIds.size(); start += CHUNK_SIZE) {
            List<String> chunk =
                    subscriberIds.subList(
                            start, Math.min(start + CHUNK_SIZE, subscriberIds.size()));
            for (String userId :
                    userStatsRepository.findPracticeShieldCandidateUserIds(chunk, from, to)) {
                try {
                    shieldedDays +=
                            userStatsService
                                    .shieldMissedPracticeDays(userId, now, dayEndGraceMinutes)
                                    .size();
                } catch (Exception e) {
                    log.error("방어권 배치 — 방어 처리 실패: userId={}", userId, e);
                }
            }
        }
        return shieldedDays;
    }

    /** 알림 대기 기록을 때가 됐으면 알린다 */
    int notifyPending(Instant now) {
        int notified = 0;
        for (PracticeShieldLog pending :
                practiceShieldLogRepository.findByNotifiedAtIsNullOrderByIdAsc()) {
            try {
                if (notifyTxService.notifyIfDue(pending.getId(), now, notifyHour)
                        == Outcome.NOTIFIED) {
                    notified++;
                }
            } catch (Exception e) {
                log.error(
                        "방어권 배치 — 알림 처리 실패: logId={}, userId={}",
                        pending.getId(),
                        pending.getUserId(),
                        e);
            }
        }
        return notified;
    }
}
