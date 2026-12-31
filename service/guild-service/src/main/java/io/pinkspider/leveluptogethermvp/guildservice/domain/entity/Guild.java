package io.pinkspider.leveluptogethermvp.guildservice.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.global.translation.ContentLanguageDetector;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildJoinType;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildVisibility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;
import org.hibernate.annotations.DynamicUpdate;

/**
 * 길드.
 *
 * <p>LUT-962: {@code @DynamicUpdate} — 바뀐 칸만 UPDATE 한다. 이 행은 버전 칸이 없고 여러 경로(길드 미션 완료의 경험치·포인트 적립,
 * 어드민의 추가 정원 저장·활성 토글, 마스터 변경 등)가 따로 고친다. 모든 칸을 다시 쓰면 먼저 읽고 나중에 커밋한 쪽이 그사이 커밋된 다른 칸을 옛 값으로 덮는다 —
 * 경험치 적립이 어드민이 방금 정한 추가 정원을 0 으로 되돌리고, 어드민 저장이 그사이 적립된 경험치를 지운다(오류 없음). app {@code
 * GuildExtraMaxMembersConcurrentWriteIntegrationTest} 가 두 방향을 막는다. {@code UserStats} 와 같은 까닭이다.
 */
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@DynamicUpdate
@Table(name = "guild")
@Comment("길드")
public class Guild extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("길드 ID")
    private Long id;

    @NotNull
    @Size(max = 100)
    @Column(name = "name", nullable = false, length = 100)
    @Comment("길드명")
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    @Comment("길드 설명")
    private String description;

    @Column(name = "source_locale", length = 10)
    @Comment("원문 언어 (LUT-894, 이름+소개의 문자 종류로 판정한 ko·ja·ar, 모르면 NULL)")
    private String sourceLocale;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 20)
    @Comment("공개 여부")
    private GuildVisibility visibility;

    @Enumerated(EnumType.STRING)
    @Column(name = "join_type", nullable = false, length = 20)
    @Comment("가입 유형 (OPEN: 자동 가입, APPROVAL_REQUIRED: 승인 필요)")
    @Builder.Default
    private GuildJoinType joinType = GuildJoinType.OPEN;

    @NotNull
    @Column(name = "master_id", nullable = false)
    @Comment("길드 마스터 ID")
    private String masterId;

    @Column(name = "max_members")
    @Comment("최대 멤버 수 (실제 정원 = 레벨 정원 + 추가 정원)")
    @Builder.Default
    private Integer maxMembers = 10;

    // LUT-962: 크루 하나를 길드 하나에 담으려면 레벨 정원으로는 모자라 어드민이 길드마다 더 얹는다.
    // 값은 changeExtraMaxMembers 로만 바꾼다 — 바꾸는 자리에서 max_members 도 함께 다시 계산해야 한다.
    @Setter(AccessLevel.NONE)
    @Column(name = "extra_max_members", nullable = false)
    @Comment("추가 정원 (어드민 설정, 레벨 정원에 더한다)")
    @Builder.Default
    private Integer extraMaxMembers = 0;

    @Column(name = "image_url")
    @Comment("길드 이미지 URL")
    private String imageUrl;

    @Column(name = "is_active", nullable = false)
    @Comment("활성 여부")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "is_banned", nullable = false)
    @Comment("신고 처리로 차단 여부")
    @Builder.Default
    private Boolean isBanned = false;

    @Column(name = "banned_at")
    @Comment("차단 시각")
    private java.time.LocalDateTime bannedAt;

    @Column(name = "banned_reason", length = 500)
    @Comment("차단 사유")
    private String bannedReason;

    @Column(name = "current_level", nullable = false)
    @Comment("현재 길드 레벨")
    @Builder.Default
    private Integer currentLevel = 1;

    @Column(name = "current_exp", nullable = false)
    @Comment("현재 레벨에서의 경험치")
    @Builder.Default
    private Integer currentExp = 0;

    @Column(name = "total_exp", nullable = false)
    @Comment("총 누적 경험치")
    @Builder.Default
    private Integer totalExp = 0;

    // LUT-483: 길드 랭킹·레벨의 기준값. 길드원 개인의 일간 길드미션 EXP 를 10 단위 사다리
    // (상한 60 = 6점)로 점수화한 합의 누적. 단조 증가만 하며 회수 로직이 없다.
    @Column(name = "total_point", nullable = false)
    @Comment("총 누적 활동 포인트 (랭킹·레벨 기준)")
    @Builder.Default
    private Integer totalPoint = 0;

    @Column(name = "current_point", nullable = false)
    @Comment("현재 레벨에서의 포인트")
    @Builder.Default
    private Integer currentPoint = 0;

    @Column(name = "last_point_at")
    @Comment("마지막 포인트 적립 시각 (랭킹 동점 처리용 — 먼저 도달한 길드 우선)")
    private java.time.LocalDateTime lastPointAt;

    @NotNull
    @Column(name = "category_id", nullable = false)
    @Comment("카테고리 ID (mission_category 참조)")
    private Long categoryId;

    @Column(name = "base_address")
    @Comment("거점 주소")
    private String baseAddress;

    @Column(name = "base_latitude")
    @Comment("거점 위도")
    private Double baseLatitude;

    @Column(name = "base_longitude")
    @Comment("거점 경도")
    private Double baseLongitude;

    @Column(name = "invite_code", unique = true, length = 20)
    @Comment("초대 링크 코드 (추측 불가 랜덤, 길드당 1개·불변, LUT-519)")
    private String inviteCode;

    @Builder.Default
    @OneToMany(mappedBy = "guild")
    private List<GuildMember> members = new ArrayList<>();

    public boolean isPublic() {
        return this.visibility == GuildVisibility.PUBLIC;
    }

    public boolean isPrivate() {
        return this.visibility == GuildVisibility.PRIVATE;
    }

    public boolean isOpenJoin() {
        return this.joinType == GuildJoinType.OPEN;
    }

    public boolean requiresApproval() {
        return this.joinType == GuildJoinType.APPROVAL_REQUIRED;
    }

    /**
     * 초대 링크로 참여할 때 마스터 승인을 거치는가 — 공개 길드이고 승인 가입일 때만.
     *
     * <p>공개 + 자유 가입 길드와 비공개 길드(초대 전용 — 가입 방식 값과 상관없이)는 링크로 바로 가입된다. 초대 링크의 참여·미리보기·발급 응답이 모두 이 판정
     * 하나를 쓴다. 예전에는 승인 가입 길드도 링크로 바로 가입돼, 링크만 있으면 마스터 승인을 건너뛸 수 있었다(LUT-1027).
     */
    public boolean inviteLinkRequiresApproval() {
        return isPublic() && requiresApproval();
    }

    public boolean isMaster(String userId) {
        return this.masterId.equals(userId);
    }

    public void transferMaster(String newMasterId) {
        this.masterId = newMasterId;
    }

    /** 신고 처리로 길드 차단. 후속 멤버/콘텐츠 처리는 운영자 수동. */
    public void banFromReport(String reason) {
        this.isBanned = true;
        this.bannedAt = java.time.LocalDateTime.now();
        this.bannedReason = reason;
    }

    public void deactivate() {
        this.isActive = false;
    }

    /** LUT-483: 포인트 적립 — 단조 증가만 한다 */
    public void addPoint(int point) {
        this.totalPoint += point;
        this.currentPoint += point;
        this.lastPointAt = java.time.LocalDateTime.now();
    }

    /** LUT-860: 완료한 길드 미션 수행을 취소해 그 수행으로 쌓인 포인트를 뺀다. 레벨은 내리지 않는다(재판정은 강등하지 않는다). */
    public void removePoint(int point) {
        this.totalPoint = Math.max(0, this.totalPoint - point);
        this.currentPoint = Math.max(0, this.currentPoint - point);
    }

    public void addExperience(int exp) {
        this.currentExp += exp;
        this.totalExp += exp;
    }

    public void levelUp(int requiredExp) {
        this.currentExp -= requiredExp;
        this.currentLevel++;
    }

    /** 추가 정원 — 값이 비어 있으면(빌더에 null 을 넣은 테스트 객체 등) 0 으로 본다. */
    public int extraMaxMembersOrZero() {
        return this.extraMaxMembers == null ? 0 : this.extraMaxMembers;
    }

    /** 지금 길드 레벨의 레벨 정원 (추가 정원을 뺀 값). */
    public int levelMaxMembers() {
        return maxMembersForLevel(this.currentLevel);
    }

    /**
     * 정원({@code max_members})을 지금 길드 레벨과 추가 정원으로 다시 계산한다. 길드 레벨을 다시 판정한 뒤와 추가 정원을 바꾼 뒤에 부른다 —
     * 가입·초대의 정원 검사는 모두 {@code max_members} 를 읽는다.
     */
    public void recalculateMaxMembers() {
        this.maxMembers = maxMembersFor(this.currentLevel, extraMaxMembersOrZero());
    }

    /** LUT-962: 추가 정원을 바꾸고 정원을 그 자리에서 다시 계산한다. 범위·길드원 수 검사는 부르는 쪽(어드민 서비스)이 한다. */
    public void changeExtraMaxMembers(int extraMaxMembers) {
        this.extraMaxMembers = extraMaxMembers;
        recalculateMaxMembers();
    }

    /** LUT-526: 길드 최대 정원 기본 인원(레벨 1 정원) 상수. 레벨 정원 = BASE_MAX_MEMBERS + (길드 레벨 - 1). */
    public static final int BASE_MAX_MEMBERS = 10;

    /** LUT-526: 레벨 정원 = 기본 인원(10) + (길드 레벨 - 1). 레벨이 1 오를 때마다 +1. 예) 레벨 1 → 10, 레벨 3 → 12. */
    public static int maxMembersForLevel(int level) {
        return BASE_MAX_MEMBERS + (level - 1);
    }

    /** LUT-962: 정원 = 레벨 정원 + 추가 정원. 예) 레벨 3·추가 40 → 52. */
    public static int maxMembersFor(int level, int extraMaxMembers) {
        return maxMembersForLevel(level) + extraMaxMembers;
    }

    /** LUT-894: 저장·수정 때 원문 언어를 다시 판정한다 (이름+소개, 길드 글과 같은 규칙 — LUT-892). */
    @PrePersist
    @PreUpdate
    void detectSourceLocale() {
        this.sourceLocale = ContentLanguageDetector.detect(name, description);
    }
}
