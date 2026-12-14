package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.facade.GamificationQueryFacade;
import io.pinkspider.global.facade.MissionQueryFacade;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.facade.dto.GuildMissionParticipationDto;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * LUT-969: 길드 마스터 자동 승계 대상자 고르기 — 오래 출석하지 않은 마스터의 승계와 회원 탈퇴 승계가 함께 쓴다(기준이 둘로 갈라지지 않게 여기 한 곳에만 둔다).
 *
 * <p>기간은 최근 {@code guild.master-succession.inactive-months} 개월.
 *
 * <ul>
 *   <li>후보에서 빼는 사람: 지금의 마스터 · 정지·탈퇴 계정 · 그 기간에 한 번도 출석하지 않은 길드원
 *   <li>1순위: 그 길드의 길드 미션 참여 횟수가 많은 순
 *   <li>2순위: 그 참여로 얻은 경험치가 많은 순
 *   <li>그래도 같으면 먼저 가입한 순(그다음 멤버 행 ID 순) — 결과가 실행마다 바뀌지 않게
 * </ul>
 *
 * <p>다른 길드의 마스터인 사람도 후보다. 길드를 새로 만들 때의 "한 사람은 길드 하나만 마스터" 제한은 여기서 보지 않는다.
 */
@Component
@RequiredArgsConstructor
public class GuildMasterSuccessorSelector {

    private final UserQueryFacade userQueryFacadeService;
    private final GamificationQueryFacade gamificationQueryFacadeService;
    private final MissionQueryFacade missionQueryFacadeService;
    private final GuildMasterSuccessionProperties properties;

    /**
     * 고른 대상자와 그 근거.
     *
     * @param participationCount 최근 길드 미션 참여 횟수
     * @param participationExp 그 참여로 얻은 경험치
     */
    public record Candidate(GuildMember member, long participationCount, long participationExp) {}

    static final Comparator<Candidate> ORDER =
            Comparator.comparingLong(Candidate::participationCount)
                    .reversed()
                    .thenComparing(Comparator.comparingLong(Candidate::participationExp).reversed())
                    .thenComparing(
                            c -> c.member().getJoinedAt(),
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(
                            c -> c.member().getId(),
                            Comparator.nullsLast(Comparator.naturalOrder()));

    /**
     * @param members 그 길드의 길드원 (지금의 마스터가 들어 있어도 된다 — 뺀다)
     * @return 승계 대상자. 후보가 없으면 빈 값
     */
    public Optional<Candidate> select(
            Long guildId, String currentMasterId, List<GuildMember> members, LocalDateTime now) {
        List<GuildMember> others =
                members.stream()
                        .filter(GuildMember::isActive)
                        .filter(m -> !m.getUserId().equals(currentMasterId))
                        .toList();
        if (others.isEmpty()) {
            return Optional.empty();
        }
        LocalDateTime since = now.minusMonths(properties.getInactiveMonths());

        // 정지·탈퇴 계정을 뺀다
        List<String> memberIds = others.stream().map(GuildMember::getUserId).toList();
        Set<String> activeAccounts =
                new HashSet<>(userQueryFacadeService.getActiveUserIds(memberIds));
        List<String> activeIds = memberIds.stream().filter(activeAccounts::contains).toList();
        if (activeIds.isEmpty()) {
            return Optional.empty();
        }

        // 그 기간에 한 번도 출석하지 않은 길드원을 뺀다
        Set<String> attended =
                gamificationQueryFacadeService.findUserIdsAttendedSince(activeIds, since);
        List<String> candidateIds = activeIds.stream().filter(attended::contains).toList();
        if (candidateIds.isEmpty()) {
            return Optional.empty();
        }

        Map<String, GuildMissionParticipationDto> participation =
                missionQueryFacadeService.getGuildMissionParticipation(
                        guildId, candidateIds, since);
        Set<String> candidateIdSet = new HashSet<>(candidateIds);
        return others.stream()
                .filter(m -> candidateIdSet.contains(m.getUserId()))
                .map(
                        m -> {
                            GuildMissionParticipationDto p =
                                    participation.getOrDefault(
                                            m.getUserId(), GuildMissionParticipationDto.NONE);
                            return new Candidate(m, p.count(), p.exp());
                        })
                .min(ORDER);
    }
}
