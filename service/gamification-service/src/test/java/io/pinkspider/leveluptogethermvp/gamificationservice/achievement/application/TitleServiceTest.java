package io.pinkspider.leveluptogethermvp.gamificationservice.achievement.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.enums.TitlePosition;
import io.pinkspider.global.enums.TitleRarity;
import io.pinkspider.global.event.TitleAcquiredEvent;
import io.pinkspider.global.event.TitleEquippedEvent;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.TitleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.achievement.domain.dto.UserTitleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.Title;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.entity.UserTitle;
import io.pinkspider.leveluptogethermvp.gamificationservice.domain.enums.TitleAcquisitionType;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.TitleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.infrastructure.UserTitleRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class TitleServiceTest {

    @Mock private TitleRepository titleRepository;

    @Mock private UserTitleRepository userTitleRepository;

    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private TitleService titleService;

    private static final String TEST_USER_ID = "test-user-123";

    private Title createTestTitle(
            Long id, String name, TitlePosition position, TitleRarity rarity) {
        Title title =
                Title.builder()
                        .name(name)
                        .description(name + " 설명")
                        .rarity(rarity)
                        .positionType(position)
                        .acquisitionType(TitleAcquisitionType.LEVEL)
                        .acquisitionCondition("레벨 달성")
                        .colorCode(rarity.getColorCode())
                        .isActive(true)
                        .build();
        setId(title, id);
        return title;
    }

    private UserTitle createTestUserTitle(
            Long id,
            String userId,
            Title title,
            boolean isEquipped,
            TitlePosition equippedPosition) {
        UserTitle userTitle =
                UserTitle.builder()
                        .userId(userId)
                        .title(title)
                        .acquiredAt(LocalDateTime.now())
                        .isEquipped(isEquipped)
                        .equippedPosition(equippedPosition)
                        .build();
        setId(userTitle, id);
        return userTitle;
    }

    @Nested
    @DisplayName("getAllTitles 테스트")
    class GetAllTitlesTest {

        @Test
        @DisplayName("전체 활성화된 칭호 목록을 조회한다")
        void getAllTitles_success() {
            // given
            Title title1 = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title title2 = createTestTitle(2L, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);

            when(titleRepository.findByIsActiveTrue()).thenReturn(List.of(title1, title2));

            // when
            List<TitleResponse> result = titleService.getAllTitles();

            // then
            assertThat(result).hasSize(2);
        }
    }

    @Nested
    @DisplayName("getTitlesByPosition 테스트")
    class GetTitlesByPositionTest {

        @Test
        @DisplayName("포지션별 칭호를 조회한다")
        void getTitlesByPosition_success() {
            // given
            Title leftTitle = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);

            when(titleRepository.findByPositionTypeAndIsActiveTrue(TitlePosition.LEFT))
                    .thenReturn(List.of(leftTitle));

            // when
            List<TitleResponse> result = titleService.getTitlesByPosition(TitlePosition.LEFT);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getPositionType()).isEqualTo(TitlePosition.LEFT);
        }
    }

    @Nested
    @DisplayName("getUserTitles 테스트")
    class GetUserTitlesTest {

        @Test
        @DisplayName("사용자가 보유한 칭호 목록을 조회한다")
        void getUserTitles_success() {
            // given
            Title title = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle userTitle =
                    createTestUserTitle(1L, TEST_USER_ID, title, true, TitlePosition.LEFT);

            when(userTitleRepository.findByUserIdWithTitle(TEST_USER_ID))
                    .thenReturn(List.of(userTitle));

            // when
            List<UserTitleResponse> result = titleService.getUserTitles(TEST_USER_ID);

            // then
            assertThat(result).hasSize(1);
        }
    }

    @Nested
    @DisplayName("getEquippedTitles 테스트")
    class GetEquippedTitlesTest {

        @Test
        @DisplayName("장착된 칭호 목록을 조회한다")
        void getEquippedTitles_success() {
            // given
            Title leftTitle = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title rightTitle = createTestTitle(2L, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            List<UserTitleResponse> result = titleService.getEquippedTitles(TEST_USER_ID);

            // then
            assertThat(result).hasSize(2);
        }
    }

    @Nested
    @DisplayName("getCombinedEquippedTitleInfo 테스트")
    class GetCombinedEquippedTitleInfoTest {

        @Test
        @DisplayName("LEFT와 RIGHT 칭호가 모두 장착되어 있으면 조합된 이름을 반환한다")
        void getCombinedEquippedTitleInfo_both() {
            // given
            Title leftTitle = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title rightTitle = createTestTitle(2L, "모험가", TitlePosition.RIGHT, TitleRarity.RARE);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            TitleService.TitleInfo result = titleService.getCombinedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.name()).isEqualTo("신입 모험가");
            assertThat(result.rarity()).isEqualTo(TitleRarity.RARE); // 높은 등급
        }

        @Test
        @DisplayName("장착된 칭호가 없으면 null을 반환한다")
        void getCombinedEquippedTitleInfo_empty() {
            // given
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            TitleService.TitleInfo result = titleService.getCombinedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.name()).isNull();
            assertThat(result.rarity()).isNull();
        }
    }

    @Nested
    @DisplayName("grantTitle 테스트")
    class GrantTitleTest {

        @Test
        @DisplayName("새 칭호를 부여한다")
        void grantTitle_success() {
            // given
            Long titleId = 1L;
            Title title = createTestTitle(titleId, "전설적인", TitlePosition.LEFT, TitleRarity.EPIC);
            title.setNameEn("Legendary");
            title.setNameAr("أسطوري");
            title.setNameJa("伝説の");
            title.setNameZh("传说的");
            UserTitle savedUserTitle = createTestUserTitle(1L, TEST_USER_ID, title, false, null);

            when(userTitleRepository.existsByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(false);
            when(titleRepository.findById(titleId)).thenReturn(Optional.of(title));
            when(userTitleRepository.save(any(UserTitle.class))).thenReturn(savedUserTitle);

            // when
            UserTitleResponse result = titleService.grantTitle(TEST_USER_ID, titleId);

            // then
            assertThat(result).isNotNull();
            verify(userTitleRepository).save(any(UserTitle.class));
            // 알림이 받는 사람 언어의 이름을 고를 수 있게 어드민에 등록된 언어별 이름을 모두 싣는다
            ArgumentCaptor<TitleAcquiredEvent> captor =
                    ArgumentCaptor.forClass(TitleAcquiredEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            TitleAcquiredEvent event = captor.getValue();
            assertThat(event.userId()).isEqualTo(TEST_USER_ID);
            assertThat(event.titleId()).isEqualTo(titleId);
            assertThat(event.titleName()).isEqualTo("전설적인");
            assertThat(event.titleNameEn()).isEqualTo("Legendary");
            assertThat(event.titleNameAr()).isEqualTo("أسطوري");
            assertThat(event.titleNameJa()).isEqualTo("伝説の");
            assertThat(event.titleNameZh()).isEqualTo("传说的");
            assertThat(event.rarity()).isEqualTo("EPIC");
        }

        @Test
        @DisplayName("이미 보유한 칭호는 새로 부여하지 않는다")
        void grantTitle_alreadyOwned() {
            // given
            Long titleId = 1L;
            Title title = createTestTitle(titleId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle existingUserTitle = createTestUserTitle(1L, TEST_USER_ID, title, false, null);

            when(userTitleRepository.existsByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(true);
            when(userTitleRepository.findByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(Optional.of(existingUserTitle));

            // when
            UserTitleResponse result = titleService.grantTitle(TEST_USER_ID, titleId);

            // then
            assertThat(result).isNotNull();
            verify(userTitleRepository, never()).save(any(UserTitle.class));
        }

        @Test
        @DisplayName("존재하지 않는 칭호를 부여하면 예외가 발생한다")
        void grantTitle_notFound_throwsException() {
            // given
            Long titleId = 999L;

            when(userTitleRepository.existsByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(false);
            when(titleRepository.findById(titleId)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> titleService.grantTitle(TEST_USER_ID, titleId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("칭호를 찾을 수 없습니다");
        }

        @Test
        @DisplayName("알림 비활성화로 칭호를 부여할 수 있다")
        void grantTitle_withoutNotify() {
            // given
            Long titleId = 1L;
            Title title = createTestTitle(titleId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle savedUserTitle = createTestUserTitle(1L, TEST_USER_ID, title, false, null);

            when(userTitleRepository.existsByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(false);
            when(titleRepository.findById(titleId)).thenReturn(Optional.of(title));
            when(userTitleRepository.save(any(UserTitle.class))).thenReturn(savedUserTitle);

            // when
            UserTitleResponse result = titleService.grantTitle(TEST_USER_ID, titleId, false);

            // then
            assertThat(result).isNotNull();
            verify(eventPublisher, never()).publishEvent(any(TitleAcquiredEvent.class));
        }
    }

    @Nested
    @DisplayName("equipTitle 테스트")
    class EquipTitleTest {

        @Test
        @DisplayName("칭호를 장착한다")
        void equipTitle_success() {
            // given
            Long titleId = 1L;
            Title title = createTestTitle(titleId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle userTitle = createTestUserTitle(1L, TEST_USER_ID, title, false, null);

            when(userTitleRepository.findByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(Optional.of(userTitle));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            UserTitleResponse result = titleService.equipTitle(TEST_USER_ID, titleId);

            // then
            assertThat(result).isNotNull();
            assertThat(userTitle.getIsEquipped()).isTrue();
            verify(userTitleRepository)
                    .unequipByUserIdAndPosition(TEST_USER_ID, TitlePosition.LEFT);
            // LUT-322: 벌크 해제(clearAutomatically)가 영속성 컨텍스트를 비우므로
            // 재조회 후 명시적 save까지 해야 장착이 유실되지 않는다 (가입 기본 칭호 미장착 회귀 방지)
            verify(userTitleRepository, times(2)).findByUserIdAndTitleId(TEST_USER_ID, titleId);
            verify(userTitleRepository).save(userTitle);
        }

        @Test
        @DisplayName("보유하지 않은 칭호를 장착하면 예외가 발생한다")
        void equipTitle_notOwned_throwsException() {
            // given
            Long titleId = 999L;

            when(userTitleRepository.findByUserIdAndTitleId(TEST_USER_ID, titleId))
                    .thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> titleService.equipTitle(TEST_USER_ID, titleId))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("보유하지 않은 칭호입니다.");
        }
    }

    @Nested
    @DisplayName("unequipTitle 테스트")
    class UnequipTitleTest {

        @Test
        @DisplayName("특정 포지션의 칭호를 해제한다")
        void unequipTitle_success() {
            // given
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            titleService.unequipTitle(TEST_USER_ID, TitlePosition.LEFT);

            // then
            verify(userTitleRepository)
                    .unequipByUserIdAndPosition(TEST_USER_ID, TitlePosition.LEFT);
        }
    }

    @Nested
    @DisplayName("unequipAllTitles 테스트")
    class UnequipAllTitlesTest {

        @Test
        @DisplayName("모든 칭호를 해제한다")
        void unequipAllTitles_success() {
            // given
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            titleService.unequipAllTitles(TEST_USER_ID);

            // then
            verify(userTitleRepository).unequipAllByUserId(TEST_USER_ID);
        }
    }

    @Nested
    @DisplayName("createTitle 테스트")
    class CreateTitleTest {

        @Test
        @DisplayName("새 칭호를 생성한다")
        void createTitle_success() {
            // given
            Title savedTitle = createTestTitle(1L, "테스트 칭호", TitlePosition.LEFT, TitleRarity.RARE);

            when(titleRepository.save(any(Title.class))).thenReturn(savedTitle);

            // when
            TitleResponse result =
                    titleService.createTitle(
                            "테스트 칭호",
                            "설명",
                            TitleRarity.RARE,
                            TitlePosition.LEFT,
                            TitleAcquisitionType.LEVEL,
                            "레벨 10 달성",
                            null);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getName()).isEqualTo("테스트 칭호");
            verify(titleRepository).save(any(Title.class));
        }
    }

    @Nested
    @DisplayName("initializeDefaultTitles 테스트")
    class InitializeDefaultTitlesTest {

        @Test
        @DisplayName("기본 칭호를 초기화한다")
        void initializeDefaultTitles_success() {
            // given
            when(titleRepository.count()).thenReturn(0L);
            when(titleRepository.save(any(Title.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            // when
            titleService.initializeDefaultTitles();

            // then
            verify(titleRepository, atLeastOnce()).save(any(Title.class));
        }

        @Test
        @DisplayName("이미 칭호가 있으면 초기화하지 않는다")
        void initializeDefaultTitles_alreadyExists() {
            // given
            when(titleRepository.count()).thenReturn(10L);

            // when
            titleService.initializeDefaultTitles();

            // then
            verify(titleRepository, never()).save(any(Title.class));
        }
    }

    @Nested
    @DisplayName("getTitlesByRarity 테스트")
    class GetTitlesByRarityTest {

        @Test
        @DisplayName("등급별 칭호를 조회한다")
        void getTitlesByRarity_success() {
            // given
            Title rareTitle1 = createTestTitle(1L, "숙련된", TitlePosition.LEFT, TitleRarity.RARE);
            Title rareTitle2 = createTestTitle(2L, "영웅", TitlePosition.RIGHT, TitleRarity.RARE);

            when(titleRepository.findByRarityAndIsActiveTrue(TitleRarity.RARE))
                    .thenReturn(List.of(rareTitle1, rareTitle2));

            // when
            List<TitleResponse> result = titleService.getTitlesByRarity(TitleRarity.RARE);

            // then
            assertThat(result).hasSize(2);
            assertThat(result).allMatch(t -> t.getRarity() == TitleRarity.RARE);
        }

        @Test
        @DisplayName("해당 등급의 칭호가 없으면 빈 목록을 반환한다")
        void getTitlesByRarity_empty() {
            // given
            when(titleRepository.findByRarityAndIsActiveTrue(TitleRarity.LEGENDARY))
                    .thenReturn(List.of());

            // when
            List<TitleResponse> result = titleService.getTitlesByRarity(TitleRarity.LEGENDARY);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getUserTitlesByPosition 테스트")
    class GetUserTitlesByPositionTest {

        @Test
        @DisplayName("사용자의 포지션별 칭호 목록을 조회한다")
        void getUserTitlesByPosition_success() {
            // given
            Title leftTitle1 = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title leftTitle2 = createTestTitle(2L, "성실한", TitlePosition.LEFT, TitleRarity.COMMON);
            Title rightTitle = createTestTitle(3L, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);

            UserTitle userTitle1 = createTestUserTitle(1L, TEST_USER_ID, leftTitle1, false, null);
            UserTitle userTitle2 = createTestUserTitle(2L, TEST_USER_ID, leftTitle2, false, null);
            UserTitle userTitle3 = createTestUserTitle(3L, TEST_USER_ID, rightTitle, false, null);

            when(userTitleRepository.findByUserIdWithTitle(TEST_USER_ID))
                    .thenReturn(List.of(userTitle1, userTitle2, userTitle3));

            // when
            List<UserTitleResponse> result =
                    titleService.getUserTitlesByPosition(TEST_USER_ID, TitlePosition.LEFT);

            // then
            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("해당 포지션의 칭호가 없으면 빈 목록을 반환한다")
        void getUserTitlesByPosition_empty() {
            // given
            Title rightTitle = createTestTitle(1L, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);
            UserTitle userTitle = createTestUserTitle(1L, TEST_USER_ID, rightTitle, false, null);

            when(userTitleRepository.findByUserIdWithTitle(TEST_USER_ID))
                    .thenReturn(List.of(userTitle));

            // when
            List<UserTitleResponse> result =
                    titleService.getUserTitlesByPosition(TEST_USER_ID, TitlePosition.LEFT);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getEquippedTitleByPosition 테스트")
    class GetEquippedTitleByPositionTest {

        @Test
        @DisplayName("포지션별 장착된 칭호를 조회한다")
        void getEquippedTitleByPosition_success() {
            // given
            Title leftTitle = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle userTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);

            when(userTitleRepository.findEquippedByUserIdAndPosition(
                            TEST_USER_ID, TitlePosition.LEFT))
                    .thenReturn(Optional.of(userTitle));

            // when
            Optional<UserTitleResponse> result =
                    titleService.getEquippedTitleByPosition(TEST_USER_ID, TitlePosition.LEFT);

            // then
            assertThat(result).isPresent();
            assertThat(result.get().getEquippedPosition()).isEqualTo(TitlePosition.LEFT);
        }

        @Test
        @DisplayName("장착된 칭호가 없으면 빈 Optional을 반환한다")
        void getEquippedTitleByPosition_empty() {
            // given
            when(userTitleRepository.findEquippedByUserIdAndPosition(
                            TEST_USER_ID, TitlePosition.RIGHT))
                    .thenReturn(Optional.empty());

            // when
            Optional<UserTitleResponse> result =
                    titleService.getEquippedTitleByPosition(TEST_USER_ID, TitlePosition.RIGHT);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getDetailedEquippedTitleInfo 테스트")
    class GetDetailedEquippedTitleInfoTest {

        @Test
        @DisplayName("LEFT와 RIGHT 모두 장착되어 있을 때 상세 정보를 반환한다")
        void getDetailedEquippedTitleInfo_both() {
            // given
            Title leftTitle = createTestTitle(1L, "전설적인", TitlePosition.LEFT, TitleRarity.EPIC);
            Title rightTitle = createTestTitle(2L, "영웅", TitlePosition.RIGHT, TitleRarity.RARE);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            TitleService.DetailedTitleInfo result =
                    titleService.getDetailedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.combinedName()).isEqualTo("전설적인 영웅");
            assertThat(result.highestRarity()).isEqualTo(TitleRarity.EPIC);
            assertThat(result.leftTitle()).isEqualTo("전설적인");
            assertThat(result.leftRarity()).isEqualTo(TitleRarity.EPIC);
            assertThat(result.rightTitle()).isEqualTo("영웅");
            assertThat(result.rightRarity()).isEqualTo(TitleRarity.RARE);
        }

        @Test
        @DisplayName("LEFT만 장착되어 있을 때 상세 정보를 반환한다")
        void getDetailedEquippedTitleInfo_onlyLeft() {
            // given
            Title leftTitle = createTestTitle(1L, "성실한", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle));

            // when
            TitleService.DetailedTitleInfo result =
                    titleService.getDetailedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.combinedName()).isEqualTo("성실한");
            assertThat(result.highestRarity()).isEqualTo(TitleRarity.COMMON);
            assertThat(result.leftTitle()).isEqualTo("성실한");
            assertThat(result.leftRarity()).isEqualTo(TitleRarity.COMMON);
            assertThat(result.rightTitle()).isNull();
            assertThat(result.rightRarity()).isNull();
        }

        @Test
        @DisplayName("RIGHT만 장착되어 있을 때 상세 정보를 반환한다")
        void getDetailedEquippedTitleInfo_onlyRight() {
            // given
            Title rightTitle =
                    createTestTitle(2L, "모험가", TitlePosition.RIGHT, TitleRarity.UNCOMMON);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(rightUserTitle));

            // when
            TitleService.DetailedTitleInfo result =
                    titleService.getDetailedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.combinedName()).isEqualTo("모험가");
            assertThat(result.highestRarity()).isEqualTo(TitleRarity.UNCOMMON);
            assertThat(result.leftTitle()).isNull();
            assertThat(result.leftRarity()).isNull();
            assertThat(result.rightTitle()).isEqualTo("모험가");
            assertThat(result.rightRarity()).isEqualTo(TitleRarity.UNCOMMON);
        }

        @Test
        @DisplayName("장착된 칭호가 없으면 null로 구성된 상세 정보를 반환한다")
        void getDetailedEquippedTitleInfo_empty() {
            // given
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            TitleService.DetailedTitleInfo result =
                    titleService.getDetailedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.combinedName()).isNull();
            assertThat(result.highestRarity()).isNull();
            assertThat(result.leftTitle()).isNull();
            assertThat(result.leftRarity()).isNull();
            assertThat(result.rightTitle()).isNull();
            assertThat(result.rightRarity()).isNull();
        }
    }

    @Nested
    @DisplayName("grantAndEquipDefaultTitles 테스트")
    class GrantAndEquipDefaultTitlesTest {

        @Test
        @DisplayName("신규 사용자에게 기본 칭호를 부여하고 장착한다")
        void grantAndEquipDefaultTitles_success() {
            // given
            Long leftTitleId = 77L; // 신입 (COMMON, LEFT)
            Long rightTitleId = 78L; // 수련생 (COMMON, RIGHT)
            Title leftTitle =
                    createTestTitle(leftTitleId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title rightTitle =
                    createTestTitle(rightTitleId, "수련생", TitlePosition.RIGHT, TitleRarity.COMMON);

            UserTitle leftUserTitle = createTestUserTitle(1L, TEST_USER_ID, leftTitle, false, null);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, false, null);

            // 기본 칭호 존재 확인 설정
            when(titleRepository.existsById(leftTitleId)).thenReturn(true);
            when(titleRepository.existsById(rightTitleId)).thenReturn(true);

            // grantTitle 설정
            when(userTitleRepository.existsByUserIdAndTitleId(TEST_USER_ID, leftTitleId))
                    .thenReturn(false);
            when(userTitleRepository.existsByUserIdAndTitleId(TEST_USER_ID, rightTitleId))
                    .thenReturn(false);
            when(titleRepository.findById(leftTitleId)).thenReturn(Optional.of(leftTitle));
            when(titleRepository.findById(rightTitleId)).thenReturn(Optional.of(rightTitle));
            when(userTitleRepository.save(any(UserTitle.class)))
                    .thenReturn(leftUserTitle)
                    .thenReturn(rightUserTitle);

            // equipTitle 설정
            when(userTitleRepository.findByUserIdAndTitleId(TEST_USER_ID, leftTitleId))
                    .thenReturn(Optional.of(leftUserTitle));
            when(userTitleRepository.findByUserIdAndTitleId(TEST_USER_ID, rightTitleId))
                    .thenReturn(Optional.of(rightUserTitle));
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            titleService.grantAndEquipDefaultTitles(TEST_USER_ID);

            // then
            verify(userTitleRepository, atLeastOnce()).save(any(UserTitle.class));
            verify(userTitleRepository)
                    .unequipByUserIdAndPosition(TEST_USER_ID, TitlePosition.LEFT);
            verify(userTitleRepository)
                    .unequipByUserIdAndPosition(TEST_USER_ID, TitlePosition.RIGHT);
            // 이벤트가 발행되지 않음 확인 (기본 칭호는 notify=false)
            verify(eventPublisher, never()).publishEvent(any(TitleAcquiredEvent.class));
        }
    }

    @Nested
    @DisplayName("changeTitles 테스트")
    class ChangeTitlesTest {

        @Test
        @DisplayName("같은 ID로 칭호 변경 시 예외가 발생한다")
        void changeTitles_sameId_throwsException() {
            // given
            Long sameId = 1L;

            // when & then
            assertThatThrownBy(() -> titleService.changeTitles(TEST_USER_ID, sameId, sameId))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class);
        }

        @Test
        @DisplayName("존재하지 않는 좌측 칭호 ID로 변경 시 예외가 발생한다")
        void changeTitles_leftNotFound_throwsException() {
            // given
            Long leftId = 999L;
            Long rightId = 2L;

            when(userTitleRepository.existsById(leftId)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> titleService.changeTitles(TEST_USER_ID, leftId, rightId))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class);
        }

        @Test
        @DisplayName("존재하지 않는 우측 칭호 ID로 변경 시 예외가 발생한다")
        void changeTitles_rightNotFound_throwsException() {
            // given
            Long leftId = 1L;
            Long rightId = 999L;

            when(userTitleRepository.existsById(leftId)).thenReturn(true);
            when(userTitleRepository.existsById(rightId)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> titleService.changeTitles(TEST_USER_ID, leftId, rightId))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class);
        }

        @Test
        @DisplayName("다른 사용자의 좌측 칭호로 변경 시 예외가 발생한다")
        void changeTitles_leftOwnerMismatch_throwsException() {
            // given
            Long leftId = 1L;
            Long rightId = 2L;
            String otherUserId = "other-user";

            Title leftTitle = createTestTitle(leftId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(leftId, otherUserId, leftTitle, false, null);

            when(userTitleRepository.existsById(leftId)).thenReturn(true);
            when(userTitleRepository.existsById(rightId)).thenReturn(true);
            when(userTitleRepository.findById(leftId)).thenReturn(Optional.of(leftUserTitle));

            // when & then
            assertThatThrownBy(() -> titleService.changeTitles(TEST_USER_ID, leftId, rightId))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class);
        }

        @Test
        @DisplayName("다른 사용자의 우측 칭호로 변경 시 예외가 발생한다")
        void changeTitles_rightOwnerMismatch_throwsException() {
            // given
            Long leftId = 1L;
            Long rightId = 2L;
            String otherUserId = "other-user";

            Title leftTitle = createTestTitle(leftId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title rightTitle =
                    createTestTitle(rightId, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(leftId, TEST_USER_ID, leftTitle, false, null);
            UserTitle rightUserTitle =
                    createTestUserTitle(rightId, otherUserId, rightTitle, false, null);

            when(userTitleRepository.existsById(leftId)).thenReturn(true);
            when(userTitleRepository.existsById(rightId)).thenReturn(true);
            when(userTitleRepository.findById(leftId)).thenReturn(Optional.of(leftUserTitle));
            when(userTitleRepository.findById(rightId)).thenReturn(Optional.of(rightUserTitle));

            // when & then
            assertThatThrownBy(() -> titleService.changeTitles(TEST_USER_ID, leftId, rightId))
                    .isInstanceOf(io.pinkspider.global.exception.CustomException.class);
        }

        @Test
        @DisplayName("유효한 칭호로 변경 성공")
        void changeTitles_success() {
            // given
            Long leftId = 1L;
            Long rightId = 2L;

            Title leftTitle = createTestTitle(leftId, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            Title rightTitle =
                    createTestTitle(rightId, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(leftId, TEST_USER_ID, leftTitle, false, null);
            UserTitle rightUserTitle =
                    createTestUserTitle(rightId, TEST_USER_ID, rightTitle, false, null);

            when(userTitleRepository.existsById(leftId)).thenReturn(true);
            when(userTitleRepository.existsById(rightId)).thenReturn(true);
            when(userTitleRepository.findById(leftId)).thenReturn(Optional.of(leftUserTitle));
            when(userTitleRepository.findById(rightId)).thenReturn(Optional.of(rightUserTitle));
            when(userTitleRepository.save(leftUserTitle)).thenReturn(leftUserTitle);
            when(userTitleRepository.save(rightUserTitle)).thenReturn(rightUserTitle);
            // getCombinedEquippedTitleInfo 호출을 위해 findEquippedTitlesByUserId mock
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            TitleService.TitleChangeResult result =
                    titleService.changeTitles(TEST_USER_ID, leftId, rightId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.leftTitle()).isEqualTo(leftUserTitle);
            assertThat(result.rightTitle()).isEqualTo(rightUserTitle);
            verify(userTitleRepository).unequipAllByUserId(TEST_USER_ID);
            verify(eventPublisher).publishEvent(any(TitleEquippedEvent.class));
        }
    }

    @Nested
    @DisplayName("grantAndEquipDefaultTitles 추가 분기 테스트")
    class GrantAndEquipDefaultTitlesExtraTest {

        @Test
        @DisplayName("기본 LEFT 칭호가 없으면 예외가 발생한다")
        void grantAndEquipDefaultTitles_leftMissing_throwsException() {
            // given
            when(titleRepository.existsById(77L)).thenReturn(false);
            when(titleRepository.existsById(78L)).thenReturn(true);

            // when & then
            assertThatThrownBy(() -> titleService.grantAndEquipDefaultTitles(TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("기본 RIGHT 칭호가 없으면 예외가 발생한다")
        void grantAndEquipDefaultTitles_rightMissing_throwsException() {
            // given
            when(titleRepository.existsById(77L)).thenReturn(true);
            when(titleRepository.existsById(78L)).thenReturn(false);

            // when & then
            assertThatThrownBy(() -> titleService.grantAndEquipDefaultTitles(TEST_USER_ID))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("getEquippedLeftTitleNameMap 테스트")
    class GetEquippedLeftTitleNameMapTest {

        @Test
        @DisplayName("빈 userIds 입력 시 빈 Map을 반환한다")
        void getEquippedLeftTitleNameMap_emptyIds() {
            // when
            var result = titleService.getEquippedLeftTitleNameMap(List.of());

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("null userIds 입력 시 빈 Map을 반환한다")
        void getEquippedLeftTitleNameMap_nullIds() {
            // when
            var result = titleService.getEquippedLeftTitleNameMap(null);

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("정상적으로 LEFT 칭호 이름을 반환한다")
        void getEquippedLeftTitleNameMap_success() {
            // given
            Title leftTitle = createTestTitle(1L, "신입", TitlePosition.LEFT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);

            when(userTitleRepository.findEquippedTitlesByUserIdIn(List.of(TEST_USER_ID)))
                    .thenReturn(List.of(leftUserTitle));

            // when
            var result = titleService.getEquippedLeftTitleNameMap(List.of(TEST_USER_ID));

            // then
            assertThat(result).containsKey(TEST_USER_ID);
            assertThat(result.get(TEST_USER_ID)).isEqualTo("신입");
        }
    }

    @Nested
    @DisplayName("getEquippedTitleEntitiesByUserIds 테스트")
    class GetEquippedTitleEntitiesByUserIdsTest {

        @Test
        @DisplayName("빈 userIds 입력 시 빈 Map을 반환한다")
        void getEquippedTitleEntitiesByUserIds_emptyIds() {
            // when
            var result = titleService.getEquippedTitleEntitiesByUserIds(List.of());

            // then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("null userIds 입력 시 빈 Map을 반환한다")
        void getEquippedTitleEntitiesByUserIds_nullIds() {
            // when
            var result = titleService.getEquippedTitleEntitiesByUserIds(null);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("countUserTitles 테스트")
    class CountUserTitlesTest {

        @Test
        @DisplayName("사용자의 칭호 수를 반환한다")
        void countUserTitles_success() {
            // given
            when(userTitleRepository.countByUserId(TEST_USER_ID)).thenReturn(3L);

            // when
            long result = titleService.countUserTitles(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo(3L);
        }
    }

    @Nested
    @DisplayName("getCombinedEquippedTitleName 테스트")
    class GetCombinedEquippedTitleNameTest {

        @Test
        @DisplayName("장착된 칭호의 조합된 이름을 반환한다")
        void getCombinedEquippedTitleName_success() {
            // given
            Title leftTitle = createTestTitle(1L, "전설적인", TitlePosition.LEFT, TitleRarity.EPIC);
            Title rightTitle = createTestTitle(2L, "영웅", TitlePosition.RIGHT, TitleRarity.RARE);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            String result = titleService.getCombinedEquippedTitleName(TEST_USER_ID);

            // then
            assertThat(result).isEqualTo("전설적인 영웅");
        }

        @Test
        @DisplayName("장착된 칭호가 없으면 null을 반환한다")
        void getCombinedEquippedTitleName_empty() {
            // given
            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of());

            // when
            String result = titleService.getCombinedEquippedTitleName(TEST_USER_ID);

            // then
            assertThat(result).isNull();
        }
    }

    @Nested
    @DisplayName("getCombinedEquippedTitleInfo 추가 테스트")
    class GetCombinedEquippedTitleInfoAdditionalTest {

        @Test
        @DisplayName("LEFT만 장착되어 있을 때 LEFT 칭호만 반환한다")
        void getCombinedEquippedTitleInfo_onlyLeft() {
            // given
            Title leftTitle = createTestTitle(1L, "전설적인", TitlePosition.LEFT, TitleRarity.EPIC);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle));

            // when
            TitleService.TitleInfo result = titleService.getCombinedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.name()).isEqualTo("전설적인");
            assertThat(result.rarity()).isEqualTo(TitleRarity.EPIC);
        }

        @Test
        @DisplayName("RIGHT만 장착되어 있을 때 RIGHT 칭호만 반환한다")
        void getCombinedEquippedTitleInfo_onlyRight() {
            // given
            Title rightTitle = createTestTitle(2L, "영웅", TitlePosition.RIGHT, TitleRarity.RARE);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(rightUserTitle));

            // when
            TitleService.TitleInfo result = titleService.getCombinedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.name()).isEqualTo("영웅");
            assertThat(result.rarity()).isEqualTo(TitleRarity.RARE);
        }

        @Test
        @DisplayName("LEFT가 더 높은 등급일 때 LEFT의 등급을 반환한다")
        void getCombinedEquippedTitleInfo_leftHigherRarity() {
            // given
            Title leftTitle =
                    createTestTitle(1L, "전설적인", TitlePosition.LEFT, TitleRarity.LEGENDARY);
            Title rightTitle = createTestTitle(2L, "모험가", TitlePosition.RIGHT, TitleRarity.COMMON);
            UserTitle leftUserTitle =
                    createTestUserTitle(1L, TEST_USER_ID, leftTitle, true, TitlePosition.LEFT);
            UserTitle rightUserTitle =
                    createTestUserTitle(2L, TEST_USER_ID, rightTitle, true, TitlePosition.RIGHT);

            when(userTitleRepository.findEquippedTitlesByUserId(TEST_USER_ID))
                    .thenReturn(List.of(leftUserTitle, rightUserTitle));

            // when
            TitleService.TitleInfo result = titleService.getCombinedEquippedTitleInfo(TEST_USER_ID);

            // then
            assertThat(result.name()).isEqualTo("전설적인 모험가");
            assertThat(result.rarity()).isEqualTo(TitleRarity.LEGENDARY);
        }
    }

    @Nested
    @DisplayName("LUT-255 다국어")
    class LocaleTest {

        private Title createTestTitleWithEn(
                Long id,
                String name,
                String nameEn,
                String description,
                String descriptionEn,
                TitlePosition position,
                TitleRarity rarity) {
            Title title =
                    Title.builder()
                            .name(name)
                            .nameEn(nameEn)
                            .description(description)
                            .descriptionEn(descriptionEn)
                            .rarity(rarity)
                            .positionType(position)
                            .acquisitionType(TitleAcquisitionType.LEVEL)
                            .acquisitionCondition("레벨 달성")
                            .colorCode(rarity.getColorCode())
                            .isActive(true)
                            .build();
            setId(title, id);
            return title;
        }

        @Test
        @DisplayName("locale=en이면 getUserTitles 응답의 이름/설명이 영어로 채워진다")
        void getUserTitles_localeEn_returnsEnglish() {
            // given
            Title title =
                    createTestTitleWithEn(
                            1L,
                            "신입",
                            "Newbie",
                            "이제 막 시작한",
                            "Just started",
                            TitlePosition.LEFT,
                            TitleRarity.COMMON);
            UserTitle userTitle =
                    createTestUserTitle(1L, TEST_USER_ID, title, true, TitlePosition.LEFT);

            when(userTitleRepository.findByUserIdWithTitle(TEST_USER_ID))
                    .thenReturn(List.of(userTitle));

            // when
            List<UserTitleResponse> result = titleService.getUserTitles(TEST_USER_ID, "en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("Newbie");
            assertThat(result.get(0).getDisplayName()).isEqualTo("Newbie");
            assertThat(result.get(0).getDescription()).isEqualTo("Just started");
        }

        @Test
        @DisplayName("locale=null이면 getUserTitles 응답이 한국어로 채워진다")
        void getUserTitles_localeNull_returnsKorean() {
            // given
            Title title =
                    createTestTitleWithEn(
                            1L,
                            "신입",
                            "Newbie",
                            "이제 막 시작한",
                            "Just started",
                            TitlePosition.LEFT,
                            TitleRarity.COMMON);
            UserTitle userTitle =
                    createTestUserTitle(1L, TEST_USER_ID, title, true, TitlePosition.LEFT);

            when(userTitleRepository.findByUserIdWithTitle(TEST_USER_ID))
                    .thenReturn(List.of(userTitle));

            // when
            List<UserTitleResponse> result = titleService.getUserTitles(TEST_USER_ID, null);

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("신입");
            assertThat(result.get(0).getDescription()).isEqualTo("이제 막 시작한");
        }

        @Test
        @DisplayName("locale=en이면 getAllTitles 응답의 이름이 영어로 채워진다")
        void getAllTitles_localeEn_returnsEnglish() {
            // given
            Title title =
                    createTestTitleWithEn(
                            2L,
                            "모험가",
                            "Adventurer",
                            "모험을 시작한 자",
                            "One who started an adventure",
                            TitlePosition.RIGHT,
                            TitleRarity.COMMON);

            when(titleRepository.findByIsActiveTrue()).thenReturn(List.of(title));

            // when
            List<TitleResponse> result = titleService.getAllTitles("en");

            // then
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getName()).isEqualTo("Adventurer");
            assertThat(result.get(0).getDisplayName()).isEqualTo("Adventurer");
        }

        @Test
        @DisplayName("locale=en이면 getEquippedTitleByPosition 응답의 이름이 영어로 채워진다")
        void getEquippedTitleByPosition_localeEn_returnsEnglish() {
            // given
            Title title =
                    createTestTitleWithEn(
                            3L,
                            "전설적인",
                            "Legendary",
                            "전설로 기록될",
                            "To be recorded as a legend",
                            TitlePosition.LEFT,
                            TitleRarity.EPIC);
            UserTitle userTitle =
                    createTestUserTitle(1L, TEST_USER_ID, title, true, TitlePosition.LEFT);

            when(userTitleRepository.findEquippedByUserIdAndPosition(
                            TEST_USER_ID, TitlePosition.LEFT))
                    .thenReturn(Optional.of(userTitle));

            // when
            Optional<UserTitleResponse> result =
                    titleService.getEquippedTitleByPosition(TEST_USER_ID, TitlePosition.LEFT, "en");

            // then
            assertThat(result).isPresent();
            assertThat(result.get().getName()).isEqualTo("Legendary");
        }
    }
}
