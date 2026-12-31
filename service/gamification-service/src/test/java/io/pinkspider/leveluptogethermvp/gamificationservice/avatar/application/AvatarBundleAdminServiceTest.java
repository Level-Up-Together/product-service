package io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.pinkspider.global.test.TestReflectionUtils;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarError;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.application.exception.AvatarException;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundlePageResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarBundleResponse;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.dto.AvatarPartStatusRequest;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarBundle;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.entity.AvatarPart.AvatarPartTexts;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarAcquireType;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSaleStatus;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.domain.enums.AvatarSlot;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarBundleRepository;
import io.pinkspider.leveluptogethermvp.gamificationservice.avatar.infrastructure.AvatarPartRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
@DisplayName("AvatarBundleAdminService — 아바타 묶음 등록·수정·삭제·판매 상태")
class AvatarBundleAdminServiceTest {

    @Mock private AvatarBundleRepository bundleRepository;
    @Mock private AvatarPartRepository partRepository;
    @InjectMocks private AvatarBundleAdminService service;

    private final List<AvatarPart> storedParts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        storedParts.add(AvatarBundleRuleTest.shop(31, AvatarSlot.TOP, 30, null));
        storedParts.add(AvatarBundleRuleTest.shop(32, AvatarSlot.BOTTOM, 40, 5));
        storedParts.add(AvatarBundleRuleTest.shop(33, AvatarSlot.SHOES, 20, null));
        storedParts.add(
                AvatarTestParts.part(
                        34, AvatarSlot.HAT, AvatarAcquireType.PURCHASE, AvatarSaleStatus.DRAFT, 0));
        storedParts.add(AvatarTestParts.defaultPart(35, AvatarSlot.HAIR, 0));
        lenient()
                .when(partRepository.findAllById(anyCollection()))
                .thenAnswer(
                        invocation -> {
                            Collection<Long> ids = invocation.getArgument(0);
                            return storedParts.stream()
                                    .filter(part -> ids.contains(part.getId()))
                                    .toList();
                        });
        lenient()
                .when(bundleRepository.saveAndFlush(any(AvatarBundle.class)))
                .thenAnswer(
                        invocation -> {
                            AvatarBundle bundle = invocation.getArgument(0);
                            if (bundle.getId() == null) {
                                TestReflectionUtils.setId(bundle, 4L);
                            }
                            return bundle;
                        });
    }

    private static AvatarBundleRequest request(
            String name, String nameEn, int price, Integer sortOrder, Long... partIds) {
        return new AvatarBundleRequest(
                name,
                nameEn,
                null,
                " ",
                null,
                " 봄에 입는 한 벌 ",
                null,
                null,
                null,
                null,
                price,
                sortOrder,
                List.of(partIds));
    }

    private AvatarBundle existing(AvatarSaleStatus status, Long... partIds) {
        AvatarBundle bundle =
                AvatarBundle.draft(
                        new AvatarPartTexts(
                                "봄 나들이 한 벌",
                                "Spring outfit",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null),
                        80,
                        3);
        TestReflectionUtils.setId(bundle, 4L);
        bundle.changeSaleStatus(status);
        bundle.replaceParts(List.of(partIds));
        lenient().when(bundleRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(bundle));
        lenient().when(bundleRepository.findById(4L)).thenReturn(Optional.of(bundle));
        return bundle;
    }

    private static AvatarException rejected(AvatarError error, ThrowingCallable call) {
        AvatarException[] caught = new AvatarException[1];
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        AvatarException.class,
                        e -> {
                            assertThat(e.getError()).isEqualTo(error);
                            caught[0] = e;
                        });
        return caught[0];
    }

    @Test
    @DisplayName("등록 — 늘 준비 중으로 시작한다. 글은 다듬고, 든 부위는 부위 순서로, 낱개 가격 합을 함께 준다")
    void create() {
        AvatarBundleResponse response =
                service.create(request(" 봄 나들이 한 벌 ", "Spring outfit", 80, null, 33L, 31L, 34L));

        assertThat(response.id()).isEqualTo(4L);
        assertThat(response.name()).isEqualTo("봄 나들이 한 벌");
        assertThat(response.nameEn()).isEqualTo("Spring outfit");
        assertThat(response.nameJa()).isNull();
        assertThat(response.description()).isEqualTo("봄에 입는 한 벌");
        assertThat(response.price()).isEqualTo(80);
        assertThat(response.sortOrder()).isZero();
        assertThat(response.saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        // 상의 → 신발 → 모자 (부위 순서)
        assertThat(response.partIds()).containsExactly(31L, 33L, 34L);
        assertThat(response.parts())
                .extracting(AvatarBundleResponse.BundlePart::partId)
                .containsExactly(31L, 33L, 34L);
        AvatarBundleResponse.BundlePart top = response.parts().get(0);
        assertThat(top.slot()).isEqualTo(AvatarSlot.TOP);
        assertThat(top.name()).isEqualTo("부위31");
        assertThat(top.nameEn()).isEqualTo("Part 31");
        assertThat(top.acquireType()).isEqualTo(AvatarAcquireType.PURCHASE);
        assertThat(top.price()).isEqualTo(30);
        assertThat(top.requiredLevel()).isNull();
        assertThat(top.saleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
        // 준비 중인 모자(가격 30)도 담을 수 있다 — 낱개 합 30 + 20 + 30
        assertThat(response.parts().get(2).saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        assertThat(response.partsPriceTotal()).isEqualTo(80);
    }

    @Test
    @DisplayName("등록 — 든 부위 없이도(빈 목록) 준비 중으로 저장된다. 정렬 순서를 주면 그 값")
    void createWithoutParts() {
        AvatarBundleResponse response = service.create(request("빈 묶음", null, 10, 7));

        assertThat(response.parts()).isEmpty();
        assertThat(response.partIds()).isEmpty();
        assertThat(response.partsPriceTotal()).isZero();
        assertThat(response.sortOrder()).isEqualTo(7);
        verify(partRepository, never()).findAllById(anyCollection());
    }

    @Test
    @DisplayName("등록·수정 — 담을 수 없는 부위는 거절하고 저장하지 않는다")
    void invalidParts() {
        rejected(
                AvatarError.BUNDLE_PART_NOT_FOUND,
                () -> service.create(request("한 벌", null, 80, null, 31L, 999L)));
        rejected(
                AvatarError.BUNDLE_PART_NOT_PURCHASE,
                () -> service.create(request("한 벌", null, 80, null, 31L, 35L)));
        existing(AvatarSaleStatus.DRAFT, 31L, 33L);
        rejected(
                AvatarError.BUNDLE_PART_DUPLICATE,
                () -> service.update(4L, request("한 벌", null, 80, null, 31L, 31L)));

        verify(bundleRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("수정 — 든 부위를 통째로 바꾸고, 정렬 순서를 비우면 그대로 둔다. 판매 상태는 바꾸지 않는다")
    void update() {
        AvatarBundle bundle = existing(AvatarSaleStatus.DRAFT, 31L, 33L);

        AvatarBundleResponse response =
                service.update(4L, request("여름 한 벌", null, 60, null, 32L, 33L));

        assertThat(response.name()).isEqualTo("여름 한 벌");
        assertThat(response.nameEn()).isNull();
        assertThat(response.price()).isEqualTo(60);
        assertThat(response.sortOrder()).isEqualTo(3);
        assertThat(response.saleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        assertThat(response.partIds()).containsExactly(32L, 33L);
        assertThat(bundle.partIds()).containsExactlyInAnyOrder(32L, 33L);
        assertThat(service.update(4L, request("여름 한 벌", null, 60, 9, 32L, 33L)).sortOrder())
                .isEqualTo(9);
        // 고치는 요청은 행을 잠그고 읽는다
        verify(bundleRepository, org.mockito.Mockito.times(2)).findByIdForUpdate(4L);
        verify(bundleRepository, never()).findById(4L);
    }

    @Test
    @DisplayName("수정 — 판매 중인 묶음은 고친 뒤에도 판매 조건을 지켜야 한다(요청 값으로 본다). 어기면 아무것도 바꾸지 않는다")
    void updateOnSale() {
        AvatarBundle bundle = existing(AvatarSaleStatus.ON_SALE, 31L, 33L);

        AvatarException noEnglishName =
                rejected(
                        AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                        () -> service.update(4L, request("한 벌", null, 80, null, 31L, 33L)));
        assertThat(noEnglishName.getDetail()).isEqualTo(Map.of("missing", List.of("NAME_EN")));
        AvatarException draftPart =
                rejected(
                        AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                        () -> service.update(4L, request("한 벌", "Outfit", 80, null, 31L, 34L)));
        assertThat(draftPart.getDetail())
                .isEqualTo(Map.of("missing", List.of("PARTS_ON_SALE"), "part_ids", List.of(34L)));
        rejected(
                AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                () -> service.update(4L, request("한 벌", "Outfit", 80, null, 31L)));
        assertThat(bundle.getName()).isEqualTo("봄 나들이 한 벌");
        assertThat(bundle.partIds()).containsExactly(31L, 33L);
        verify(bundleRepository, never()).saveAndFlush(any());

        // 조건을 지키면 판매 중인 채로 고친다
        AvatarBundleResponse response =
                service.update(4L, request("한 벌", "Outfit", 70, null, 31L, 32L, 33L));
        assertThat(response.saleStatus()).isEqualTo(AvatarSaleStatus.ON_SALE);
        assertThat(response.partsPriceTotal()).isEqualTo(90);
    }

    @Test
    @DisplayName("판매 상태 — 판매 중으로 바꿀 때 판매 조건을 본다. 같은 상태는 그대로 성공, 안 되는 전환은 400")
    void changeStatus() {
        AvatarBundle bundle = existing(AvatarSaleStatus.DRAFT, 31L, 34L);

        // 든 부위(모자)가 준비 중이다
        AvatarException notReady =
                rejected(
                        AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                        () ->
                                service.changeStatus(
                                        4L, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)));
        assertThat(notReady.getDetail())
                .isEqualTo(Map.of("missing", List.of("PARTS_ON_SALE"), "part_ids", List.of(34L)));
        assertThat(bundle.getSaleStatus()).isEqualTo(AvatarSaleStatus.DRAFT);
        rejected(
                AvatarError.BUNDLE_INVALID_STATUS_TRANSITION,
                () ->
                        service.changeStatus(
                                4L, new AvatarPartStatusRequest(AvatarSaleStatus.ENDED)));
        // 같은 상태 — 저장 없이 그대로
        assertThat(
                        service.changeStatus(
                                        4L, new AvatarPartStatusRequest(AvatarSaleStatus.DRAFT))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.DRAFT);
        verify(bundleRepository, never()).saveAndFlush(any());

        bundle.replaceParts(List.of(31L, 33L));
        assertThat(
                        service.changeStatus(
                                        4L, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ON_SALE);
        // 판매 끝으로는 조건을 보지 않는다 — 다시 판매 중으로 돌릴 때는 본다
        storedParts.get(2).changeSaleStatus(AvatarSaleStatus.ENDED);
        assertThat(
                        service.changeStatus(
                                        4L, new AvatarPartStatusRequest(AvatarSaleStatus.ENDED))
                                .saleStatus())
                .isEqualTo(AvatarSaleStatus.ENDED);
        rejected(
                AvatarError.BUNDLE_NOT_READY_FOR_SALE,
                () ->
                        service.changeStatus(
                                4L, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)));
    }

    @Test
    @DisplayName("삭제 — 준비 중인 묶음만. 판매한 적이 있으면 409 121168")
    void delete() {
        AvatarBundle draft = existing(AvatarSaleStatus.DRAFT, 31L, 33L);
        service.delete(4L);
        verify(bundleRepository).delete(draft);

        for (AvatarSaleStatus status : List.of(AvatarSaleStatus.ON_SALE, AvatarSaleStatus.ENDED)) {
            AvatarBundle sold = existing(status, 31L, 33L);
            AvatarException e =
                    rejected(AvatarError.BUNDLE_DELETE_NOT_DRAFT, () -> service.delete(4L));
            assertThat(e.getStatus().value()).isEqualTo(409);
            assertThat(e.getCode()).isEqualTo("121168");
            assertThat(e.getDetail()).isEqualTo(Map.of("sale_status", status.name()));
            verify(bundleRepository, never()).delete(sold);
        }
    }

    @Test
    @DisplayName("없는 묶음은 404 121160 — 상세·수정·삭제·판매 상태")
    void notFound() {
        when(bundleRepository.findById(99L)).thenReturn(Optional.empty());
        when(bundleRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        AvatarException e = rejected(AvatarError.BUNDLE_NOT_FOUND, () -> service.get(99L));
        assertThat(e.getStatus().value()).isEqualTo(404);
        assertThat(e.getCode()).isEqualTo("121160");
        rejected(
                AvatarError.BUNDLE_NOT_FOUND,
                () -> service.update(99L, request("한 벌", null, 80, null, 31L, 33L)));
        rejected(AvatarError.BUNDLE_NOT_FOUND, () -> service.delete(99L));
        rejected(
                AvatarError.BUNDLE_NOT_FOUND,
                () ->
                        service.changeStatus(
                                99L, new AvatarPartStatusRequest(AvatarSaleStatus.ON_SALE)));
    }

    @Test
    @DisplayName("상세 — 든 부위의 지금 값을 싣는다")
    void get() {
        existing(AvatarSaleStatus.ON_SALE, 32L, 31L);

        AvatarBundleResponse response = service.get(4L);

        assertThat(response.partIds()).containsExactly(31L, 32L);
        assertThat(response.parts().get(1).requiredLevel()).isEqualTo(5);
        assertThat(response.partsPriceTotal()).isEqualTo(70);
    }

    @Test
    @DisplayName("목록 — 판매 상태·이름(소문자·이스케이프)으로 거르고 쪽 크기를 다듬는다. 쪽에 든 묶음의 부위는 한 번에 읽는다")
    void search() {
        AvatarBundle first = existing(AvatarSaleStatus.ON_SALE, 31L, 33L);
        AvatarBundle second =
                AvatarBundle.draft(
                        new AvatarPartTexts(
                                "빈 묶음", null, null, null, null, null, null, null, null, null),
                        10,
                        0);
        TestReflectionUtils.setId(second, 5L);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(bundleRepository.search(
                        eq(AvatarSaleStatus.ON_SALE), eq("%50!% 한 벌%"), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(0, 100), 2));

        AvatarBundlePageResponse page =
                service.search(AvatarSaleStatus.ON_SALE, " 50% 한 벌 ", -3, 500);

        assertThat(pageable.getValue()).isEqualTo(PageRequest.of(0, 100));
        assertThat(page.content()).extracting(AvatarBundleResponse::id).containsExactly(4L, 5L);
        assertThat(page.content().get(0).parts()).hasSize(2);
        assertThat(page.content().get(1).parts()).isEmpty();
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.first()).isTrue();
        verify(partRepository).findAllById(anyCollection());

        // 검색어가 없고 쪽 크기가 0 이면 기본 크기
        when(bundleRepository.search(isNull(), isNull(), eq(PageRequest.of(2, 20))))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 20), 0));
        assertThat(service.search(null, " ", 2, 0).content()).isEmpty();
    }
}
