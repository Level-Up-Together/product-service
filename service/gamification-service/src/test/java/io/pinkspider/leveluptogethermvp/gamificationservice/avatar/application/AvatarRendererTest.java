package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.concat;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.defaultPart;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.gendered;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.layer;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.only;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.unisex;
import static io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarTestParts.url;
import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarRenderLayerResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerTint;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AvatarRenderer — 입은 부위 → 그릴 그림 목록")
class AvatarRendererTest {

    private static final AvatarGender MALE = AvatarGender.MALE;
    private static final AvatarGender FEMALE = AvatarGender.FEMALE;
    private static final AvatarGender UNISEX = AvatarGender.UNISEX;
    private static final AvatarDirection FRONT = AvatarDirection.FRONT;
    private static final AvatarDirection SIDE = AvatarDirection.SIDE;

    @Test
    @DisplayName("그 방향의, 그 성별 또는 공용 그림만 모아 겹치는 순서(뒤 → 앞)로 낸다")
    void collectsAndSorts() {
        AvatarPart body = defaultPart(1, AvatarSlot.BODY, 0, gendered(AvatarLayerPosition.BODY));
        AvatarPart hair =
                defaultPart(
                        2,
                        AvatarSlot.HAIR,
                        0,
                        concat(
                                unisex(AvatarLayerPosition.HAIR_BACK),
                                unisex(AvatarLayerPosition.HAIR_FRONT)));
        AvatarPart top = defaultPart(3, AvatarSlot.TOP, 0, gendered(AvatarLayerPosition.TOP));
        AvatarPart bottom =
                defaultPart(4, AvatarSlot.BOTTOM, 0, unisex(AvatarLayerPosition.BOTTOM));

        // 입은 순서와 상관없이 겹치는 순서로 나온다
        List<AvatarRenderLayerResponse> front =
                AvatarRenderer.render(FEMALE, FRONT, List.of(top, hair, bottom, body));

        assertThat(front)
                .extracting(AvatarRenderLayerResponse::layerPosition)
                .containsExactly(
                        AvatarLayerPosition.HAIR_BACK,
                        AvatarLayerPosition.BODY,
                        AvatarLayerPosition.BOTTOM,
                        AvatarLayerPosition.TOP,
                        AvatarLayerPosition.HAIR_FRONT);
        assertThat(front)
                .extracting(AvatarRenderLayerResponse::zOrder)
                .containsExactly(20, 30, 70, 90, 160);
        assertThat(front)
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .containsExactly(
                        url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_BACK),
                        url(1, FEMALE, FRONT, AvatarLayerPosition.BODY),
                        url(4, UNISEX, FRONT, AvatarLayerPosition.BOTTOM),
                        url(3, FEMALE, FRONT, AvatarLayerPosition.TOP),
                        url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));
        assertThat(front)
                .extracting(AvatarRenderLayerResponse::partId)
                .containsExactly(2L, 1L, 4L, 3L, 2L);
        assertThat(front)
                .extracting(AvatarRenderLayerResponse::slot)
                .containsExactly(
                        AvatarSlot.HAIR,
                        AvatarSlot.BODY,
                        AvatarSlot.BOTTOM,
                        AvatarSlot.TOP,
                        AvatarSlot.HAIR);

        // 옆모습·다른 성별은 그 그림으로
        assertThat(AvatarRenderer.render(MALE, SIDE, List.of(top, hair, bottom, body)))
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .containsExactly(
                        url(2, UNISEX, SIDE, AvatarLayerPosition.HAIR_BACK),
                        url(1, MALE, SIDE, AvatarLayerPosition.BODY),
                        url(4, UNISEX, SIDE, AvatarLayerPosition.BOTTOM),
                        url(3, MALE, SIDE, AvatarLayerPosition.TOP),
                        url(2, UNISEX, SIDE, AvatarLayerPosition.HAIR_FRONT));
    }

    @Test
    @DisplayName("피부색을 입히는 그림은 몸(BODY)뿐이다 — 몸 위에 얹는 그림과 옷에는 tint 가 없다")
    void tint() {
        AvatarPart body =
                defaultPart(
                        1,
                        AvatarSlot.BODY,
                        0,
                        concat(
                                unisex(AvatarLayerPosition.BODY),
                                unisex(AvatarLayerPosition.BODY_DETAIL)));
        AvatarPart top = defaultPart(3, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP));

        List<AvatarRenderLayerResponse> front =
                AvatarRenderer.render(MALE, FRONT, List.of(body, top));

        assertThat(front)
                .extracting(AvatarRenderLayerResponse::layerPosition)
                .containsExactly(
                        AvatarLayerPosition.BODY,
                        AvatarLayerPosition.BODY_DETAIL,
                        AvatarLayerPosition.TOP);
        assertThat(front)
                .extracting(AvatarRenderLayerResponse::tint)
                .containsExactly(AvatarLayerTint.SKIN, null, null);
    }

    @Test
    @DisplayName("같은 부위·같은 자리에 그 성별과 공용이 둘 다 있으면 그 성별 것만 그린다 — 자리마다 따로 본다")
    void genderLayerWinsOverUnisex() {
        // 뒷머리: 녀 + 공용 / 앞머리: 공용만
        AvatarPart hair =
                defaultPart(
                        2,
                        AvatarSlot.HAIR,
                        0,
                        concat(
                                only(FEMALE, AvatarLayerPosition.HAIR_BACK),
                                unisex(AvatarLayerPosition.HAIR_BACK),
                                unisex(AvatarLayerPosition.HAIR_FRONT)));

        assertThat(AvatarRenderer.render(FEMALE, FRONT, List.of(hair)))
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .containsExactly(
                        url(2, FEMALE, FRONT, AvatarLayerPosition.HAIR_BACK),
                        url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));
        // 남은 뒷머리에 자기 그림이 없으니 공용을 그린다
        assertThat(AvatarRenderer.render(MALE, FRONT, List.of(hair)))
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .containsExactly(
                        url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_BACK),
                        url(2, UNISEX, FRONT, AvatarLayerPosition.HAIR_FRONT));
    }

    @Test
    @DisplayName("그 성별의 그림이 다른 방향에만 있으면 이 방향에서는 공용을 그린다")
    void genderLayerInOtherDirectionDoesNotHideUnisex() {
        AvatarPart top =
                defaultPart(
                        3,
                        AvatarSlot.TOP,
                        0,
                        layer(MALE, SIDE, AvatarLayerPosition.TOP),
                        layer(UNISEX, FRONT, AvatarLayerPosition.TOP),
                        layer(UNISEX, SIDE, AvatarLayerPosition.TOP));

        assertThat(AvatarRenderer.render(MALE, FRONT, List.of(top)))
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .containsExactly(url(3, UNISEX, FRONT, AvatarLayerPosition.TOP));
        assertThat(AvatarRenderer.render(MALE, SIDE, List.of(top)))
                .extracting(AvatarRenderLayerResponse::imageUrl)
                .containsExactly(url(3, MALE, SIDE, AvatarLayerPosition.TOP));
    }

    @Test
    @DisplayName("겹치는 순서가 같으면 부위 ID 가 작은 것부터")
    void tieBreakByPartId() {
        AvatarPart later = defaultPart(9, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP));
        AvatarPart earlier = defaultPart(5, AvatarSlot.TOP, 0, unisex(AvatarLayerPosition.TOP));

        assertThat(AvatarRenderer.render(MALE, FRONT, List.of(later, earlier)))
                .extracting(AvatarRenderLayerResponse::partId)
                .containsExactly(5L, 9L);
    }

    @Test
    @DisplayName("그 성별이 입을 그림이 없는 부위·그림이 없는 부위는 아무것도 그리지 않는다")
    void nothingToDraw() {
        AvatarPart femaleOnly =
                defaultPart(3, AvatarSlot.TOP, 0, only(FEMALE, AvatarLayerPosition.TOP));
        AvatarPart empty = defaultPart(4, AvatarSlot.BOTTOM, 0);

        assertThat(AvatarRenderer.render(MALE, FRONT, List.of(femaleOnly, empty))).isEmpty();
        assertThat(AvatarRenderer.render(MALE, FRONT, List.of())).isEmpty();
    }
}
