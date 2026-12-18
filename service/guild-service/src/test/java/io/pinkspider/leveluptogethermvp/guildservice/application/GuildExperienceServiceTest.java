package io.pinkspider.leveluptogethermvp.guildservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.GuildExpSourceType;
import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildExperienceResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildExperienceHistory;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildExperienceHistoryRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.metaservice.guildlevelconfig.application.GuildLevelConfigCacheService;
import io.pinkspider.leveluptogethermvp.metaservice.guildlevelconfig.domain.entity.GuildLevelConfig;
import io.pinkspider.leveluptogethermvp.metaservice.userlevelconfig.application.UserLevelConfigCacheService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class GuildExperienceServiceTest {

    @Mock private GuildRepository guildRepository;

    @Mock private GuildLevelConfigCacheService guildLevelConfigCacheService;

    @Mock private GuildExperienceHistoryRepository historyRepository;

    // calculateGuildRequiredExp(레거시) 가 의존하므로 @InjectMocks 주입을 위해 유지.
    @Mock private GuildMemberRepository guildMemberRepository;

    @Mock private UserLevelConfigCacheService userLevelConfigCacheService;

    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private GuildPointService guildPointService;

    @InjectMocks private GuildExperienceService guildExperienceService;

    private Guild testGuild;
    private GuildLevelConfig level1Config;
    private GuildLevelConfig level2Config;
    private String testUserId;

    @BeforeEach
    void setUp() {
        testUserId = "test-user-id";

        testGuild =
                Guild.builder()
                        .name("테스트 길드")
                        .description("테스트 길드 설명")
                        .visibility(GuildVisibility.PUBLIC)
                        .masterId(testUserId)
                        .maxMembers(50)
                        .categoryId(1L)
                        .build();
        setId(testGuild, 1L);

        // 어드민 설정 — LUT-483: 레벨 판정 기준은 포인트(cumulative_point). L1 누적 0, L2 누적 30점.
        // EXP 값은 표기용 잔존 필드.
        level1Config =
                GuildLevelConfig.builder()
                        .level(1)
                        .requiredExp(6020)
                        .cumulativeExp(0)
                        .requiredPoint(0)
                        .cumulativePoint(0)
                        .maxMembers(20)
                        .title("신생 길드")
                        .build();
        level2Config =
                GuildLevelConfig.builder()
                        .level(2)
                        .requiredExp(8000)
                        .cumulativeExp(6020)
                        .requiredPoint(30)
                        .cumulativePoint(30)
                        .maxMembers(30)
                        .title("성장 길드")
                        .build();
    }

    @Nested
    @DisplayName("경험치 추가 / 레벨 계산")
    class AddExperienceTest {

        @Test
        @DisplayName("정상적으로 경험치를 추가한다")
        void addExperience_success() {
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            GuildExperienceResponse response =
                    guildExperienceService.addExperience(
                            1L,
                            100,
                            GuildExpSourceType.GUILD_MISSION_EXECUTION,
                            1L,
                            testUserId,
                            "미션 완료 보상");

            assertThat(response).isNotNull();
            assertThat(response.getGuildId()).isEqualTo(1L);
            assertThat(response.getCurrentExp()).isEqualTo(100);
            verify(historyRepository).save(any(GuildExperienceHistory.class));
            // LUT-483: 길드 미션 EXP 는 일간 포인트로도 적립된다
            verify(guildPointService).accruePoints(testGuild, testUserId, 100);
        }

        @Test
        @DisplayName("LUT-483: 길드미션이 아닌 EXP 는 포인트를 적립하지 않는다")
        void addExperience_nonGuildMission_noPointAccrual() {
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L, 100, GuildExpSourceType.ADMIN_GRANT, 1L, testUserId, "어드민 조정");

            verify(guildPointService, never()).accruePoints(any(), any(), anyInt());
        }

        @Test
        @DisplayName("LUT-483: EXP 가 아무리 쌓여도 포인트가 기준(누적 30) 미달이면 레벨 1이다")
        void addExperience_expDoesNotLevelUpWithoutPoints() {
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));
            // 포인트 미적립 (accruePoints 목이 아무것도 안 함)

            guildExperienceService.addExperience(
                    1L,
                    6020,
                    GuildExpSourceType.GUILD_MISSION_EXECUTION,
                    1L,
                    testUserId,
                    "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(1);
            assertThat(testGuild.getTotalExp()).isEqualTo(6020);
        }

        @Test
        @DisplayName("LUT-483: 누적 포인트가 30 에 도달하면 레벨 2로 올라가고 maxMembers 가 갱신된다")
        void addExperience_reachingPoint30LevelsUpToLevel2() {
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(2)).thenReturn(level2Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));
            // 포인트 적립 목: 30점 도달 시뮬레이션
            when(guildPointService.accruePoints(any(Guild.class), any(), anyInt()))
                    .thenAnswer(
                            inv -> {
                                Guild g = inv.getArgument(0);
                                g.addPoint(30);
                                return 30;
                            });

            guildExperienceService.addExperience(
                    1L, 60, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getCurrentPoint()).isEqualTo(0); // 30 - 30 (레벨 내 포인트)
            assertThat(testGuild.getMaxMembers()).isEqualTo(11); // LUT-526: 레벨 2 정원 = 10 + (2-1)
        }

        @Test
        @DisplayName("LUT-962: 레벨이 올라도 추가 정원은 유지된다 — 정원 = 새 레벨 정원 + 추가 정원")
        void addExperience_levelUpKeepsExtraMaxMembers() {
            testGuild.changeExtraMaxMembers(40); // 레벨 1: 10 + 40 = 50
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(2)).thenReturn(level2Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));
            when(guildPointService.accruePoints(any(Guild.class), any(), anyInt()))
                    .thenAnswer(
                            inv -> {
                                Guild g = inv.getArgument(0);
                                g.addPoint(30);
                                return 30;
                            });

            guildExperienceService.addExperience(
                    1L, 60, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getExtraMaxMembers()).isEqualTo(40);
            assertThat(testGuild.getMaxMembers()).isEqualTo(51); // 레벨 2 정원 11 + 추가 40
        }

        @Test
        @DisplayName("LUT-962: 레벨이 그대로인 경험치 적립도 추가 정원을 지우지 않는다 (정원을 레벨 정원으로 덮어쓰지 않는다)")
        void addExperience_withoutLevelUpKeepsExtraMaxMembers() {
            testGuild.changeExtraMaxMembers(5); // 레벨 1: 10 + 5 = 15
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L, 10, GuildExpSourceType.ADMIN_GRANT, null, testUserId, "운영 지급");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(1);
            assertThat(testGuild.getExtraMaxMembers()).isEqualTo(5);
            assertThat(testGuild.getMaxMembers()).isEqualTo(15);
        }

        @Test
        @DisplayName("LUT-962: 강등하지 않는 경로(재판정 레벨이 낮음)에서도 정원은 지금 레벨 정원 + 추가 정원 그대로다")
        void addExperience_noDemotionKeepsMaxMembersWithExtra() {
            // 레벨 2(정원 11) + 추가 40 = 51 인 길드. 어드민이 레벨 2 기준을 50 으로 올려 재판정 결과가 레벨 1 이다.
            testGuild.setCurrentLevel(2);
            testGuild.setCurrentPoint(0);
            testGuild.setTotalPoint(30);
            testGuild.changeExtraMaxMembers(40);
            GuildLevelConfig raisedL2 =
                    GuildLevelConfig.builder()
                            .level(2)
                            .requiredPoint(50)
                            .cumulativePoint(50)
                            .maxMembers(30)
                            .build();
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, raisedL2));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L, 10, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getExtraMaxMembers()).isEqualTo(40);
            // 재판정한 레벨 1 의 정원(10 + 40 = 50)으로 줄이지 않는다
            assertThat(testGuild.getMaxMembers()).isEqualTo(51);
        }

        @Test
        @DisplayName("LUT-962: 설정 캐시가 스테일해 레벨을 유지하는 경로에서도 정원(레벨 정원 + 추가 정원)은 그대로다")
        void addExperience_staleConfigKeepsMaxMembersWithExtra() {
            testGuild.setCurrentLevel(3);
            testGuild.setCurrentPoint(57);
            testGuild.setTotalPoint(147);
            testGuild.changeExtraMaxMembers(20); // 레벨 3 정원 12 + 20 = 32
            GuildLevelConfig staleL1 =
                    GuildLevelConfig.builder().level(1).requiredExp(0).cumulativeExp(0).build();
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs()).thenReturn(List.of(staleL1));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L, 28, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(3);
            assertThat(testGuild.getExtraMaxMembers()).isEqualTo(20);
            assertThat(testGuild.getMaxMembers()).isEqualTo(32);
        }

        @Test
        @DisplayName("상위 레벨 설정이 없으면 레벨이 더 오르지 않는다")
        void addExperience_noHigherConfigStaysLevel1() {
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            // L1 설정만 존재
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L,
                    999999,
                    GuildExpSourceType.GUILD_MISSION_EXECUTION,
                    1L,
                    testUserId,
                    "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(1);
            assertThat(testGuild.getMaxMembers()).isEqualTo(10); // LUT-526: 레벨 1 정원 = 10
        }

        @Test
        @DisplayName("LUT-534: 설정 캐시가 스테일(cumulativePoint 전부 null)이어도 레벨·포인트·정원이 유지된다")
        void addExperience_staleConfigWithoutCumulativePoint_keepsLevel() {
            // prod 사고 재현: 147pt 레벨 3 길드, LUT-483 이전 직렬화본(포인트 필드 없음)
            testGuild.setCurrentLevel(3);
            testGuild.setCurrentPoint(57);
            testGuild.setTotalPoint(147);
            testGuild.setMaxMembers(12);
            GuildLevelConfig staleL1 =
                    GuildLevelConfig.builder().level(1).requiredExp(0).cumulativeExp(0).build();
            GuildLevelConfig staleL2 =
                    GuildLevelConfig.builder()
                            .level(2)
                            .requiredExp(6020)
                            .cumulativeExp(6020)
                            .build();
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(staleL1, staleL2));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L, 28, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(3);
            assertThat(testGuild.getCurrentPoint()).isEqualTo(57);
            assertThat(testGuild.getMaxMembers()).isEqualTo(12);
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("LUT-534: 어드민이 임계값을 올려 재판정 레벨이 낮아져도 강등하지 않는다")
        void addExperience_raisedThreshold_doesNotDemote() {
            testGuild.setCurrentLevel(2);
            testGuild.setCurrentPoint(0);
            testGuild.setTotalPoint(30);
            testGuild.setMaxMembers(11);
            GuildLevelConfig raisedL2 =
                    GuildLevelConfig.builder()
                            .level(2)
                            .requiredPoint(50)
                            .cumulativePoint(50)
                            .maxMembers(30)
                            .build();
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, raisedL2));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level1Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            guildExperienceService.addExperience(
                    1L, 10, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getMaxMembers()).isEqualTo(11);
        }

        @Test
        @DisplayName("LUT-860: 수행 취소로 포인트가 현재 레벨 기준 밑이면 레벨은 유지하고 레벨 안 포인트는 0 으로 둔다")
        void addExperience_belowCurrentLevelAfterCancel_keepsLevelWithZeroCurrentPoint() {
            // 레벨 2(기준 30) 길드가 취소로 25점까지 내려간 뒤 다시 1점을 얻는다
            testGuild.setCurrentLevel(2);
            testGuild.setCurrentPoint(0);
            testGuild.setTotalPoint(25);
            testGuild.setMaxMembers(11);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level2Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));
            when(guildPointService.accruePoints(any(Guild.class), any(), anyInt()))
                    .thenAnswer(
                            inv -> {
                                Guild g = inv.getArgument(0);
                                g.addPoint(1);
                                return 1;
                            });

            guildExperienceService.addExperience(
                    1L, 10, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getTotalPoint()).isEqualTo(26);
            // 기준(30)을 다시 넘기 전에는 레벨 안 포인트가 1·2·3 으로 오르지 않는다
            assertThat(testGuild.getCurrentPoint()).isZero();
            assertThat(testGuild.getMaxMembers()).isEqualTo(11);
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("LUT-860: 기준 밑이던 길드가 포인트를 다시 채우면 레벨 안 포인트가 기준부터 다시 센다")
        void addExperience_backAboveCurrentLevel_recountsCurrentPoint() {
            testGuild.setCurrentLevel(2);
            testGuild.setCurrentPoint(0);
            testGuild.setTotalPoint(28);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config, level2Config));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(anyInt()))
                    .thenReturn(level2Config);
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));
            when(guildPointService.accruePoints(any(Guild.class), any(), anyInt()))
                    .thenAnswer(
                            inv -> {
                                Guild g = inv.getArgument(0);
                                g.addPoint(6);
                                return 6;
                            });

            guildExperienceService.addExperience(
                    1L, 60, GuildExpSourceType.GUILD_MISSION_EXECUTION, 1L, testUserId, "미션 완료 보상");

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getTotalPoint()).isEqualTo(34);
            assertThat(testGuild.getCurrentPoint()).isEqualTo(4); // 34 - 30
        }

        @Test
        @DisplayName("존재하지 않는 길드에 경험치 추가 시 예외 발생")
        void addExperience_failWhenGuildNotFound() {
            when(guildRepository.findByIdAndIsActiveTrue(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(
                            () ->
                                    guildExperienceService.addExperience(
                                            999L,
                                            100,
                                            GuildExpSourceType.GUILD_MISSION_EXECUTION,
                                            1L,
                                            testUserId,
                                            "미션 완료 보상"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길드를 찾을 수 없습니다");
        }
    }

    @Nested
    @DisplayName("경험치 조회 테스트")
    class GetExperienceTest {

        @Test
        @DisplayName("길드 경험치 정보를 조회한다 (다음 레벨 필요 경험치는 어드민 required_exp)")
        void getGuildExperience_success() {
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(1)).thenReturn(level1Config);

            GuildExperienceResponse response = guildExperienceService.getGuildExperience(1L);

            assertThat(response).isNotNull();
            assertThat(response.getGuildId()).isEqualTo(1L);
            assertThat(response.getCurrentLevel()).isEqualTo(1);
            assertThat(response.getRequiredExpForNextLevel()).isEqualTo(6020);
        }

        @Test
        @DisplayName("존재하지 않는 길드 경험치 조회 시 예외 발생")
        void getGuildExperience_failWhenGuildNotFound() {
            when(guildRepository.findByIdAndIsActiveTrue(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> guildExperienceService.getGuildExperience(999L))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길드를 찾을 수 없습니다");
        }
    }

    @Nested
    @DisplayName("경험치 히스토리 조회 테스트")
    class GetHistoryTest {

        @Test
        @DisplayName("경험치 히스토리를 조회한다")
        void getExperienceHistory_success() {
            Pageable pageable = PageRequest.of(0, 10);
            GuildExperienceHistory history =
                    GuildExperienceHistory.builder()
                            .guild(testGuild)
                            .sourceType(GuildExpSourceType.GUILD_MISSION_EXECUTION)
                            .expAmount(100)
                            .description("테스트")
                            .build();
            Page<GuildExperienceHistory> historyPage =
                    new PageImpl<>(List.of(history), pageable, 1);

            when(historyRepository.findByGuildIdOrderByCreatedAtDesc(1L, pageable))
                    .thenReturn(historyPage);

            Page<GuildExperienceHistory> result =
                    guildExperienceService.getExperienceHistory(1L, pageable);

            assertThat(result).isNotNull();
            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getExpAmount()).isEqualTo(100);
        }
    }

    @Nested
    @DisplayName("경험치 차감 테스트")
    class SubtractExperienceTest {

        @Test
        @DisplayName("정상적으로 경험치를 차감한다 (레벨 다운 없음)")
        void subtractExperience_success() {
            testGuild.addExperience(500);

            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            GuildExperienceResponse response =
                    guildExperienceService.subtractExperience(
                            1L,
                            200,
                            GuildExpSourceType.GUILD_MISSION_EXECUTION,
                            1L,
                            testUserId,
                            "보상 트랜잭션 취소");

            assertThat(response).isNotNull();
            assertThat(testGuild.getCurrentExp()).isEqualTo(300);
        }

        @Test
        @DisplayName("경험치 차감으로 0 이하가 되어도 0 에서 멈춘다 (음수 없음)")
        void subtractExperience_floorsAtZero() {
            testGuild.addExperience(100);

            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            GuildExperienceResponse response =
                    guildExperienceService.subtractExperience(
                            1L,
                            200,
                            GuildExpSourceType.GUILD_MISSION_EXECUTION,
                            1L,
                            testUserId,
                            "보상 취소");

            assertThat(response).isNotNull();
            assertThat(testGuild.getCurrentLevel()).isEqualTo(1);
            assertThat(testGuild.getCurrentExp()).isEqualTo(0);
            assertThat(testGuild.getTotalExp()).isEqualTo(0);
        }

        @Test
        @DisplayName("LUT-483: 경험치 차감은 레벨에 영향을 주지 않는다 (레벨 기준 = 포인트)")
        void subtractExperience_doesNotChangeLevel() {
            // 레벨2(강제 세팅), totalExp 6100, currentExp 80
            TestReflectionUtils.setField(testGuild, "totalExp", 6100);
            TestReflectionUtils.setField(testGuild, "currentExp", 80);
            TestReflectionUtils.setField(testGuild, "currentLevel", 2);

            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(historyRepository.save(any(GuildExperienceHistory.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            GuildExperienceResponse response =
                    guildExperienceService.subtractExperience(
                            1L,
                            200,
                            GuildExpSourceType.GUILD_MISSION_EXECUTION,
                            1L,
                            testUserId,
                            "보상 취소");

            // LUT-483: 레벨은 포인트 기준 — EXP 차감으로 레벨이 떨어지지 않는다
            assertThat(response).isNotNull();
            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(testGuild.getTotalExp()).isEqualTo(5900);
        }

        @Test
        @DisplayName("존재하지 않는 길드에서 경험치 차감 시 예외 발생")
        void subtractExperience_failWhenGuildNotFound() {
            when(guildRepository.findByIdAndIsActiveTrue(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(
                            () ->
                                    guildExperienceService.subtractExperience(
                                            999L,
                                            100,
                                            GuildExpSourceType.GUILD_MISSION_EXECUTION,
                                            1L,
                                            testUserId,
                                            "보상 취소"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길드를 찾을 수 없습니다");
        }
    }

    @Nested
    @DisplayName("레벨 설정 테스트")
    class LevelConfigTest {

        @Test
        @DisplayName("모든 레벨 설정을 조회한다")
        void getAllLevelConfigs_success() {
            when(guildLevelConfigCacheService.getAllLevelConfigs())
                    .thenReturn(List.of(level1Config));

            List<GuildLevelConfig> configs = guildExperienceService.getAllLevelConfigs();

            assertThat(configs).hasSize(1);
            assertThat(configs.get(0).getLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("레벨 설정을 생성하거나 업데이트한다")
        void createOrUpdateLevelConfig_success() {
            GuildLevelConfig newConfig =
                    GuildLevelConfig.builder()
                            .level(5)
                            .requiredExp(2000)
                            .cumulativeExp(5000)
                            .maxMembers(60)
                            .title("상급 길드")
                            .description("상급 길드입니다")
                            .build();
            when(guildLevelConfigCacheService.createOrUpdateLevelConfig(
                            5, 2000, 5000, 60, "상급 길드", "상급 길드입니다"))
                    .thenReturn(newConfig);

            GuildLevelConfig config =
                    guildExperienceService.createOrUpdateLevelConfig(
                            5, 2000, 5000, 60, "상급 길드", "상급 길드입니다");

            assertThat(config).isNotNull();
            assertThat(config.getLevel()).isEqualTo(5);
            assertThat(config.getRequiredExp()).isEqualTo(2000);
            verify(guildLevelConfigCacheService)
                    .createOrUpdateLevelConfig(5, 2000, 5000, 60, "상급 길드", "상급 길드입니다");
        }
    }

    @Nested
    @DisplayName("LUT-860 완료한 길드 미션 수행 취소 (cancelMissionExperience)")
    class CancelMissionExperienceTest {

        /** KST 2026-11-26 01:30 */
        private final java.time.LocalDateTime completedAtUtc =
                java.time.LocalDateTime.of(2026, 11, 25, 16, 30);

        private GuildExperienceHistory savedHistory() {
            org.mockito.ArgumentCaptor<GuildExperienceHistory> captor =
                    org.mockito.ArgumentCaptor.forClass(GuildExperienceHistory.class);
            verify(historyRepository).save(captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("길드 경험치를 빼고 수행 경험치의 음수 내역(레벨 변화 없음)을 남긴다")
        void subtractsExpAndWritesNegativeHistory() {
            testGuild.addExperience(500);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));

            GuildExperienceResponse response =
                    guildExperienceService.cancelMissionExperience(
                            1L, 200, 77L, testUserId, "길드 미션 취소: 아침 스트레칭", completedAtUtc);

            assertThat(testGuild.getCurrentExp()).isEqualTo(300);
            assertThat(testGuild.getTotalExp()).isEqualTo(300);
            assertThat(response.getGuildId()).isEqualTo(1L);
            assertThat(response.getCurrentExp()).isEqualTo(300);
            assertThat(response.getTotalExp()).isEqualTo(300);

            GuildExperienceHistory history = savedHistory();
            assertThat(history.getGuild()).isSameAs(testGuild);
            assertThat(history.getSourceType())
                    .isEqualTo(GuildExpSourceType.GUILD_MISSION_EXECUTION);
            assertThat(history.getSourceId()).isEqualTo(77L);
            assertThat(history.getContributorId()).isEqualTo(testUserId);
            assertThat(history.getExpAmount()).isEqualTo(-200);
            assertThat(history.getDescription()).isEqualTo("길드 미션 취소: 아침 스트레칭");
            assertThat(history.getLevelBefore()).isEqualTo(1);
            assertThat(history.getLevelAfter()).isEqualTo(1);
        }

        @Test
        @DisplayName("길드 경험치는 0 밑으로 내려가지 않는다 — 내역에는 요청한 금액 전체를 음수로 남긴다")
        void expFloorsAtZero() {
            testGuild.addExperience(100);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));

            guildExperienceService.cancelMissionExperience(
                    1L, 250, 77L, testUserId, "길드 미션 취소", completedAtUtc);

            assertThat(testGuild.getCurrentExp()).isZero();
            assertThat(testGuild.getTotalExp()).isZero();
            assertThat(savedHistory().getExpAmount()).isEqualTo(-250);
        }

        @Test
        @DisplayName("현재 경험치와 누적 경험치는 따로 0 에서 멈춘다")
        void currentAndTotalFloorSeparately() {
            TestReflectionUtils.setField(testGuild, "currentExp", 80);
            TestReflectionUtils.setField(testGuild, "totalExp", 6100);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));

            guildExperienceService.cancelMissionExperience(
                    1L, 200, 77L, testUserId, "길드 미션 취소", completedAtUtc);

            assertThat(testGuild.getCurrentExp()).isZero();
            assertThat(testGuild.getTotalExp()).isEqualTo(5900);
        }

        @Test
        @DisplayName("그 수행으로 쌓인 포인트를 완료한 날(KST)의 행에서 회수한다")
        void revokesPointsOnCompletedKstDate() {
            testGuild.addExperience(500);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildPointService.revokePoints(
                            testGuild, testUserId, 200, java.time.LocalDate.of(2026, 11, 26)))
                    .thenReturn(3);

            guildExperienceService.cancelMissionExperience(
                    1L, 200, 77L, testUserId, "길드 미션 취소", completedAtUtc);

            verify(guildPointService)
                    .revokePoints(testGuild, testUserId, 200, java.time.LocalDate.of(2026, 11, 26));
            // 적립 쪽은 부르지 않는다
            verify(guildPointService, never()).accruePoints(any(), any(), anyInt());
        }

        @Test
        @DisplayName("완료 시각을 모르면(null) 포인트는 회수하지 않고 경험치만 뺀다")
        void nullCompletedAt_skipsPointRevocation() {
            testGuild.addExperience(500);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));

            guildExperienceService.cancelMissionExperience(
                    1L, 200, 77L, testUserId, "길드 미션 취소", null);

            assertThat(testGuild.getCurrentExp()).isEqualTo(300);
            verify(historyRepository).save(any(GuildExperienceHistory.class));
            org.mockito.Mockito.verifyNoInteractions(guildPointService);
        }

        @Test
        @DisplayName("길드 레벨은 내리지 않는다 — 레벨 재판정도 하지 않는다")
        void doesNotChangeLevel() {
            TestReflectionUtils.setField(testGuild, "totalExp", 6100);
            TestReflectionUtils.setField(testGuild, "currentExp", 80);
            TestReflectionUtils.setField(testGuild, "currentLevel", 2);
            when(guildRepository.findByIdAndIsActiveTrue(1L)).thenReturn(Optional.of(testGuild));
            when(guildLevelConfigCacheService.getLevelConfigByLevel(2)).thenReturn(level2Config);

            GuildExperienceResponse response =
                    guildExperienceService.cancelMissionExperience(
                            1L, 200, 77L, testUserId, "길드 미션 취소", completedAtUtc);

            assertThat(testGuild.getCurrentLevel()).isEqualTo(2);
            assertThat(response.getCurrentLevel()).isEqualTo(2);
            assertThat(response.getLevelTitle()).isEqualTo("성장 길드");
            GuildExperienceHistory history = savedHistory();
            assertThat(history.getLevelBefore()).isEqualTo(2);
            assertThat(history.getLevelAfter()).isEqualTo(2);
            // 레벨 재판정(processLevelUp)은 전체 설정을 읽는다 — 취소는 읽지 않는다
            verify(guildLevelConfigCacheService, never()).getAllLevelConfigs();
            org.mockito.Mockito.verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("존재하지 않는(해체된) 길드면 예외 — 내역도 포인트도 건드리지 않는다")
        void guildNotFound_throws() {
            when(guildRepository.findByIdAndIsActiveTrue(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(
                            () ->
                                    guildExperienceService.cancelMissionExperience(
                                            999L, 100, 77L, testUserId, "길드 미션 취소", completedAtUtc))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("길드를 찾을 수 없습니다");

            verify(historyRepository, never()).save(any());
            org.mockito.Mockito.verifyNoInteractions(guildPointService);
        }
    }
}
