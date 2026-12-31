package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.AvatarPaletteRule.PaletteColor;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteColorResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteListResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPaletteReplaceRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPalette;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarPaletteType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPaletteRepository;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 어드민 색 목록(유저가 아바타에 고를 수 있는 색 — 지금은 피부색) 조회·저장. 저장은 그 종류의 목록을 보낸 것으로 통째로 바꾼다.
 *
 * <p>캐시에 담지 않는다(어드민이 방금 고친 값을 바로 봐야 한다).
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(transactionManager = "gamificationTransactionManager")
public class AvatarPaletteAdminService {

    /**
     * 색을 맞바꿀 때 잠깐 넣는 임시 값의 머리 글자. 진짜 색은 늘 {@code #} 로 시작하므로 겹치지 않는다. 임시 값은 같은 트랜잭션 안에서 진짜 색으로 다시
     * 바뀐다.
     */
    static final String PLACEHOLDER_PREFIX = "~";

    private final AvatarPaletteRepository paletteRepository;
    private final AvatarPaletteUsageReader usageReader;

    /** 모든 종류의 색 목록 — 종류마다 보이는 순서대로, 색마다 쓰는 유저 수 */
    @Transactional(readOnly = true, transactionManager = "gamificationTransactionManager")
    public AvatarPaletteListResponse list() {
        return currentPalettes();
    }

    /**
     * 한 종류의 색 목록을 보낸 것으로 통째로 바꾼다. 목록의 순서가 보이는 순서(0부터)다. {@code id} 있는 항목 = 그 행의 색·순서를 고침, 없는 항목 = 새
     * 색, 목록에 없는 색 = 삭제. 쓰는 유저가 있는 색은 지울 수 없다(409 — 아무것도 바꾸지 않는다).
     *
     * <p><b>쓰는 순서가 중요하다</b> — {@code (종류, 색)} 유니크 제약은 문장마다 바로 검사되는데 Hibernate 는 flush 한 번에 INSERT →
     * UPDATE → DELETE 순으로 보낸다. 그대로 두면 "지운 색을 다른 행이 쓴다"·"두 색을 서로 맞바꾼다"·"고쳐서 비운 색을 새 행이 쓴다" 가 모두 제약에
     * 걸린다. 그래서 ① 삭제 ② (서로의 색을 가져가는 수정이 있으면) 고칠 행을 임시 값으로 ③ 색·순서 수정 ④ 새 색 추가 를 따로따로 flush 한다.
     */
    public AvatarPaletteListResponse replace(AvatarPaletteReplaceRequest request) {
        AvatarPaletteType type = request.type();
        AvatarPaletteRule.requireOpenType(type);

        List<AvatarPalette> existing = paletteRepository.findByPaletteTypeForUpdate(type);
        Map<Long, AvatarPalette> existingById =
                existing.stream()
                        .collect(
                                Collectors.toMap(
                                        AvatarPalette::getId,
                                        Function.identity(),
                                        (first, second) -> first,
                                        LinkedHashMap::new));
        List<PaletteColor> colors =
                AvatarPaletteRule.normalize(request.colors(), existingById.keySet());

        Set<Long> keptIds =
                colors.stream()
                        .map(PaletteColor::id)
                        .filter(id -> id != null)
                        .collect(Collectors.toSet());
        List<AvatarPalette> removed =
                existing.stream().filter(palette -> !keptIds.contains(palette.getId())).toList();
        requireNotInUse(removed);

        // ① 삭제 — 지운 색을 다른 행이 쓸 수 있게 먼저 내보낸다
        if (!removed.isEmpty()) {
            paletteRepository.deleteAll(removed);
            paletteRepository.flush();
        }

        // ② 다른 행이 지금 가진 색으로 고치는 행이 있으면(맞바꾸기·돌려 바꾸기) 색이 바뀌는 행을 모두 임시 값으로 비운다
        List<AvatarPalette> recolored = new ArrayList<>();
        for (PaletteColor color : colors) {
            if (color.id() != null
                    && !existingById.get(color.id()).getColor().equals(color.color())) {
                recolored.add(existingById.get(color.id()));
            }
        }
        if (takesColorOfAnotherRow(colors, existingById, keptIds)) {
            for (int index = 0; index < recolored.size(); index++) {
                recolored.get(index).changeColor(PLACEHOLDER_PREFIX + index);
            }
            paletteRepository.flush();
        }

        // ③ 색·순서 수정
        List<AvatarPalette> added = new ArrayList<>();
        for (int order = 0; order < colors.size(); order++) {
            PaletteColor color = colors.get(order);
            if (color.id() == null) {
                added.add(new AvatarPalette(type, color.color(), order));
                continue;
            }
            AvatarPalette palette = existingById.get(color.id());
            palette.changeColor(color.color());
            palette.changeSortOrder(order);
        }
        paletteRepository.flush();

        // ④ 새 색 — 고쳐서 비운 색을 새 행이 쓸 수 있게 수정 뒤에 넣는다
        if (!added.isEmpty()) {
            paletteRepository.saveAllAndFlush(added);
        }

        log.info(
                "아바타 색 목록 저장: type={}, colors={}, added={}, recolored={}, removed={}",
                type,
                colors.size(),
                added.size(),
                recolored.size(),
                removed.size());
        return currentPalettes();
    }

    /** 색이 바뀌는 행 가운데, 남는 다른 행이 지금 가진 색으로 가려는 것이 있는가 */
    private static boolean takesColorOfAnotherRow(
            List<PaletteColor> colors, Map<Long, AvatarPalette> existingById, Set<Long> keptIds) {
        Set<String> currentColors =
                keptIds.stream()
                        .map(id -> existingById.get(id).getColor())
                        .collect(Collectors.toSet());
        return colors.stream()
                .filter(color -> color.id() != null)
                .anyMatch(
                        color ->
                                !existingById.get(color.id()).getColor().equals(color.color())
                                        && currentColors.contains(color.color()));
    }

    /** 지우려는 색 가운데 쓰는 유저가 있는 것이 있으면 409 — {@code value.colors} 에 그 색들을 싣는다 */
    private void requireNotInUse(List<AvatarPalette> removed) {
        if (removed.isEmpty()) {
            return;
        }
        Map<Long, Long> usage =
                usageReader.countUsersByPaletteId(
                        removed.stream().map(AvatarPalette::getId).toList());
        List<AvatarPaletteColorResponse> inUse =
                removed.stream()
                        .filter(palette -> usage.getOrDefault(palette.getId(), 0L) > 0)
                        .map(
                                palette ->
                                        AvatarPaletteColorResponse.of(
                                                palette, usage.get(palette.getId())))
                        .toList();
        if (inUse.isEmpty()) {
            return;
        }
        throw AvatarException.of(
                AvatarError.PALETTE_IN_USE,
                new Object[] {
                    inUse.stream()
                            .map(AvatarPaletteColorResponse::color)
                            .collect(Collectors.joining(", "))
                },
                "colors",
                inUse);
    }

    private AvatarPaletteListResponse currentPalettes() {
        List<AvatarPalette> all = paletteRepository.findAllByOrderBySortOrderAscIdAsc();
        Map<Long, Long> usage =
                all.isEmpty()
                        ? Map.of()
                        : usageReader.countUsersByPaletteId(
                                all.stream().map(AvatarPalette::getId).toList());
        Map<AvatarPaletteType, List<AvatarPaletteColorResponse>> palettes =
                new EnumMap<>(AvatarPaletteType.class);
        for (AvatarPaletteType type : AvatarPaletteType.values()) {
            palettes.put(type, new ArrayList<>());
        }
        for (AvatarPalette palette : all) {
            palettes.get(palette.getPaletteType())
                    .add(
                            AvatarPaletteColorResponse.of(
                                    palette, usage.getOrDefault(palette.getId(), 0L)));
        }
        return new AvatarPaletteListResponse(palettes);
    }
}
