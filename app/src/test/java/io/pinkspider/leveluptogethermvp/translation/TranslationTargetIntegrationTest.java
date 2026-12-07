package io.pinkspider.leveluptogethermvp.translation;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.enums.MissionStatus;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildChatMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectConversation;
import io.pinkspider.leveluptogethermvp.chatservice.domain.entity.GuildDirectMessage;
import io.pinkspider.leveluptogethermvp.chatservice.domain.enums.ChatMessageType;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildChatMessageRepository;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectConversationRepository;
import io.pinkspider.leveluptogethermvp.chatservice.infrastructure.GuildDirectMessageRepository;
import io.pinkspider.leveluptogethermvp.guildservice.application.GuildSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.admin.GuildSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.missionservice.application.MissionSourceLocaleBackfillService;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionSourceLocaleBackfillResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.Mission;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-894: 번역 대상 확대를 실제 DB(H2)로 확인한다 — 길드·미션 엔티티 콜백(@PrePersist·@PreUpdate)이 원문 언어를 판정하는가, 백필
 * JPQL(커서 읽기·"아직 빈 행만" 일괄 UPDATE)이 채우고 다시 돌려도 같은가, 채팅 묶음 번역이 읽는 JPQL(그 scope·사람 메시지·삭제 제외)이 맞는가.
 *
 * <p>Mockito 단위 테스트로는 콜백 호출·JPQL 을 볼 수 없다. 공용 테스트 컨텍스트(목·속성 없음, {@code SourceLocaleIntegrationTest}
 * 와 같은 설정이라 새 컨텍스트를 만들지 않는다)를 쓰고, 백필이 표 전체를 보므로 실제로 커밋한 뒤 만든 행을 끝에 직접 지운다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("번역 대상 확대 통합 테스트 (LUT-894)")
class TranslationTargetIntegrationTest {

    @Autowired private GuildRepository guildRepository;
    @Autowired private GuildSourceLocaleBackfillService guildBackfillService;

    @Autowired private MissionRepository missionRepository;
    @Autowired private MissionSourceLocaleBackfillService missionBackfillService;

    @Autowired private GuildChatMessageRepository chatMessageRepository;
    @Autowired private GuildDirectConversationRepository conversationRepository;
    @Autowired private GuildDirectMessageRepository directMessageRepository;

    @Autowired
    @Qualifier("guildTransactionManager")
    private PlatformTransactionManager guildTransactionManager;

    @Autowired
    @Qualifier("missionTransactionManager")
    private PlatformTransactionManager missionTransactionManager;

    @Autowired
    @Qualifier("chatTransactionManager")
    private PlatformTransactionManager chatTransactionManager;

    @Autowired
    @Qualifier("guildDataSource")
    private DataSource guildDataSource;

    @Autowired
    @Qualifier("missionDataSource")
    private DataSource missionDataSource;

    @Test
    @DisplayName("길드: 저장·수정 때 이름+소개로 판정, 백필은 빈 행만 채우고 다시 돌려도 같다")
    void guildSourceLocale() {
        TransactionTemplate tx = new TransactionTemplate(guildTransactionManager);
        JdbcTemplate jdbc = new JdbcTemplate(guildDataSource);

        Guild korean =
                guildRepository.saveAndFlush(
                        Guild.builder()
                                .name("새벽 러닝 크루 lut894")
                                .description("매일 아침 같이 달려요")
                                .visibility(GuildVisibility.PUBLIC)
                                .masterId("lut894-master")
                                .categoryId(1L)
                                .build());
        Guild latin =
                guildRepository.saveAndFlush(
                        Guild.builder()
                                .name("lut894 Morning Club")
                                .visibility(GuildVisibility.PUBLIC)
                                .masterId("lut894-master")
                                .categoryId(1L)
                                .build());
        Long koreanId = korean.getId();
        Long latinId = latin.getId();
        try {
            // @PrePersist
            assertThat(sourceLocale(jdbc, "guild", koreanId)).isEqualTo("ko");
            assertThat(sourceLocale(jdbc, "guild", latinId)).isNull();

            // @PreUpdate — 소개를 바꾸면 다시 판정 (소개가 없어도 이름으로)
            tx.executeWithoutResult(
                    status -> {
                        Guild g = guildRepository.findById(koreanId).orElseThrow();
                        g.setName("朝活クラブ");
                        g.setDescription(null);
                    });
            assertThat(sourceLocale(jdbc, "guild", koreanId)).isEqualTo("ja");

            // 배포 전 행처럼 비운다 (엔티티로 비우면 @PreUpdate 가 다시 채운다)
            jdbc.update("UPDATE guild SET source_locale = NULL WHERE id = ?", koreanId);

            GuildSourceLocaleBackfillResponse first = guildBackfillService.backfill();
            assertThat(first.guilds().filled()).isGreaterThanOrEqualTo(1);
            assertThat(sourceLocale(jdbc, "guild", koreanId)).isEqualTo("ja");
            assertThat(sourceLocale(jdbc, "guild", latinId)).isNull();

            GuildSourceLocaleBackfillResponse second = guildBackfillService.backfill();
            assertThat(second.guilds().filled()).isZero();
        } finally {
            tx.executeWithoutResult(
                    status -> guildRepository.deleteAllById(List.of(koreanId, latinId)));
        }
    }

    @Test
    @DisplayName("미션: 저장·수정 때 제목+설명으로 판정, 백필은 빈 행만 채우고 다시 돌려도 같다")
    void missionSourceLocale() {
        TransactionTemplate tx = new TransactionTemplate(missionTransactionManager);
        JdbcTemplate jdbc = new JdbcTemplate(missionDataSource);

        Mission korean = missionRepository.saveAndFlush(mission("아침 달리기", "매일 30분 달리기"));
        Mission latin = missionRepository.saveAndFlush(mission("lut894 run", "every day"));
        Long koreanId = korean.getId();
        Long latinId = latin.getId();
        try {
            assertThat(sourceLocale(jdbc, "mission", koreanId)).isEqualTo("ko");
            assertThat(sourceLocale(jdbc, "mission", latinId)).isNull();

            tx.executeWithoutResult(
                    status -> {
                        Mission m = missionRepository.findById(koreanId).orElseThrow();
                        m.setTitle("أكمل مهمتي اليوم");
                        m.setDescription(null);
                    });
            assertThat(sourceLocale(jdbc, "mission", koreanId)).isEqualTo("ar");

            jdbc.update("UPDATE mission SET source_locale = NULL WHERE id = ?", koreanId);

            MissionSourceLocaleBackfillResponse first = missionBackfillService.backfill();
            assertThat(first.missions().filled()).isGreaterThanOrEqualTo(1);
            assertThat(sourceLocale(jdbc, "mission", koreanId)).isEqualTo("ar");
            assertThat(sourceLocale(jdbc, "mission", latinId)).isNull();

            MissionSourceLocaleBackfillResponse second = missionBackfillService.backfill();
            assertThat(second.missions().filled()).isZero();
        } finally {
            tx.executeWithoutResult(
                    status -> missionRepository.deleteAllById(List.of(koreanId, latinId)));
        }
    }

    @Test
    @DisplayName("길드 채팅 묶음 번역 조회: 그 길드의 요청한 ID 중 사람 메시지만 — 시스템·삭제·다른 길드·차단한 유저 제외")
    void guildChatTranslatableMessages() {
        new TransactionTemplate(chatTransactionManager)
                .executeWithoutResult(
                        status -> {
                            long guildId = 894_001L;
                            GuildChatMessage text =
                                    chatMessageRepository.save(
                                            GuildChatMessage.createTextMessage(
                                                    guildId, "lut894-a", "a", "こんにちは"));
                            GuildChatMessage image =
                                    chatMessageRepository.save(
                                            GuildChatMessage.builder()
                                                    .guildId(guildId)
                                                    .senderId("lut894-a")
                                                    .messageType(ChatMessageType.IMAGE)
                                                    .content("사진 설명")
                                                    .imageUrl("https://example.com/a.png")
                                                    .build());
                            GuildChatMessage system =
                                    chatMessageRepository.save(
                                            GuildChatMessage.createSystemMessage(
                                                    guildId,
                                                    ChatMessageType.SYSTEM_JOIN,
                                                    "a님이 길드에 가입했습니다."));
                            GuildChatMessage deleted =
                                    GuildChatMessage.createTextMessage(
                                            guildId, "lut894-a", "a", "지운 메시지");
                            deleted.delete();
                            deleted = chatMessageRepository.save(deleted);
                            GuildChatMessage blocked =
                                    chatMessageRepository.save(
                                            GuildChatMessage.createTextMessage(
                                                    guildId, "lut894-blocked", "b", "차단한 유저"));
                            GuildChatMessage otherGuild =
                                    chatMessageRepository.save(
                                            GuildChatMessage.createTextMessage(
                                                    894_002L, "lut894-a", "a", "다른 길드"));

                            List<GuildChatMessage> found =
                                    chatMessageRepository.findTranslatableMessages(
                                            guildId,
                                            List.of(
                                                    text.getId(),
                                                    image.getId(),
                                                    system.getId(),
                                                    deleted.getId(),
                                                    blocked.getId(),
                                                    otherGuild.getId()),
                                            List.of(ChatMessageType.TEXT, ChatMessageType.IMAGE),
                                            List.of("lut894-blocked"));

                            assertThat(found)
                                    .extracting(GuildChatMessage::getId)
                                    .containsExactlyInAnyOrder(text.getId(), image.getId());
                            status.setRollbackOnly();
                        });
    }

    @Test
    @DisplayName("DM 묶음 번역 조회: 그 대화방의 요청한 ID 중 삭제되지 않은 메시지만")
    void directMessageTranslatableMessages() {
        new TransactionTemplate(chatTransactionManager)
                .executeWithoutResult(
                        status -> {
                            GuildDirectConversation conversation =
                                    conversationRepository.save(
                                            GuildDirectConversation.create(
                                                    894_001L, "lut894-a", "lut894-b"));
                            GuildDirectConversation other =
                                    conversationRepository.save(
                                            GuildDirectConversation.create(
                                                    894_001L, "lut894-a", "lut894-c"));
                            GuildDirectMessage kept =
                                    directMessageRepository.save(
                                            GuildDirectMessage.createTextMessage(
                                                    conversation, "lut894-b", "b", "おはよう"));
                            GuildDirectMessage deleted =
                                    GuildDirectMessage.createTextMessage(
                                            conversation, "lut894-b", "b", "지운 메시지");
                            deleted.delete();
                            deleted = directMessageRepository.save(deleted);
                            GuildDirectMessage otherRoom =
                                    directMessageRepository.save(
                                            GuildDirectMessage.createTextMessage(
                                                    other, "lut894-c", "c", "다른 대화방"));

                            List<GuildDirectMessage> found =
                                    directMessageRepository.findTranslatableMessages(
                                            conversation.getId(),
                                            List.of(
                                                    kept.getId(),
                                                    deleted.getId(),
                                                    otherRoom.getId()));

                            assertThat(found)
                                    .extracting(GuildDirectMessage::getId)
                                    .containsExactly(kept.getId());
                            status.setRollbackOnly();
                        });
    }

    // ---------- 준비 ----------

    private static Mission mission(String title, String description) {
        return Mission.builder()
                .title(title)
                .description(description)
                .status(MissionStatus.OPEN)
                .visibility(MissionVisibility.PUBLIC)
                .type(MissionType.PERSONAL)
                .creatorId("lut894-creator")
                .build();
    }

    private static String sourceLocale(JdbcTemplate jdbc, String table, Long id) {
        return jdbc.queryForObject(
                "SELECT source_locale FROM " + table + " WHERE id = ?", String.class, id);
    }
}
