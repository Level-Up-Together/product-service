package io.pinkspider.leveluptogethermvp.feedservice.domain.entity;

import io.pinkspider.global.domain.auditentity.LocalDateTimeBaseEntity;
import io.pinkspider.global.translation.ContentLanguageDetector;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Comment;

@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Table(
        name = "feed_comment",
        indexes = {
            @Index(name = "idx_comment_feed", columnList = "feed_id"),
            @Index(name = "idx_comment_user", columnList = "user_id"),
            @Index(name = "idx_comment_created", columnList = "created_at DESC"),
            @Index(name = "idx_feed_comment_parent", columnList = "parent_id")
        })
@Comment("피드 댓글")
public class FeedComment extends LocalDateTimeBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    @Comment("ID")
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "feed_id", nullable = false)
    @Comment("피드")
    private ActivityFeed feed;

    @NotNull
    @Column(name = "user_id", nullable = false)
    @Comment("사용자 ID")
    private String userId;

    @Column(name = "user_nickname", length = 50)
    @Comment("사용자 닉네임")
    private String userNickname;

    @Column(name = "user_profile_image_url", length = 500)
    @Comment("사용자 프로필 이미지 URL")
    private String userProfileImageUrl;

    @Column(name = "user_country_code", length = 2)
    @Comment("작성자 공개 국가 스냅샷 (LUT-904, 국기 표시를 켠 경우에만 ISO alpha-2, 아니면 NULL)")
    private String userCountryCode;

    @Column(name = "user_level")
    @Comment("사용자 레벨")
    private Integer userLevel;

    @NotNull
    @Column(name = "content", nullable = false, length = 500)
    @Comment("댓글 내용")
    private String content;

    @Column(name = "source_locale", length = 10)
    @Comment("원문 언어 (LUT-892, 댓글 내용의 문자 종류로 판정한 ko·ja·ar, 모르면 NULL)")
    private String sourceLocale;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    @Comment("상위 댓글 (NULL이면 최상위 댓글, 1-depth 제한)")
    private FeedComment parent;

    @Column(name = "is_edited", nullable = false)
    @Comment("수정 여부")
    @Builder.Default
    private Boolean isEdited = false;

    @Column(name = "is_deleted")
    @Comment("삭제 여부")
    @Builder.Default
    private Boolean isDeleted = false;

    @Column(name = "deleted_at")
    @Comment("삭제 시간")
    private LocalDateTime deletedAt;

    public boolean isReply() {
        return this.parent != null;
    }

    public boolean isAuthor(String userId) {
        return this.userId.equals(userId);
    }

    public void update(String content) {
        this.content = content;
        this.isEdited = true;
    }

    public void delete() {
        this.isDeleted = true;
        this.deletedAt = LocalDateTime.now();
        this.content = "[삭제된 댓글입니다]";
    }

    /** LUT-892: 저장·수정 때 원문 언어를 다시 판정한다. 삭제된 댓글은 내용이 안내 문구로 바뀌므로 다시 판정하지 않는다(번역도 하지 않는다). */
    @PrePersist
    @PreUpdate
    void detectSourceLocale() {
        if (Boolean.TRUE.equals(isDeleted)) {
            return;
        }
        this.sourceLocale = ContentLanguageDetector.detect(content);
    }
}
