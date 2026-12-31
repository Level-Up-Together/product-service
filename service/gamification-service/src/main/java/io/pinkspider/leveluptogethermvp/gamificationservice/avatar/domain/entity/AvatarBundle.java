package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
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
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * 아바타 묶음(한 벌) — 부위 여러 개를 한 번에 사는 상품. 이름·설명은 5개 언어(한국어가 대표 값), 가격은 묶음 가격(다이아)이다. 유저가 낼 값은 여기서 이미 가진
 * 부위의 낱개 가격을 뺀 값(0 이상)이다.
 *
 * <p>값을 바꾸는 길은 아래 메서드뿐이다(setter 없음). 판매 상태는 늘 준비 중으로 시작한다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "avatar_bundle",
        indexes = @Index(name = "idx_avatar_bundle_status", columnList = "sale_status, sort_order"))
@Comment("아바타 묶음(한 벌)")
public class AvatarBundle extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("묶음 ID")
    private Long id;

    @NotNull
    @Column(name = "name", nullable = false, length = 50)
    @Comment("이름 (한국어 — 대표 값)")
    private String name;

    @Column(name = "name_en", length = 50)
    private String nameEn;

    @Column(name = "name_ar", length = 50)
    private String nameAr;

    @Column(name = "name_ja", length = 50)
    private String nameJa;

    @Column(name = "name_zh", length = 50)
    private String nameZh;

    @Column(name = "description", length = 2000)
    @Comment("설명 (한국어 — 대표 값)")
    private String description;

    @Column(name = "description_en", length = 2000)
    private String descriptionEn;

    @Column(name = "description_ar", length = 2000)
    private String descriptionAr;

    @Column(name = "description_ja", length = 2000)
    private String descriptionJa;

    @Column(name = "description_zh", length = 2000)
    private String descriptionZh;

    @NotNull
    @Column(name = "price", nullable = false)
    @Comment("묶음 가격(다이아)")
    private Integer price;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "sale_status", nullable = false, length = 20)
    @Comment("판매 상태 (DRAFT|ON_SALE|ENDED)")
    private AvatarSaleStatus saleStatus;

    @NotNull
    @Column(name = "sort_order", nullable = false)
    @Comment("정렬 순서")
    private Integer sortOrder;

    @OneToMany(mappedBy = "bundle", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AvatarBundlePart> parts = new ArrayList<>();

    /** 준비 중인 새 묶음 */
    public static AvatarBundle draft(AvatarPartTexts texts, int price, int sortOrder) {
        AvatarBundle bundle = new AvatarBundle();
        bundle.saleStatus = AvatarSaleStatus.DRAFT;
        bundle.change(texts, price, sortOrder);
        return bundle;
    }

    /** 이름·설명·가격·정렬 순서를 바꾼다 */
    public void change(AvatarPartTexts texts, int price, int sortOrder) {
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
        this.price = price;
        this.sortOrder = sortOrder;
    }

    public void changeSaleStatus(AvatarSaleStatus saleStatus) {
        this.saleStatus = saleStatus;
    }

    /**
     * 든 부위를 보낸 목록으로 통째로 바꾼다 — 지우고 다시 넣지 않는다: 그대로인 부위의 행은 두고, 빠진 부위의 행만 지우고, 새 부위만 넣는다. Hibernate 는
     * flush 때 INSERT 를 DELETE 보다 먼저 보내서, 같은 부위를 지우고 새로 넣으면 유니크 제약({@code uk_avatar_bundle_part})에
     * 걸린다.
     *
     * @param partIds 서로 겹치지 않는 부위 ID(호출하는 쪽이 검사한다)
     */
    public void replaceParts(Collection<Long> partIds) {
        Set<Long> wanted = new LinkedHashSet<>(partIds);
        parts.removeIf(part -> !wanted.contains(part.getPartId()));
        Set<Long> present = new LinkedHashSet<>(partIds());
        for (Long partId : wanted) {
            if (!present.contains(partId)) {
                parts.add(new AvatarBundlePart(this, partId));
            }
        }
    }

    /** 든 부위의 ID */
    public List<Long> partIds() {
        return parts.stream().map(AvatarBundlePart::getPartId).toList();
    }
}
