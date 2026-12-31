package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarDirection;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarGender;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarLayerPosition;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Comment;

/**
 * 아바타 아이템(부위) — 몸이 있는 "내 아바타" 캐릭터의 한 부위. 프로필 꾸미기 아이템({@code shop_item})과 섞지 않는 별도 표다.
 *
 * <p>값을 바꾸는 길은 아래 메서드뿐이다(setter 없음). 얻는 방법과 가격·레벨의 관계는 {@link #changeAcquire} 가 맞춘다 — 그 방법에 쓰이지 않는
 * 값은 NULL 로 저장한다.
 */
@Entity
@Getter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "avatar_part",
        indexes = @Index(name = "idx_avatar_part_slot_status", columnList = "slot, sale_status"))
@Comment("아바타 아이템(부위)")
public class AvatarPart extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("아바타 아이템 ID")
    private Long id;

    /** 등록한 뒤에는 바꿀 수 없다 */
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "slot", nullable = false, length = 20, updatable = false)
    @Comment("부위")
    private AvatarSlot slot;

    @NotNull
    @Column(name = "name", nullable = false, length = 50)
    @Comment("이름")
    private String name;

    @Column(name = "name_en", length = 50)
    @Comment("이름 (영어)")
    private String nameEn;

    @Column(name = "name_ar", length = 50)
    @Comment("이름 (아랍어)")
    private String nameAr;

    @Column(name = "name_ja", length = 50)
    @Comment("이름 (일본어)")
    private String nameJa;

    @Column(name = "name_zh", length = 50)
    @Comment("이름 (중국어(간체))")
    private String nameZh;

    @Column(name = "description", length = 2000)
    @Comment("설명")
    private String description;

    @Column(name = "description_en", length = 2000)
    @Comment("설명 (영어)")
    private String descriptionEn;

    @Column(name = "description_ar", length = 2000)
    @Comment("설명 (아랍어)")
    private String descriptionAr;

    @Column(name = "description_ja", length = 2000)
    @Comment("설명 (일본어)")
    private String descriptionJa;

    @Column(name = "description_zh", length = 2000)
    @Comment("설명 (중국어(간체))")
    private String descriptionZh;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "acquire_type", nullable = false, length = 20)
    @Comment("얻는 방법 (DEFAULT|LEVEL|PURCHASE)")
    private AvatarAcquireType acquireType;

    @Column(name = "price")
    @Comment("다이아 가격 (PURCHASE 일 때만)")
    private Integer price;

    @Column(name = "required_level")
    @Comment("이 레벨부터 살 수 있다 (PURCHASE 일 때만, NULL = 제한 없음)")
    private Integer requiredLevel;

    @Column(name = "acquire_level")
    @Comment("이 레벨이 되면 받는다 (LEVEL 일 때만)")
    private Integer acquireLevel;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "sale_status", nullable = false, length = 20)
    @Comment("판매 상태 (DRAFT|ON_SALE|ENDED)")
    @Builder.Default
    private AvatarSaleStatus saleStatus = AvatarSaleStatus.DRAFT;

    @NotNull
    @Column(name = "sort_order", nullable = false)
    @Comment("정렬 순서 (부위 안에서)")
    @Builder.Default
    private Integer sortOrder = 0;

    /** 목록에서 여러 아이템의 그림을 한 번에 읽는다(아이템마다 조회하지 않게) */
    @OneToMany(mappedBy = "part", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    @Builder.Default
    private List<AvatarPartLayer> layers = new ArrayList<>();

    /** 이름·설명 5개 언어 */
    public void changeTexts(AvatarPartTexts texts) {
        this.name = texts.name();
        this.nameEn = texts.nameEn();
        this.nameAr = texts.nameAr();
        this.nameJa = texts.nameJa();
        this.nameZh = texts.nameZh();
        this.description = texts.description();
        this.descriptionEn = texts.descriptionEn();
        this.descriptionAr = texts.descriptionAr();
        this.descriptionJa = texts.descriptionJa();
        this.descriptionZh = texts.descriptionZh();
    }

    /**
     * 얻는 방법과 그 값. 그 방법에 쓰이지 않는 값은 버린다 — 다이아 구매가 아니면 가격·구매 가능 레벨이 NULL, 레벨 획득이 아니면 획득 레벨이 NULL 이다.
     */
    public void changeAcquire(
            AvatarAcquireType acquireType,
            Integer price,
            Integer requiredLevel,
            Integer acquireLevel) {
        this.acquireType = acquireType;
        boolean purchase = acquireType == AvatarAcquireType.PURCHASE;
        this.price = purchase ? price : null;
        this.requiredLevel = purchase ? requiredLevel : null;
        this.acquireLevel = acquireType == AvatarAcquireType.LEVEL ? acquireLevel : null;
    }

    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public void changeSaleStatus(AvatarSaleStatus saleStatus) {
        this.saleStatus = saleStatus;
    }

    /**
     * 그림 목록을 보낸 것으로 통째로 바꾼다. 같은 (성별, 방향, 자리)의 그림이 이미 있으면 그 행의 주소만 바꾸고, 목록에 없는 행은 지우고, 새 것은 더한다.
     *
     * <p>지우고 다시 넣지 않는 까닭: Hibernate 는 flush 때 INSERT 를 DELETE 보다 먼저 보낸다. 같은 (성별, 방향, 자리)를 지우고 새로
     * 넣으면 유니크 제약({@code uk_avatar_part_layer})에 걸린다.
     *
     * @param specs 서로 (성별, 방향, 자리)가 겹치지 않는 목록(호출하는 쪽이 검사한다)
     */
    public void replaceLayers(List<AvatarPartLayerSpec> specs) {
        layers.removeIf(
                layer ->
                        specs.stream()
                                .noneMatch(
                                        spec ->
                                                layer.hasKey(
                                                        spec.gender(),
                                                        spec.direction(),
                                                        spec.layerPosition())));
        for (AvatarPartLayerSpec spec : specs) {
            AvatarPartLayer existing = findLayer(spec);
            if (existing != null) {
                existing.changeImageUrl(spec.imageUrl());
            } else {
                layers.add(
                        new AvatarPartLayer(
                                this,
                                spec.gender(),
                                spec.direction(),
                                spec.layerPosition(),
                                spec.imageUrl()));
            }
        }
    }

    private AvatarPartLayer findLayer(AvatarPartLayerSpec spec) {
        for (AvatarPartLayer layer : layers) {
            if (layer.hasKey(spec.gender(), spec.direction(), spec.layerPosition())) {
                return layer;
            }
        }
        return null;
    }

    /** 이 아이템이 쓰는 그림 주소 전부 */
    public List<String> layerImageUrls() {
        return layers.stream().map(AvatarPartLayer::getImageUrl).toList();
    }

    /** 이름·설명 5개 언어 묶음 (한국어가 대표 값) */
    public record AvatarPartTexts(
            String name,
            String nameEn,
            String nameAr,
            String nameJa,
            String nameZh,
            String description,
            String descriptionEn,
            String descriptionAr,
            String descriptionJa,
            String descriptionZh) {}

    /** 그림 한 장의 값 — (성별, 방향, 자리)가 한 아이템 안에서 유일하다 */
    public record AvatarPartLayerSpec(
            AvatarGender gender,
            AvatarDirection direction,
            AvatarLayerPosition layerPosition,
            String imageUrl) {}
}
