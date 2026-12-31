package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartLayerSpec;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AvatarPart 엔티티")
class AvatarPartTest {

    private static AvatarPartLayerSpec spec(
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition position,
            String url) {
        return new AvatarPartLayerSpec(gender, direction, position, url);
    }

    @Test
    @DisplayName("만들면 준비 중·정렬 순서 0·그림 없음으로 시작한다")
    void defaults() {
        AvatarPart part = AvatarPart.builder().slot(AvatarSlot.HAIR).build();

        assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        assertThat(part.getSortOrder()).isZero();
        assertThat(part.getLayers()).isEmpty();
        assertThat(part.layerImageUrls()).isEmpty();
    }

    @Test
    @DisplayName("얻는 방법에 쓰이지 않는 값은 버린다 — 다이아 구매가 아니면 가격·구매 레벨, 레벨 획득이 아니면 획득 레벨")
    void changeAcquireDropsUnusedValues() {
        AvatarPart part = AvatarPart.builder().slot(AvatarSlot.TOP).build();

        part.changeAcquire(AvatarAcquireType.PURCHASE, 30, 5, 7);
        assertThat(part.getAcquireType()).isEqualTo(AvatarAcquireType.PURCHASE);
        assertThat(part.getPrice()).isEqualTo(30);
        assertThat(part.getRequiredLevel()).isEqualTo(5);
        assertThat(part.getAcquireLevel()).isNull();

        part.changeAcquire(AvatarAcquireType.LEVEL, 30, 5, 7);
        assertThat(part.getPrice()).isNull();
        assertThat(part.getRequiredLevel()).isNull();
        assertThat(part.getAcquireLevel()).isEqualTo(7);

        part.changeAcquire(AvatarAcquireType.DEFAULT, 30, 5, 7);
        assertThat(part.getPrice()).isNull();
        assertThat(part.getRequiredLevel()).isNull();
        assertThat(part.getAcquireLevel()).isNull();
    }

    @Test
    @DisplayName("이름·설명·정렬 순서·판매 상태를 바꾼다")
    void changeValues() {
        AvatarPart part = AvatarPart.builder().slot(AvatarSlot.HAT).build();

        part.changeTexts(
                new AvatarPartTexts(
                        "밀짚모자",
                        "Straw hat",
                        "قبعة",
                        "麦わら帽子",
                        "草帽",
                        "설명",
                        "desc",
                        "وصف",
                        "説明",
                        "说明"));
        part.changeSortOrder(3);
        part.changeSaleStatus(AvatarSaleStatus.ON_SALE);

        assertThat(part.getName()).isEqualTo("밀짚모자");
        assertThat(part.getNameEn()).isEqualTo("Straw hat");
        assertThat(part.getNameAr()).isEqualTo("قبعة");
        assertThat(part.getNameJa()).isEqualTo("麦わら帽子");
        assertThat(part.getNameZh()).isEqualTo("草帽");
        assertThat(part.getDescription()).isEqualTo("설명");
        assertThat(part.getDescriptionEn()).isEqualTo("desc");
        assertThat(part.getDescriptionAr()).isEqualTo("وصف");
        assertThat(part.getDescriptionJa()).isEqualTo("説明");
        assertThat(part.getDescriptionZh()).isEqualTo("说明");
        assertThat(part.getSortOrder()).isEqualTo(3);
        assertThat(part.getSaleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
    }

    @Test
    @DisplayName("그림 목록 바꾸기 — 같은 (성별, 방향, 자리)는 그 행의 주소만 바꾸고, 빠진 행은 지우고, 새 것은 더한다")
    void replaceLayersMergesByKey() {
        AvatarPart part = AvatarPart.builder().slot(AvatarSlot.HAIR).build();
        part.replaceLayers(
                List.of(
                        spec(
                                AvatarGender.MALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.HAIR_FRONT,
                                "a.png"),
                        spec(
                                AvatarGender.MALE,
                                AvatarDirection.SIDE,
                                AvatarLayerPosition.HAIR_FRONT,
                                "b.png")));
        AvatarPartLayer kept = part.getLayers().get(0);
        AvatarPartLayer removed = part.getLayers().get(1);
        TestReflectionUtils.setId(kept, 11L);
        TestReflectionUtils.setId(removed, 12L);

        part.replaceLayers(
                List.of(
                        spec(
                                AvatarGender.MALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.HAIR_FRONT,
                                "a2.png"),
                        spec(
                                AvatarGender.FEMALE,
                                AvatarDirection.FRONT,
                                AvatarLayerPosition.HAIR_BACK,
                                "c.png")));

        assertThat(part.getLayers()).hasSize(2).contains(kept).doesNotContain(removed);
        // 같은 행(ID 그대로)의 주소만 바뀐다 — 지우고 다시 넣으면 유니크 제약에 걸린다
        assertThat(kept.getId()).isEqualTo(11L);
        assertThat(kept.getImageUrl()).isEqualTo("a2.png");
        AvatarPartLayer added = part.getLayers().get(1);
        assertThat(added.getId()).isNull();
        assertThat(added.getPart()).isSameAs(part);
        assertThat(added.getGender()).isEqualTo(AvatarGender.FEMALE);
        assertThat(added.getDirection()).isEqualTo(AvatarDirection.FRONT);
        assertThat(added.getLayerPosition()).isEqualTo(AvatarLayerPosition.HAIR_BACK);
        assertThat(part.layerImageUrls()).containsExactly("a2.png", "c.png");

        part.replaceLayers(List.of());
        assertThat(part.getLayers()).isEmpty();
    }
}
