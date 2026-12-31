package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarCatalogResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarShopService — 아바타 상점 목록(빠진 레벨 보상을 채운 뒤 읽는다)")
class AvatarShopServiceTest {

    @Mock private AvatarCatalogReader reader;
    @Mock private AvatarLevelRewardService levelRewardService;

    @InjectMocks private AvatarShopService service;

    @Test
    @DisplayName("로그인한 사람 — 빠진 레벨 보상을 먼저 채우고 목록을 읽는다")
    void fillsBeforeReading() {
        AvatarCatalogResponse catalog = mock(AvatarCatalogResponse.class);
        when(reader.read("user-1", AvatarSlot.TOP, "ko")).thenReturn(catalog);

        assertThat(service.getCatalog("user-1", AvatarSlot.TOP, "ko")).isSameAs(catalog);

        InOrder order = inOrder(levelRewardService, reader);
        order.verify(levelRewardService).fillOnRead("user-1");
        order.verify(reader).read("user-1", AvatarSlot.TOP, "ko");
    }

    @Test
    @DisplayName("비로그인 — 채우기는 아무것도 하지 않고(요청한 사람 없음) 목록만 읽는다")
    void anonymous() {
        AvatarCatalogResponse catalog = mock(AvatarCatalogResponse.class);
        when(reader.read(null, null, null)).thenReturn(catalog);

        assertThat(service.getCatalog(null, null, null)).isSameAs(catalog);

        InOrder order = inOrder(levelRewardService, reader);
        order.verify(levelRewardService).fillOnRead(null);
        order.verify(reader).read(null, null, null);
    }
}
