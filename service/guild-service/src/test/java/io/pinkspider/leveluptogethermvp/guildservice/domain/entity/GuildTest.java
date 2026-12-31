package io.pinkspider.leveluptogethermvp.guildservice.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Guild 엔티티 테스트")
class GuildTest {

    private static Guild guild() {
        return Guild.builder()
                .name("테스트 길드")
                .visibility(GuildVisibility.PUBLIC)
                .masterId("master-1")
                .categoryId(1L)
                .build();
    }

    @Nested
    @DisplayName("inviteLinkRequiresApproval — 초대 링크 참여가 마스터 승인을 거치는가")
    class InviteLinkRequiresApprovalTest {

        @ParameterizedTest(name = "{0} + {1} → {2}")
        @CsvSource({
            "PUBLIC, APPROVAL_REQUIRED, true",
            "PUBLIC, OPEN, false",
            // 비공개(초대 전용) 길드는 가입 방식 값과 상관없이 링크로 바로 가입된다
            "PRIVATE, APPROVAL_REQUIRED, false",
            "PRIVATE, OPEN, false",
        })
        @DisplayName("공개 길드이고 승인 가입일 때만 승인을 거친다")
        void onlyPublicApprovalGuild(
                GuildVisibility visibility, GuildJoinType joinType, boolean expected) {
            Guild guild = guild();
            guild.setVisibility(visibility);
            guild.setJoinType(joinType);

            assertThat(guild.inviteLinkRequiresApproval()).isEqualTo(expected);
        }

        @Test
        @DisplayName("가입 방식을 정하지 않은 길드는 자유 가입(기본값)이라 승인을 거치지 않는다")
        void defaultJoinTypeIsOpen() {
            assertThat(guild().inviteLinkRequiresApproval()).isFalse();
        }
    }

    @Nested
    @DisplayName("removePoint — 취소한 길드 미션 수행의 포인트를 뺀다 (LUT-860)")
    class RemovePointTest {

        @Test
        @DisplayName("누적 포인트와 현재 포인트에서 같은 만큼 뺀다")
        void removePoint_subtractsBoth() {
            Guild guild = guild();
            guild.addPoint(10);

            guild.removePoint(3);

            assertThat(guild.getTotalPoint()).isEqualTo(7);
            assertThat(guild.getCurrentPoint()).isEqualTo(7);
        }

        @Test
        @DisplayName("가진 것보다 많이 빼도 0 밑으로 내려가지 않는다 — 누적·현재 따로 0 에서 멈춘다")
        void removePoint_floorsAtZero() {
            // 레벨 2(누적 30)에서 5점을 더 모은 길드: 누적 35, 현재 5
            Guild guild = guild();
            guild.setTotalPoint(35);
            guild.setCurrentPoint(5);

            guild.removePoint(8);

            assertThat(guild.getTotalPoint()).isEqualTo(27);
            assertThat(guild.getCurrentPoint()).isZero();

            guild.removePoint(100);

            assertThat(guild.getTotalPoint()).isZero();
            assertThat(guild.getCurrentPoint()).isZero();
        }

        @Test
        @DisplayName("포인트가 레벨 기준 밑으로 내려가도 레벨·정원은 건드리지 않는다 (레벨은 내리지 않는다)")
        void removePoint_keepsLevel() {
            // 레벨 3(누적 60)에서 5점을 더 모은 길드
            Guild guild = guild();
            guild.setCurrentLevel(3);
            guild.setTotalPoint(65);
            guild.setCurrentPoint(5);
            Integer maxMembers = guild.getMaxMembers();

            guild.removePoint(6);

            assertThat(guild.getCurrentLevel()).isEqualTo(3);
            assertThat(guild.getMaxMembers()).isEqualTo(maxMembers);
            assertThat(guild.getTotalPoint()).isEqualTo(59);
            assertThat(guild.getCurrentPoint()).isZero();
        }

        @Test
        @DisplayName("0 을 빼면 그대로다")
        void removePoint_zero() {
            Guild guild = guild();
            guild.addPoint(4);

            guild.removePoint(0);

            assertThat(guild.getTotalPoint()).isEqualTo(4);
            assertThat(guild.getCurrentPoint()).isEqualTo(4);
        }
    }

    @Nested
    @DisplayName("정원 = 레벨 정원 + 추가 정원 (LUT-962)")
    class MaxMembersTest {

        @Test
        @DisplayName("새 길드는 추가 정원 0, 정원 10 이다")
        void defaults() {
            Guild guild = guild();

            assertThat(guild.getExtraMaxMembers()).isZero();
            assertThat(guild.extraMaxMembersOrZero()).isZero();
            assertThat(guild.levelMaxMembers()).isEqualTo(10);
            assertThat(guild.getMaxMembers()).isEqualTo(10);
        }

        @Test
        @DisplayName("정원 공식: 레벨 정원(10 + (레벨 - 1)) + 추가 정원")
        void formula() {
            assertThat(Guild.maxMembersFor(1, 0)).isEqualTo(10);
            assertThat(Guild.maxMembersFor(1, 40)).isEqualTo(50);
            assertThat(Guild.maxMembersFor(3, 40)).isEqualTo(52);
            assertThat(Guild.maxMembersFor(4, 500)).isEqualTo(513);
        }

        @Test
        @DisplayName("추가 정원을 바꾸면 그 자리에서 정원도 다시 계산한다 — 늘릴 때와 줄일 때")
        void changeExtraMaxMembers_recalculates() {
            Guild guild = guild();
            guild.setCurrentLevel(3);

            guild.changeExtraMaxMembers(40);

            assertThat(guild.getExtraMaxMembers()).isEqualTo(40);
            assertThat(guild.levelMaxMembers()).isEqualTo(12);
            assertThat(guild.getMaxMembers()).isEqualTo(52);

            guild.changeExtraMaxMembers(0);

            assertThat(guild.getExtraMaxMembers()).isZero();
            assertThat(guild.getMaxMembers()).isEqualTo(12);
        }

        @Test
        @DisplayName("레벨이 바뀐 뒤 다시 계산하면 추가 정원은 그대로 얹힌다")
        void recalculateMaxMembers_keepsExtraAcrossLevels() {
            Guild guild = guild();
            guild.changeExtraMaxMembers(40);
            assertThat(guild.getMaxMembers()).isEqualTo(50);

            guild.setCurrentLevel(2);
            guild.recalculateMaxMembers();

            assertThat(guild.getExtraMaxMembers()).isEqualTo(40);
            assertThat(guild.getMaxMembers()).isEqualTo(51);
        }

        @Test
        @DisplayName("추가 정원이 비어 있는 객체(빌더에 null)는 0 으로 보고 레벨 정원만 쓴다")
        void nullExtraIsZero() {
            Guild guild =
                    Guild.builder()
                            .name("테스트 길드")
                            .visibility(GuildVisibility.PUBLIC)
                            .masterId("master-1")
                            .categoryId(1L)
                            .currentLevel(2)
                            .extraMaxMembers(null)
                            .build();

            assertThat(guild.extraMaxMembersOrZero()).isZero();

            guild.recalculateMaxMembers();

            assertThat(guild.getMaxMembers()).isEqualTo(11);
        }
    }
}
