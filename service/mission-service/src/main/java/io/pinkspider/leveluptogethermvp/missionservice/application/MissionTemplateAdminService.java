package io.pinkspider.leveluptogethermvp.missionservice.application;

import io.pinkspider.global.exception.CustomException;
import io.pinkspider.leveluptogethermvp.metaservice.application.MissionCategoryService;
import io.pinkspider.leveluptogethermvp.metaservice.domain.dto.MissionCategoryResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionTemplateAdminPageResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionTemplateAdminRequest;
import io.pinkspider.leveluptogethermvp.missionservice.domain.dto.MissionTemplateAdminResponse;
import io.pinkspider.leveluptogethermvp.missionservice.domain.entity.MissionTemplate;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionInterval;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionParticipationType;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionSource;
import io.pinkspider.leveluptogethermvp.missionservice.domain.enums.MissionVisibility;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionRepository;
import io.pinkspider.leveluptogethermvp.missionservice.infrastructure.MissionTemplateRepository;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(transactionManager = "missionTransactionManager")
public class MissionTemplateAdminService {

    private final MissionTemplateRepository templateRepository;
    private final MissionRepository missionRepository;
    private final MissionCategoryService missionCategoryService;

    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public MissionTemplateAdminPageResponse searchTemplates(String keyword, Pageable pageable) {
        Page<MissionTemplateAdminResponse> page;
        if (keyword != null && !keyword.isBlank()) {
            page =
                    templateRepository
                            .searchTemplatesAdmin(keyword, pageable)
                            .map(MissionTemplateAdminResponse::from);
        } else {
            page =
                    templateRepository
                            .findAllByOrderByCreatedAtDesc(pageable)
                            .map(MissionTemplateAdminResponse::from);
        }
        return MissionTemplateAdminPageResponse.from(page);
    }

    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public List<MissionTemplateAdminResponse> getAllTemplates() {
        return templateRepository.findAll().stream()
                .map(MissionTemplateAdminResponse::from)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public MissionTemplateAdminResponse getTemplate(Long id) {
        MissionTemplate template =
                templateRepository
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new CustomException(
                                                "050201", "error.mission.template.not_found"));
        return MissionTemplateAdminResponse.from(template);
    }

    public MissionTemplateAdminResponse createTemplate(MissionTemplateAdminRequest request) {
        // 카테고리 처리: categoryId가 있으면 카테고리 이름 조회 (스냅샷 패턴)
        Long categoryId = null;
        String categoryName = null;
        String customCategory = null;

        if (request.categoryId() != null) {
            MissionCategoryResponse categoryResponse =
                    missionCategoryService.getCategory(request.categoryId());
            if (!categoryResponse.getIsActive()) {
                throw new IllegalArgumentException("비활성화된 카테고리입니다.");
            }
            categoryId = categoryResponse.getId();
            categoryName = categoryResponse.getName();
        } else if (request.customCategory() != null && !request.customCategory().isBlank()) {
            customCategory = request.customCategory().trim();
        }

        MissionTemplate template =
                MissionTemplate.builder()
                        .title(request.title())
                        .titleEn(request.titleEn())
                        .titleAr(request.titleAr())
                        .titleJa(request.titleJa())
                        .titleZh(request.titleZh())
                        .description(request.description())
                        .descriptionEn(request.descriptionEn())
                        .descriptionAr(request.descriptionAr())
                        .descriptionJa(request.descriptionJa())
                        .descriptionZh(request.descriptionZh())
                        .visibility(
                                request.visibility() != null
                                        ? MissionVisibility.valueOf(request.visibility())
                                        : MissionVisibility.PUBLIC)
                        .source(
                                request.source() != null
                                        ? MissionSource.valueOf(request.source())
                                        : MissionSource.SYSTEM)
                        .participationType(
                                request.participationType() != null
                                        ? MissionParticipationType.valueOf(
                                                request.participationType())
                                        : MissionParticipationType.DIRECT)
                        .missionInterval(
                                request.missionInterval() != null
                                        ? MissionInterval.valueOf(request.missionInterval())
                                        : MissionInterval.DAILY)
                        .durationMinutes(request.durationMinutes())
                        .bonusExpOnFullCompletion(
                                request.bonusExpOnFullCompletion() != null
                                        ? request.bonusExpOnFullCompletion()
                                        : 50)
                        .isPinned(Boolean.TRUE.equals(request.isPinned()))
                        .targetDurationMinutes(request.targetDurationMinutes())
                        .dailyExecutionLimit(request.dailyExecutionLimit())
                        .categoryId(categoryId)
                        .categoryName(categoryName)
                        .customCategory(customCategory)
                        .creatorId("ADMIN")
                        .build();

        MissionTemplate saved = templateRepository.save(template);
        log.info("미션 템플릿 생성 (Admin): {} (ID: {})", request.title(), saved.getId());
        return MissionTemplateAdminResponse.from(saved);
    }

    public MissionTemplateAdminResponse updateTemplate(
            Long id, MissionTemplateAdminRequest request) {
        MissionTemplate template =
                templateRepository
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new CustomException(
                                                "050201", "error.mission.template.not_found"));

        template.setTitle(request.title());
        template.setTitleEn(request.titleEn());
        template.setTitleAr(request.titleAr());
        template.setTitleJa(request.titleJa());
        template.setTitleZh(request.titleZh());
        template.setDescription(request.description());
        template.setDescriptionEn(request.descriptionEn());
        template.setDescriptionAr(request.descriptionAr());
        template.setDescriptionJa(request.descriptionJa());
        template.setDescriptionZh(request.descriptionZh());
        if (request.visibility() != null) {
            template.setVisibility(MissionVisibility.valueOf(request.visibility()));
        }
        if (request.source() != null) {
            template.setSource(MissionSource.valueOf(request.source()));
        }
        if (request.participationType() != null) {
            template.setParticipationType(
                    MissionParticipationType.valueOf(request.participationType()));
        }
        if (request.missionInterval() != null) {
            template.setMissionInterval(MissionInterval.valueOf(request.missionInterval()));
        }
        template.setDurationMinutes(request.durationMinutes());
        template.setBonusExpOnFullCompletion(request.bonusExpOnFullCompletion());
        if (request.isPinned() != null) {
            template.setIsPinned(request.isPinned());
        }
        template.setTargetDurationMinutes(request.targetDurationMinutes());
        template.setDailyExecutionLimit(request.dailyExecutionLimit());

        // 카테고리 처리: categoryId가 있으면 카테고리 이름 조회 (스냅샷 패턴)
        if (request.categoryId() != null) {
            MissionCategoryResponse categoryResponse =
                    missionCategoryService.getCategory(request.categoryId());
            if (!categoryResponse.getIsActive()) {
                throw new IllegalArgumentException("비활성화된 카테고리입니다.");
            }
            template.setCategoryId(categoryResponse.getId());
            template.setCategoryName(categoryResponse.getName());
            template.setCustomCategory(null);
        } else if (request.customCategory() != null && !request.customCategory().isBlank()) {
            template.setCategoryId(null);
            template.setCategoryName(null);
            template.setCustomCategory(request.customCategory().trim());
        } else {
            template.setCategoryId(null);
            template.setCategoryName(null);
            template.setCustomCategory(null);
        }

        MissionTemplate saved = templateRepository.save(template);

        // QA-160: 복제된 미션들에 어드민 정책값 전파 (duration/target/bonusExp).
        int propagated =
                missionRepository.updateRewardFieldsByBaseMissionId(
                        id,
                        saved.getDurationMinutes(),
                        saved.getTargetDurationMinutes(),
                        saved.getBonusExpOnFullCompletion());
        if (propagated > 0) {
            log.info("템플릿 정책 전파: templateId={}, 업데이트된 미션 {}개", id, propagated);
        }

        log.info("미션 템플릿 수정 (Admin): {} (ID: {})", request.title(), id);
        return MissionTemplateAdminResponse.from(saved);
    }

    public void deleteTemplate(Long id) {
        if (!templateRepository.existsById(id)) {
            throw new CustomException("050201", "error.mission.template.not_found");
        }
        templateRepository.deleteById(id);
        log.info("미션 템플릿 삭제 (Admin): ID={}", id);
    }

    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public Long countBySource(String source) {
        return templateRepository.countBySource(MissionSource.valueOf(source));
    }

    @Transactional(readOnly = true, transactionManager = "missionTransactionManager")
    public Long countBySourceAndParticipationType(String source, String participationType) {
        return templateRepository.countBySourceAndParticipationType(
                MissionSource.valueOf(source), MissionParticipationType.valueOf(participationType));
    }
}
