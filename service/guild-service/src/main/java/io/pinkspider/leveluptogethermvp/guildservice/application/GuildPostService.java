package io.pinkspider.leveluptogethermvp.guildservice.application;

import io.pinkspider.global.country.PublicCountryCodes;
import io.pinkspider.global.enums.ReportTargetType;
import io.pinkspider.global.event.GuildBulletinCreatedEvent;
import io.pinkspider.global.facade.UserQueryFacade;
import io.pinkspider.global.translation.ContentLocaleContextHolder;
import io.pinkspider.global.translation.TranslationService;
import io.pinkspider.global.translation.dto.TranslationInfo;
import io.pinkspider.global.translation.enums.ContentType;
import io.pinkspider.global.translation.event.TranslationInvalidatedEvent;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostCommentCreateRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostCommentResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostCommentUpdateRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostCreateRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostListResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostResponse;
import io.pinkspider.leveluptogethermvp.guildservice.domain.dto.GuildPostUpdateRequest;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.Guild;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildMember;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPost;
import io.pinkspider.leveluptogethermvp.guildservice.domain.entity.GuildPostComment;
import io.pinkspider.leveluptogethermvp.guildservice.domain.enums.GuildPostType;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildMemberRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostCommentRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildPostRepository;
import io.pinkspider.leveluptogethermvp.guildservice.infrastructure.GuildRepository;
import io.pinkspider.leveluptogethermvp.supportservice.report.application.ReportService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(transactionManager = "guildTransactionManager", readOnly = true)
public class GuildPostService {

    private final GuildRepository guildRepository;
    private final GuildMemberRepository guildMemberRepository;
    private final GuildPostRepository guildPostRepository;
    private final GuildPostCommentRepository guildPostCommentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ReportService reportService;
    private final TranslationService translationService;
    private final UserQueryFacade userQueryFacade;

    /** 게시글 작성 - 공지글(NOTICE)은 길드 마스터 또는 부길드마스터만 작성 가능 - 일반글(NORMAL)은 모든 길드원 작성 가능 */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildPostResponse createPost(
            Long guildId, String userId, String userNickname, GuildPostCreateRequest request) {
        Guild guild = findActiveGuild(guildId);
        GuildMember member = validateMembership(guildId, userId);

        // 공지글은 마스터 또는 부길드마스터만 작성 가능
        if (request.getPostType() == GuildPostType.NOTICE && !member.isMasterOrSubMaster()) {
            throw new IllegalStateException("공지글은 길드 마스터 또는 부길드마스터만 작성할 수 있습니다.");
        }

        // 상단 고정은 마스터 또는 부길드마스터만 가능
        boolean isPinned =
                Boolean.TRUE.equals(request.getIsPinned()) && member.isMasterOrSubMaster();

        GuildPost post =
                GuildPost.builder()
                        .guild(guild)
                        .authorId(userId)
                        .authorNickname(userNickname)
                        .title(request.getTitle())
                        .content(request.getContent())
                        .postType(request.getPostType())
                        .isPinned(isPinned)
                        .build();

        GuildPost savedPost = guildPostRepository.save(post);
        log.info(
                "길드 게시글 작성: guildId={}, postId={}, type={}, author={}",
                guildId,
                savedPost.getId(),
                request.getPostType(),
                userId);

        // 공지글인 경우 길드원들에게 알림 발송
        if (request.getPostType() == GuildPostType.NOTICE) {
            publishBulletinCreatedEvent(guild, savedPost, userId);
        }

        return withAuthorCountry(GuildPostResponse.from(savedPost));
    }

    /** 게시글 목록 조회 (상단 고정 우선, 최신순). QA-172: 비로그인은 공개 길드만 허용. */
    public Page<GuildPostListResponse> getPosts(
            Long guildId, String userId, Pageable pageable, String acceptLanguage) {
        Guild guild = findActiveGuild(guildId);
        validateReadAccess(guild, userId);

        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        Page<GuildPost> posts =
                guildPostRepository.findByGuildIdOrderByPinnedAndCreatedAt(guildId, pageable);

        // 배치로 신고 상태 조회
        List<String> postIds =
                posts.getContent().stream().map(p -> String.valueOf(p.getId())).toList();
        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(ReportTargetType.GUILD_NOTICE, postIds);

        Page<GuildPostListResponse> responses =
                posts.map(
                        post -> {
                            TranslationInfo translation = translatePost(post, targetLocale);
                            GuildPostListResponse response =
                                    GuildPostListResponse.from(post, translation);
                            response.setIsUnderReview(
                                    underReviewMap.getOrDefault(
                                            String.valueOf(post.getId()), false));
                            return response;
                        });
        withAuthorCountries(responses.getContent());
        return responses;
    }

    /** 게시글 유형별 조회. QA-179: 공개 길드는 누구나 조회 가능. */
    public Page<GuildPostListResponse> getPostsByType(
            Long guildId,
            String userId,
            GuildPostType postType,
            Pageable pageable,
            String acceptLanguage) {
        Guild guild = findActiveGuild(guildId);
        validateReadAccess(guild, userId);

        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        Page<GuildPost> posts =
                guildPostRepository.findByGuildIdAndPostType(guildId, postType, pageable);

        // 배치로 신고 상태 조회
        List<String> postIds =
                posts.getContent().stream().map(p -> String.valueOf(p.getId())).toList();
        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(ReportTargetType.GUILD_NOTICE, postIds);

        Page<GuildPostListResponse> responses =
                posts.map(
                        post -> {
                            TranslationInfo translation = translatePost(post, targetLocale);
                            GuildPostListResponse response =
                                    GuildPostListResponse.from(post, translation);
                            response.setIsUnderReview(
                                    underReviewMap.getOrDefault(
                                            String.valueOf(post.getId()), false));
                            return response;
                        });
        withAuthorCountries(responses.getContent());
        return responses;
    }

    /** 공지글 목록 조회. QA-179: 공개 길드는 누구나 조회 가능. */
    public List<GuildPostListResponse> getNotices(
            Long guildId, String userId, String acceptLanguage) {
        Guild guild = findActiveGuild(guildId);
        validateReadAccess(guild, userId);

        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        List<GuildPost> posts = guildPostRepository.findNotices(guildId);
        List<GuildPostListResponse> result =
                posts.stream()
                        .map(
                                post ->
                                        GuildPostListResponse.from(
                                                post, translatePost(post, targetLocale)))
                        .collect(Collectors.toList());

        // 배치로 신고 상태 조회
        if (!result.isEmpty()) {
            List<String> postIds = result.stream().map(r -> String.valueOf(r.getId())).toList();
            Map<String, Boolean> underReviewMap =
                    reportService.isUnderReviewBatch(ReportTargetType.GUILD_NOTICE, postIds);
            result.forEach(
                    r ->
                            r.setIsUnderReview(
                                    underReviewMap.getOrDefault(String.valueOf(r.getId()), false)));
        }

        withAuthorCountries(result);
        return result;
    }

    /** 게시글 검색. QA-179: 공개 길드는 누구나 조회 가능. */
    public Page<GuildPostListResponse> searchPosts(
            Long guildId, String userId, String keyword, Pageable pageable, String acceptLanguage) {
        Guild guild = findActiveGuild(guildId);
        validateReadAccess(guild, userId);

        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        Page<GuildPost> posts = guildPostRepository.searchPosts(guildId, keyword, pageable);

        // 배치로 신고 상태 조회
        List<String> postIds =
                posts.getContent().stream().map(p -> String.valueOf(p.getId())).toList();
        Map<String, Boolean> underReviewMap =
                reportService.isUnderReviewBatch(ReportTargetType.GUILD_NOTICE, postIds);

        Page<GuildPostListResponse> responses =
                posts.map(
                        post -> {
                            TranslationInfo translation = translatePost(post, targetLocale);
                            GuildPostListResponse response =
                                    GuildPostListResponse.from(post, translation);
                            response.setIsUnderReview(
                                    underReviewMap.getOrDefault(
                                            String.valueOf(post.getId()), false));
                            return response;
                        });
        withAuthorCountries(responses.getContent());
        return responses;
    }

    /** 게시글 상세 조회 (조회수 증가). QA-179: 공개 길드는 누구나 조회 가능. */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildPostResponse getPost(
            Long guildId, Long postId, String userId, String acceptLanguage) {
        Guild guild = findActiveGuild(guildId);
        validateReadAccess(guild, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        post.incrementViewCount();

        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        TranslationInfo translation = translatePost(post, targetLocale);
        GuildPostResponse response = GuildPostResponse.from(post, translation);
        response.setIsUnderReview(
                reportService.isUnderReview(ReportTargetType.GUILD_NOTICE, String.valueOf(postId)));

        return withAuthorCountry(response);
    }

    /** 게시글 수정 (작성자만 가능) */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildPostResponse updatePost(
            Long guildId, Long postId, String userId, GuildPostUpdateRequest request) {
        findActiveGuild(guildId);
        validateMembership(guildId, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        if (!post.isAuthor(userId)) {
            throw new IllegalStateException("게시글 작성자만 수정할 수 있습니다.");
        }

        post.update(request.getTitle(), request.getContent());
        // LUT-947: 고친 글의 옛 번역문은 커밋 뒤 지운다 (다음 조회 때 새로 번역)
        eventPublisher.publishEvent(TranslationInvalidatedEvent.of(ContentType.GUILD_POST, postId));
        log.info("길드 게시글 수정: postId={}, author={}", postId, userId);

        return withAuthorCountry(GuildPostResponse.from(post));
    }

    /** 게시글 삭제 (작성자 또는 마스터/부길드마스터 가능) */
    @Transactional(transactionManager = "guildTransactionManager")
    public void deletePost(Long guildId, Long postId, String userId) {
        findActiveGuild(guildId);
        GuildMember member = validateMembership(guildId, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        // 작성자이거나 마스터/부길드마스터인 경우에만 삭제 가능
        if (!post.isAuthor(userId) && !member.isMasterOrSubMaster()) {
            throw new IllegalStateException("게시글을 삭제할 권한이 없습니다.");
        }

        post.delete();
        // LUT-947: 지운 글의 번역문은 커밋 뒤 지운다
        eventPublisher.publishEvent(TranslationInvalidatedEvent.of(ContentType.GUILD_POST, postId));
        log.info("길드 게시글 삭제: postId={}, deletedBy={}", postId, userId);
    }

    /** 게시글 상단 고정/해제 (마스터 또는 부길드마스터 가능) */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildPostResponse togglePin(Long guildId, Long postId, String userId) {
        findActiveGuild(guildId);
        GuildMember member = validateMembership(guildId, userId);

        if (!member.isMasterOrSubMaster()) {
            throw new IllegalStateException("게시글 상단 고정은 길드 마스터 또는 부길드마스터만 할 수 있습니다.");
        }

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        if (post.getIsPinned()) {
            post.unpin();
        } else {
            post.pin();
        }

        log.info("길드 게시글 고정 토글: postId={}, isPinned={}", postId, post.getIsPinned());

        return withAuthorCountry(GuildPostResponse.from(post));
    }

    // =====================================================
    // 댓글 관련 메서드
    // =====================================================

    /** 댓글 작성 (길드원만 가능) */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildPostCommentResponse createComment(
            Long guildId,
            Long postId,
            String userId,
            String userNickname,
            GuildPostCommentCreateRequest request) {
        findActiveGuild(guildId);
        validateMembership(guildId, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        GuildPostComment parentComment = null;
        if (request.getParentId() != null) {
            parentComment =
                    guildPostCommentRepository
                            .findByIdAndIsDeletedFalse(request.getParentId())
                            .orElseThrow(() -> new IllegalArgumentException("상위 댓글을 찾을 수 없습니다."));

            if (!parentComment.getPost().getId().equals(postId)) {
                throw new IllegalArgumentException("상위 댓글이 해당 게시글에 속하지 않습니다.");
            }
        }

        GuildPostComment comment =
                GuildPostComment.builder()
                        .post(post)
                        .authorId(userId)
                        .authorNickname(userNickname)
                        .content(request.getContent())
                        .parent(parentComment)
                        .build();

        GuildPostComment savedComment = guildPostCommentRepository.save(comment);
        post.incrementCommentCount();

        log.info(
                "길드 게시글 댓글 작성: postId={}, commentId={}, author={}",
                postId,
                savedComment.getId(),
                userId);

        return withCommentAuthorCountries(List.of(GuildPostCommentResponse.from(savedComment)))
                .get(0);
    }

    /** 댓글 목록 조회 (대댓글 포함). QA-179: 공개 길드는 누구나 조회 가능. */
    public List<GuildPostCommentResponse> getComments(
            Long guildId, Long postId, String userId, String acceptLanguage) {
        Guild guild = findActiveGuild(guildId);
        validateReadAccess(guild, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        String targetLocale = ContentLocaleContextHolder.targetLocale(acceptLanguage);
        List<GuildPostComment> rootComments =
                guildPostCommentRepository.findAllByPostId(postId).stream()
                        .filter(c -> c.getParent() == null)
                        .toList();

        List<GuildPostCommentResponse> responses =
                rootComments.stream()
                        .map(
                                comment -> {
                                    List<GuildPostCommentResponse> replies =
                                            guildPostCommentRepository
                                                    .findRepliesByParentId(comment.getId())
                                                    .stream()
                                                    .map(
                                                            reply ->
                                                                    GuildPostCommentResponse.from(
                                                                            reply,
                                                                            translateComment(
                                                                                    reply,
                                                                                    targetLocale)))
                                                    .collect(Collectors.toList());
                                    TranslationInfo translation =
                                            translateComment(comment, targetLocale);
                                    return GuildPostCommentResponse.fromWithReplies(
                                            comment, replies, translation);
                                })
                        .collect(Collectors.toList());
        return withCommentAuthorCountries(responses);
    }

    /** 댓글 수정 (작성자만 가능) */
    @Transactional(transactionManager = "guildTransactionManager")
    public GuildPostCommentResponse updateComment(
            Long guildId,
            Long postId,
            Long commentId,
            String userId,
            GuildPostCommentUpdateRequest request) {
        findActiveGuild(guildId);
        validateMembership(guildId, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        GuildPostComment comment =
                guildPostCommentRepository
                        .findByIdAndIsDeletedFalse(commentId)
                        .orElseThrow(() -> new IllegalArgumentException("댓글을 찾을 수 없습니다."));

        if (!comment.getPost().getId().equals(postId)) {
            throw new IllegalArgumentException("댓글이 해당 게시글에 속하지 않습니다.");
        }

        if (!comment.isAuthor(userId)) {
            throw new IllegalStateException("댓글 작성자만 수정할 수 있습니다.");
        }

        comment.update(request.getContent());
        // LUT-947: 고친 댓글의 옛 번역문은 커밋 뒤 지운다
        eventPublisher.publishEvent(
                TranslationInvalidatedEvent.of(ContentType.GUILD_COMMENT, commentId));
        log.info("길드 게시글 댓글 수정: commentId={}, author={}", commentId, userId);

        return withCommentAuthorCountries(List.of(GuildPostCommentResponse.from(comment))).get(0);
    }

    /** 댓글 삭제 (작성자 또는 마스터/부길드마스터 가능) */
    @Transactional(transactionManager = "guildTransactionManager")
    public void deleteComment(Long guildId, Long postId, Long commentId, String userId) {
        findActiveGuild(guildId);
        GuildMember member = validateMembership(guildId, userId);

        GuildPost post = findActivePost(postId);
        validatePostBelongsToGuild(post, guildId);

        GuildPostComment comment =
                guildPostCommentRepository
                        .findByIdAndIsDeletedFalse(commentId)
                        .orElseThrow(() -> new IllegalArgumentException("댓글을 찾을 수 없습니다."));

        if (!comment.getPost().getId().equals(postId)) {
            throw new IllegalArgumentException("댓글이 해당 게시글에 속하지 않습니다.");
        }

        // 작성자이거나 마스터/부길드마스터인 경우에만 삭제 가능
        if (!comment.isAuthor(userId) && !member.isMasterOrSubMaster()) {
            throw new IllegalStateException("댓글을 삭제할 권한이 없습니다.");
        }

        comment.delete();
        post.decrementCommentCount();
        // LUT-947: 지운 댓글의 번역문은 커밋 뒤 지운다
        eventPublisher.publishEvent(
                TranslationInvalidatedEvent.of(ContentType.GUILD_COMMENT, commentId));

        log.info("길드 게시글 댓글 삭제: commentId={}, deletedBy={}", commentId, userId);
    }

    // =====================================================
    // Helper 메서드
    // =====================================================

    /**
     * LUT-905: 작성자 닉네임 옆 국기 — 글 표에 스냅샷을 두지 않고 응답을 만들 때 작성자 ID 로 공개 국가를 읽는다(목록당 쿼리 1번). 국기를 끄면 다음
     * 조회부터 바로 빠진다.
     */
    private void withAuthorCountries(Collection<GuildPostListResponse> responses) {
        PublicCountryCodes codes =
                PublicCountryCodes.load(
                        userQueryFacade,
                        responses.stream().map(GuildPostListResponse::getAuthorId).toList());
        responses.forEach(r -> r.setAuthorCountryCode(codes.of(r.getAuthorId())));
    }

    private GuildPostResponse withAuthorCountry(GuildPostResponse response) {
        response.setAuthorCountryCode(
                PublicCountryCodes.loadOne(userQueryFacade, response.getAuthorId()));
        return response;
    }

    /** LUT-905: 댓글·대댓글 작성자 국기를 한 번에 채운다 */
    private List<GuildPostCommentResponse> withCommentAuthorCountries(
            List<GuildPostCommentResponse> roots) {
        List<GuildPostCommentResponse> all = new ArrayList<>(roots);
        roots.stream()
                .filter(root -> root.getReplies() != null)
                .forEach(root -> all.addAll(root.getReplies()));
        PublicCountryCodes codes =
                PublicCountryCodes.load(
                        userQueryFacade,
                        all.stream().map(GuildPostCommentResponse::getAuthorId).toList());
        all.forEach(c -> c.setAuthorCountryCode(codes.of(c.getAuthorId())));
        return roots;
    }

    /**
     * LUT-892: 피드와 같은 규칙 — 원문 언어가 읽는 사람 언어와 같으면 Google 을 부르지 않는다. LUT-895: {@code targetLocale} 은
     * {@link ContentLocaleContextHolder#targetLocale} 로 정한 값(4개 밖 기기·브라우저 언어 포함)
     */
    private TranslationInfo translatePost(GuildPost post, String targetLocale) {
        return translationService.translateContent(
                ContentType.GUILD_POST,
                post.getId(),
                post.getTitle(),
                post.getContent(),
                post.getSourceLocale(),
                targetLocale);
    }

    private TranslationInfo translateComment(GuildPostComment comment, String targetLocale) {
        if (Boolean.TRUE.equals(comment.getIsDeleted())) {
            return TranslationInfo.notTranslated(comment.getSourceLocale());
        }
        return translationService.translateContent(
                ContentType.GUILD_COMMENT,
                comment.getId(),
                null,
                comment.getContent(),
                comment.getSourceLocale(),
                targetLocale);
    }

    private Guild findActiveGuild(Long guildId) {
        return guildRepository
                .findByIdAndIsActiveTrue(guildId)
                .orElseThrow(() -> new IllegalArgumentException("길드를 찾을 수 없습니다: " + guildId));
    }

    private GuildMember validateMembership(Long guildId, String userId) {
        return guildMemberRepository
                .findByGuildIdAndUserId(guildId, userId)
                .filter(GuildMember::isActive)
                .orElseThrow(() -> new IllegalStateException("길드원만 접근할 수 있습니다."));
    }

    /** 게시판 읽기 권한 검증. QA-179: 공개 길드는 누구나(비로그인/비멤버/멤버) 읽기 가능. 비공개 길드만 멤버십 필수. */
    private void validateReadAccess(Guild guild, String userId) {
        if (guild.isPublic()) {
            return;
        }
        if (userId == null) {
            throw new IllegalStateException("길드원만 접근할 수 있습니다.");
        }
        validateMembership(guild.getId(), userId);
    }

    private GuildPost findActivePost(Long postId) {
        return guildPostRepository
                .findByIdAndIsDeletedFalse(postId)
                .orElseThrow(() -> new IllegalArgumentException("게시글을 찾을 수 없습니다: " + postId));
    }

    private void validatePostBelongsToGuild(GuildPost post, Long guildId) {
        if (!post.getGuild().getId().equals(guildId)) {
            throw new IllegalArgumentException("게시글이 해당 길드에 속하지 않습니다.");
        }
    }

    /** 길드 공지사항 등록 이벤트 발행 */
    private void publishBulletinCreatedEvent(Guild guild, GuildPost post, String authorId) {
        List<String> memberIds =
                guildMemberRepository.findActiveMembers(guild.getId()).stream()
                        .map(GuildMember::getUserId)
                        .filter(memberId -> !memberId.equals(authorId)) // 작성자 제외
                        .toList();

        if (!memberIds.isEmpty()) {
            eventPublisher.publishEvent(
                    new GuildBulletinCreatedEvent(
                            authorId,
                            memberIds,
                            guild.getId(),
                            guild.getName(),
                            post.getId(),
                            post.getTitle()));
            log.debug(
                    "길드 공지사항 이벤트 발행: guildId={}, postId={}, memberCount={}",
                    guild.getId(),
                    post.getId(),
                    memberIds.size());
        }
    }
}
