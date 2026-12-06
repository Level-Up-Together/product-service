package io.pinkspider.leveluptogethermvp.towerservice.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Comment;

/**
 * LUT-693: 탑 NPC(층 주민). 층마다 어드민이 등록하고(층당 최대 3명, 다른 층에 같은 캐릭터를 쓰려면 그 층에 다시 등록), 걸어 다니지 않고 등록한 자리에
 * 머문다. 점유자({@link TowerOccupant})가 아니므로 인원 표시·인스턴스 배정·지표에 들어가지 않는다. 비공개 NPC 는 탑에 나타나지 않는다(검수용).
 * LUT-879: 산책({@link #walk})을 켠 NPC 는 등록한 자리(집 위치) 주변을 걷는다 — 위치는 웹이 정하고 서버는 설정과 걷는 그림({@link
 * #walkMotion})만 전달한다.
 */
@Entity
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(name = "tower_npc", indexes = @Index(name = "idx_tower_npc_floor", columnList = "floor_id"))
@Comment("레벨업 탑 NPC")
public class TowerNpc extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "floor_id", nullable = false)
    private Long floorId;

    @Column(name = "name", nullable = false, length = 30)
    private String name;

    @Column(name = "name_en", nullable = false, length = 30)
    private String nameEn;

    @Column(name = "name_ja", nullable = false, length = 30)
    private String nameJa;

    @Column(name = "name_zh", length = 30)
    private String nameZh;

    @Column(name = "name_ar", nullable = false, length = 30)
    private String nameAr;

    @Column(name = "profile_image_url", nullable = false, length = 500)
    private String profileImageUrl;

    @Column(name = "status_text", length = 30)
    private String statusText;

    @Column(name = "status_text_en", length = 30)
    private String statusTextEn;

    @Column(name = "status_text_ja", length = 30)
    private String statusTextJa;

    @Column(name = "status_text_zh", length = 30)
    private String statusTextZh;

    @Column(name = "status_text_ar", length = 30)
    private String statusTextAr;

    @Column(name = "seat_x", nullable = false)
    private Integer seatX;

    @Column(name = "seat_y", nullable = false)
    private Integer seatY;

    @Column(name = "is_public", nullable = false)
    @Builder.Default
    private Boolean isPublic = false;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private Integer sortOrder = 0;

    /** LUT-732: 자동 말풍선 — 켜면 n초마다 대사를 순서대로 머리 위에 띄운다(기본 꺼짐) */
    @Column(name = "auto_bubble", nullable = false)
    @Builder.Default
    private Boolean autoBubble = false;

    /** LUT-732: 자동 말풍선 대사 간격(초, 5~60) */
    @Column(name = "bubble_interval_seconds", nullable = false)
    @Builder.Default
    private Integer bubbleIntervalSeconds = DEFAULT_BUBBLE_INTERVAL_SECONDS;

    /** LUT-733: NPC 창 이미지·이동 링크 (없으면 null) */
    @Embedded private TowerNpcCard card;

    /** LUT-864: 움직이는 그림(스프라이트 시트) — 없으면 null(원형 썸네일). LUT-879 부터는 서 있을 때(idle)의 그림 */
    @Embedded private TowerNpcMotion motion;

    /** LUT-879: 걷는 동안의 그림 — {@link #motion} 과 같은 모양, 없으면 null(웹은 서 있는 그림으로 걷는다) */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(
                name = "sheetUrl",
                column = @Column(name = "walk_motion_sheet_url", length = 500)),
        @AttributeOverride(name = "frames", column = @Column(name = "walk_motion_frames")),
        @AttributeOverride(name = "footX", column = @Column(name = "walk_motion_foot_x")),
        @AttributeOverride(name = "footY", column = @Column(name = "walk_motion_foot_y")),
        @AttributeOverride(name = "contentTop", column = @Column(name = "walk_motion_content_top")),
        @AttributeOverride(name = "height", column = @Column(name = "walk_motion_height")),
        @AttributeOverride(name = "flip", column = @Column(name = "walk_motion_flip")),
        @AttributeOverride(
                name = "playMode",
                column = @Column(name = "walk_motion_play_mode", length = 12)),
        @AttributeOverride(
                name = "intervalSeconds",
                column = @Column(name = "walk_motion_interval_seconds"))
    })
    private TowerNpcMotion walkMotion;

    /** LUT-879: 산책 설정 — 늘 값이 있다(기본 꺼짐) */
    @Embedded @Builder.Default private TowerNpcWalk walk = TowerNpcWalk.disabled();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "tower_npc_line", joinColumns = @JoinColumn(name = "npc_id"))
    @OrderColumn(name = "line_order")
    @Builder.Default
    private List<TowerNpcLine> lines = new ArrayList<>();

    /** LUT-882: 구독자 전용 — 대사는 구독자만 받고, 나머지(비로그인·방문객 포함)는 대체 대사를 받는다(기본 꺼짐) */
    @Column(name = "subscriber_only", nullable = false)
    @Builder.Default
    private Boolean subscriberOnly = false;

    /** LUT-882: 구독자가 아닌 사람에게 보여 줄 대체 대사 — 비어 있으면 서버 기본 문장({@link #DEFAULT_LOCKED_LINE}) */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "tower_npc_locked_line", joinColumns = @JoinColumn(name = "npc_id"))
    @OrderColumn(name = "line_order")
    @Builder.Default
    private List<TowerNpcLine> lockedLines = new ArrayList<>();

    public static final int DEFAULT_BUBBLE_INTERVAL_SECONDS = 10;

    /** LUT-882: 대체 대사를 비워 둔 구독자 전용 NPC 가 쓰는 문장(4개 언어 같은 값) */
    public static final String DEFAULT_LOCKED_LINE = "✧ ･ﾟ ♪ … ✧";

    public boolean isAutoBubble() {
        return Boolean.TRUE.equals(autoBubble);
    }

    /** LUT-732: 자동 말풍선 설정 — 넘긴 값만 바꾼다(null = 그대로, 구 어드민 패스스루 호환) */
    public void updateAutoBubble(Boolean enabled, Integer intervalSeconds) {
        if (enabled != null) {
            this.autoBubble = enabled;
        }
        if (intervalSeconds != null) {
            this.bubbleIntervalSeconds = intervalSeconds;
        }
    }

    public boolean isSubscriberOnly() {
        return Boolean.TRUE.equals(subscriberOnly);
    }

    /** LUT-882: 구독자 전용 설정 — 넘긴 값만 바꾼다(null = 그대로, 구 어드민 패스스루 호환). 대체 대사는 목록을 통째로 바꾸고 빈 목록이면 비운다. */
    public void updateSubscriberOnly(Boolean subscriberOnly, List<TowerNpcLine> lockedLines) {
        if (subscriberOnly != null) {
            this.subscriberOnly = subscriberOnly;
        }
        if (lockedLines != null) {
            this.lockedLines.clear();
            this.lockedLines.addAll(lockedLines);
        }
    }

    /** LUT-882: 구독자가 아닌 사람에게 내릴 대사 — 등록한 대체 대사, 없으면 기본 문장 한 줄 */
    public List<TowerNpcLine> lockedLinesOrDefault() {
        if (lockedLines != null && !lockedLines.isEmpty()) {
            return lockedLines;
        }
        return List.of(
                new TowerNpcLine(
                        DEFAULT_LOCKED_LINE,
                        DEFAULT_LOCKED_LINE,
                        DEFAULT_LOCKED_LINE,
                        DEFAULT_LOCKED_LINE));
    }

    /** LUT-733: 창 이미지·링크를 통째로 바꾼다(null = 지움) */
    public void updateCard(TowerNpcCard card) {
        this.card = card;
    }

    /** LUT-864: 움직이는 그림을 통째로 바꾼다(null = 지움) */
    public void updateMotion(TowerNpcMotion motion) {
        this.motion = motion;
    }

    /** LUT-879: 걷는 동안의 그림을 통째로 바꾼다(null = 지움) */
    public void updateWalkMotion(TowerNpcMotion walkMotion) {
        this.walkMotion = walkMotion;
    }

    /** LUT-879: 산책 설정을 통째로 바꾼다(null = 꺼짐 + 기본값) */
    public void updateWalk(TowerNpcWalk walk) {
        this.walk = walk != null ? walk : TowerNpcWalk.disabled();
    }

    /** LUT-879: 산책을 켠 NPC 인가 */
    public boolean isWalkEnabled() {
        return walk != null && walk.isEnabled();
    }

    public boolean isPublicNpc() {
        return Boolean.TRUE.equals(isPublic);
    }

    /** 수정 — 층은 바꾸지 않는다(다른 층에 쓰려면 그 층에 다시 등록) */
    public void update(TowerNpc source) {
        this.name = source.name;
        this.nameEn = source.nameEn;
        this.nameJa = source.nameJa;
        this.nameZh = source.nameZh;
        this.nameAr = source.nameAr;
        this.profileImageUrl = source.profileImageUrl;
        this.statusText = source.statusText;
        this.statusTextEn = source.statusTextEn;
        this.statusTextJa = source.statusTextJa;
        this.statusTextZh = source.statusTextZh;
        this.statusTextAr = source.statusTextAr;
        this.seatX = source.seatX;
        this.seatY = source.seatY;
        this.isPublic = source.isPublic;
        this.sortOrder = source.sortOrder;
        this.lines.clear();
        this.lines.addAll(source.lines);
    }
}
