package io.pinkspider.leveluptogethermvp.bffservice.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.TranslationService.BatchItem;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.message.MessageTranslationException;
import io.pinkspider.global.translation.message.MessageTranslationRequester;
import io.pinkspider.global.translation.message.MessageTranslationSource;
import io.pinkspider.global.translation.message.MessageTranslationType;
import io.pinkspider.global.translation.message.TranslatableMessage;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationRequest;
import io.pinkspider.leveluptogethermvp.bffservice.api.dto.MessageTranslationResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@DisplayName("BffMessageTranslationService — 채팅 묶음 번역 (LUT-894)")
class BffMessageTranslationServiceTest {

    private TranslationService translationService;
    private MessageTranslationSource guildChat;
    private MessageTranslationSource towerChat;
    private BffMessageTranslationService service;

    @BeforeEach
    void setUp() {
        translationService = mock(TranslationService.class);
        guildChat = mock(MessageTranslationSource.class);
        when(guildChat.type()).thenReturn(MessageTranslationType.GUILD_CHAT);
        towerChat = mock(MessageTranslationSource.class);
        when(towerChat.type()).thenReturn(MessageTranslationType.TOWER_CHAT);
        service =
                new BffMessageTranslationService(
                        translationService, List.of(guildChat, towerChat), true);
    }

    @Test
    @DisplayName("요청한 ID 순서대로, 없는 메시지는 빼고, 원문 언어를 판정해 읽는 사람 언어로 번역한다")
    @SuppressWarnings("unchecked")
    void translatesInRequestOrder() {
        when(guildChat.load(eq(10L), anyList(), any()))
                .thenReturn(
                        List.of(
                                new TranslatableMessage("457", 457L, "좋아요"),
                                new TranslatableMessage("456", 456L, "おはようございます")));
        TranslationInfo translated = TranslationInfo.translated("Good morning", "ja", "en");
        when(translationService.translateContents(eq(ContentType.GUILD_CHAT), anyList(), eq("en")))
                .thenReturn(Map.of(456L, translated));

        MessageTranslationResponse response =
                service.translate(
                        new MessageTranslationRequest(
                                MessageTranslationType.GUILD_CHAT,
                                10L,
                                List.of("456", " 456", "999", "457"),
                                null),
                        "user-1",
                        "en-US,en;q=0.9");

        assertThat(response.items())
                .extracting(MessageTranslationResponse.Item::id)
                .containsExactly("456", "457");
        assertThat(response.items().get(0).translation()).isSameAs(translated);
        // 번역 결과가 없는 메시지는 "번역 안 됨" + 판정한 원문 언어
        assertThat(response.items().get(1).translation().isTranslated()).isFalse();
        assertThat(response.items().get(1).translation().getSourceLocale()).isEqualTo("ko");

        ArgumentCaptor<List<String>> ids = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<MessageTranslationRequester> requester =
                ArgumentCaptor.forClass(MessageTranslationRequester.class);
        verify(guildChat).load(eq(10L), ids.capture(), requester.capture());
        assertThat(ids.getValue()).containsExactly("456", "999", "457"); // 공백 정리·중복 제거
        assertThat(requester.getValue().userId()).isEqualTo("user-1");

        ArgumentCaptor<List<BatchItem>> items = ArgumentCaptor.forClass(List.class);
        verify(translationService)
                .translateContents(eq(ContentType.GUILD_CHAT), items.capture(), eq("en"));
        assertThat(items.getValue())
                .containsExactlyInAnyOrder(
                        new BatchItem(457L, null, "좋아요", "ko"),
                        new BatchItem(456L, null, "おはようございます", "ja"));
    }

    @Test
    @DisplayName("LUT-895: 기기·브라우저 언어(es-MX)가 있으면 Accept-Language 대신 그 언어(es)로 번역한다")
    void contentLanguageHeaderWins() {
        when(guildChat.load(eq(10L), anyList(), any()))
                .thenReturn(List.of(new TranslatableMessage("456", 456L, "오늘도 같이 달려요")));
        TranslationInfo translated =
                TranslationInfo.translated("¡Corramos juntos hoy también!", "ko", "es");
        when(translationService.translateContents(eq(ContentType.GUILD_CHAT), anyList(), eq("es")))
                .thenReturn(Map.of(456L, translated));

        ContentLocaleContextHolder.setFromHeader("es-MX");
        MessageTranslationResponse response;
        try {
            response =
                    service.translate(
                            new MessageTranslationRequest(
                                    MessageTranslationType.GUILD_CHAT, 10L, List.of("456"), null),
                            "user-1",
                            "en");
        } finally {
            ContentLocaleContextHolder.reset();
        }

        assertThat(response.items().get(0).translation()).isSameAs(translated);
        assertThat(response.items().get(0).translation().getTargetLocale()).isEqualTo("es");
    }

    @Test
    @DisplayName("탑 방문객은 visitor_key 로 요청자를 넘긴다 — 볼 메시지가 없으면 번역 서비스를 부르지 않는다")
    void visitorWithNoMessages() {
        when(towerChat.load(eq(3L), anyList(), any())).thenReturn(List.of());

        MessageTranslationResponse response =
                service.translate(
                        new MessageTranslationRequest(
                                MessageTranslationType.TOWER_CHAT, 3L, List.of("m-1"), "vk-1"),
                        null,
                        null);

        assertThat(response.items()).isEmpty();
        ArgumentCaptor<MessageTranslationRequester> requester =
                ArgumentCaptor.forClass(MessageTranslationRequester.class);
        verify(towerChat).load(eq(3L), anyList(), requester.capture());
        assertThat(requester.getValue().visitorKey()).isEqualTo("vk-1");
        assertThat(requester.getValue().userId()).isNull();
        verify(translationService, never()).translateContents(any(), anyList(), anyString());
    }

    @Test
    @DisplayName("공급자의 거절(401·403)은 그대로 전한다")
    void propagatesSourceRejection() {
        when(guildChat.load(eq(10L), anyList(), any()))
                .thenThrow(MessageTranslationException.forbidden());

        assertThatThrownBy(
                        () ->
                                service.translate(
                                        new MessageTranslationRequest(
                                                MessageTranslationType.GUILD_CHAT,
                                                10L,
                                                List.of("1"),
                                                null),
                                        "stranger",
                                        "ko"))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_FORBIDDEN);
    }

    @Test
    @DisplayName("공급자가 없는 종류는 400 (모든 종류는 chat·tower 서비스가 등록한다)")
    void unknownSource() {
        assertThatThrownBy(
                        () ->
                                service.translate(
                                        new MessageTranslationRequest(
                                                MessageTranslationType.DM, 1L, List.of("1"), null),
                                        "user-1",
                                        "ko"))
                .isInstanceOf(MessageTranslationException.class)
                .extracting("code")
                .isEqualTo(MessageTranslationException.CODE_INVALID_REQUEST);
    }

    @Test
    @DisplayName("운영 스위치가 꺼져 있으면 권한·메시지는 확인하되 Google 을 부르지 않고 모두 원문(원문 언어만)")
    void disabledSwitch() {
        BffMessageTranslationService disabled =
                new BffMessageTranslationService(translationService, List.of(guildChat), false);
        when(guildChat.load(eq(10L), anyList(), any()))
                .thenReturn(List.of(new TranslatableMessage("456", 456L, "おはようございます")));

        MessageTranslationResponse response =
                disabled.translate(
                        new MessageTranslationRequest(
                                MessageTranslationType.GUILD_CHAT, 10L, List.of("456"), null),
                        "user-1",
                        "ko");

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).translation().isTranslated()).isFalse();
        assertThat(response.items().get(0).translation().getSourceLocale()).isEqualTo("ja");
        verify(guildChat).load(eq(10L), anyList(), any());
        verify(translationService, never()).translateContents(any(), anyList(), anyString());
    }
}
