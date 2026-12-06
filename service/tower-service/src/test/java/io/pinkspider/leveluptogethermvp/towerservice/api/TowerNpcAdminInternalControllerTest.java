package io.pinkspider.leveluptogethermvp.towerservice.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.requestFields;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.epages.restdocs.apispec.MockMvcRestDocumentationWrapper;
import com.epages.restdocs.apispec.ResourceSnippetParameters;
import io.pinkspider.leveluptogethermvp.config.ControllerTestConfig;
import io.pinkspider.leveluptogethermvp.towerservice.TowerTestFixtures;
import io.pinkspider.leveluptogethermvp.towerservice.application.TowerNpcAdminService;
import io.pinkspider.leveluptogethermvp.towerservice.application.exception.TowerNpcException;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcAdminRequest;
import io.pinkspider.leveluptogethermvp.towerservice.domain.dto.TowerNpcAdminResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.restdocs.AutoConfigureRestDocs;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.restdocs.payload.JsonFieldType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(
        controllers = TowerNpcAdminInternalController.class,
        excludeAutoConfiguration = {
            DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class
        })
@Import(ControllerTestConfig.class)
@AutoConfigureRestDocs
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
@DisplayName("TowerNpcAdminInternalController 테스트 (LUT-693)")
class TowerNpcAdminInternalControllerTest {

    private static final String BODY =
            "{\"name\":\"탑지기\",\"name_en\":\"Keeper\",\"name_ja\":\"塔守\",\"name_ar\":\"الحارس\",\"profile_image_url\":\"https://cdn/npc.png\",\"status_text\":\"조는"
                + " 중\","
                + "\"status_text_en\":\"Dozing\",\"status_text_ja\":null,\"status_text_ar\":null,\"seat_x\":120,\"seat_y\":220,\"lines\":[{\"text\":\"어서"
                + " 와\",\"text_en\":\"Welcome\","
                + "\"text_ja\":\"ようこそ\",\"text_ar\":\"مرحبا\"}],\"is_public\":true,\"sort_order\":0,"
                + "\"auto_bubble\":true,\"bubble_interval_seconds\":8,"
                + "\"card\":{\"image_url\":\"https://cdn/card.png\",\"link\":{\"type\":\"SHOP_ITEM\",\"target_id\":15},\"link_label\":\"상점"
                + " 가기\",\"starts_on\":\"2026-11-01\",\"ends_on\":\"2026-11-30\"},\"form\":{\"form_enabled\":true,\"body_type\":\"INPUT\",\"placeholder\":\"트리에"
                + " 남길 한마디\",\"max_length\":100,\"submit_label\":\"저장\",\"submit_label_en\":\"Save\","
                + "\"submit_label_ja\":\"保存\",\"submit_label_ar\":\"حفظ\",\"login_required\":false,"
                + "\"email_enabled\":false,\"display_mode\":\"TAG\",\"display_mask_url\":\"https://cdn/mask.png\"},"
                + "\"motion\":{\"sheet_url\":\"https://cdn/tower/npc-motion/cat.webp\",\"frames\":[{\"x\":0,\"y\":0,\"w\":256,\"h\":256,\"duration_ms\":128},"
                + "{\"x\":256,\"y\":0,\"w\":256,\"h\":256,\"duration_ms\":128}],\"foot_x\":116,\"foot_y\":243,\"content_top\":55,"
                + "\"height\":64,\"flip\":false,\"play_mode\":\"OCCASIONAL\",\"interval_seconds\":6},\"subscriber_only\":true,\"locked_lines\":[{\"text\":\"✧"
                + " ♪ … ✧\",\"text_en\":\"✧ ♪ … ✧\",\"text_ja\":\"✧ ♪ … ✧\",\"text_ar\":\"✧ ♪ …"
                + " ✧\"}],"
                + "\"walk_motion\":{\"sheet_url\":\"https://cdn/tower/npc-motion/cat-walk.webp\",\"frames\":[{\"x\":0,\"y\":0,\"w\":256,\"h\":256,\"duration_ms\":96},"
                + "{\"x\":256,\"y\":0,\"w\":256,\"h\":256,\"duration_ms\":96}],\"foot_x\":120,\"foot_y\":244,\"content_top\":50,"
                + "\"height\":64,\"flip\":false,\"play_mode\":\"LOOP\",\"interval_seconds\":6},"
                + "\"walk\":{\"enabled\":true,\"range_type\":\"MASK\",\"radius\":120,\"mask_url\":\"https://cdn/tower/mask/walk.png\","
                + "\"speed\":40,\"rest_min_seconds\":3,\"rest_max_seconds\":8,\"art_facing\":\"RIGHT\"}}";

    private static final String SHEET_IDLE = "https://cdn.test/tower/npc-motion/cat.webp";
    private static final String SHEET_WALK = "https://cdn.test/tower/npc-motion/cat-walk.webp";
    private static final String WALK_MASK = "https://cdn.test/tower/mask/walk.png";

    @Autowired private MockMvc mockMvc;

    @MockitoBean private TowerNpcAdminService npcService;

    private static TowerNpcAdminResponse response() {
        var npc = TowerTestFixtures.npcWithWalk(3L, 10L);
        npc.updateCard(TowerTestFixtures.npcCard());
        return TowerNpcAdminResponse.from(npc, TowerTestFixtures.npcForm(3L));
    }

    /** LUT-733: 창 이미지·이동 링크 문서 필드 */
    static FieldDescriptor[] cardFields(String prefix) {
        return new FieldDescriptor[] {
            fieldWithPath(prefix + "card")
                    .type(JsonFieldType.OBJECT)
                    .description("LUT-733 NPC 창 이미지·이동 링크 (없으면 null)")
                    .optional(),
            fieldWithPath(prefix + "card.image_url")
                    .type(JsonFieldType.STRING)
                    .description("창 이미지 (가로 2 : 세로 1 권장, 이미지 업로드 kind=NPC)")
                    .optional(),
            fieldWithPath(prefix + "card.link")
                    .type(JsonFieldType.OBJECT)
                    .description("이동 링크 (없으면 null)")
                    .optional(),
            fieldWithPath(prefix + "card.link.type")
                    .type(JsonFieldType.STRING)
                    .description("SHOP_ITEM(판매 중 아이템) · EVENT · SUBSCRIPTION · PATH(앱 경로)")
                    .optional(),
            fieldWithPath(prefix + "card.link.target_id")
                    .type(JsonFieldType.NUMBER)
                    .description("SHOP_ITEM·EVENT 의 대상 ID")
                    .optional(),
            fieldWithPath(prefix + "card.link.path")
                    .type(JsonFieldType.STRING)
                    .description("PATH 의 앱 경로 (/ 로 시작, // · :// · 공백 금지)")
                    .optional(),
            fieldWithPath(prefix + "card.link_label")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (한국어, 비우면 기본 문구 \"바로 가기\")")
                    .optional(),
            fieldWithPath(prefix + "card.link_label_en")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (영어)")
                    .optional(),
            fieldWithPath(prefix + "card.link_label_ja")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (일본어)")
                    .optional(),
            fieldWithPath(prefix + "card.link_label_zh")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "card.link_label_ar")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (아랍어)")
                    .optional(),
            fieldWithPath(prefix + "card.starts_on")
                    .type(JsonFieldType.STRING)
                    .description("노출 시작일 (KST, 비우면 상시)")
                    .optional(),
            fieldWithPath(prefix + "card.ends_on")
                    .type(JsonFieldType.STRING)
                    .description("노출 종료일 (KST, 포함, 비우면 상시)")
                    .optional()
        };
    }

    private static FieldDescriptor[] npcFields(String prefix) {
        return new FieldDescriptor[] {
            fieldWithPath(prefix + "id").description("NPC ID"),
            fieldWithPath(prefix + "floor_id").description("층 ID"),
            fieldWithPath(prefix + "name").description("이름 (한국어, 30자)"),
            fieldWithPath(prefix + "name_en").description("이름 (영어)"),
            fieldWithPath(prefix + "name_ja").description("이름 (일본어)"),
            fieldWithPath(prefix + "name_zh")
                    .type(JsonFieldType.STRING)
                    .description("이름 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "name_ar").description("이름 (아랍어)"),
            fieldWithPath(prefix + "profile_image_url")
                    .description("프로필 이미지 (정사각, 이미지 업로드 kind=NPC)"),
            fieldWithPath(prefix + "status_text").description("상태 문구 (한국어, 선택)").optional(),
            fieldWithPath(prefix + "status_text_en").description("상태 문구 (영어)").optional(),
            fieldWithPath(prefix + "status_text_ja").description("상태 문구 (일본어)").optional(),
            fieldWithPath(prefix + "status_text_zh")
                    .type(JsonFieldType.STRING)
                    .description("상태 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "status_text_ar").description("상태 문구 (아랍어)").optional(),
            fieldWithPath(prefix + "seat_x").description("자리 X (배경 원본 픽셀, 마스크 안)"),
            fieldWithPath(prefix + "seat_y").description("자리 Y"),
            fieldWithPath(prefix + "is_public").description("공개 (비공개는 탑에 안 나타난다 — 검수용)"),
            fieldWithPath(prefix + "sort_order").description("층 안 정렬 (작은 값 먼저)"),
            fieldWithPath(prefix + "lines").description("대사 목록 (1개 이상, 순서대로)"),
            fieldWithPath(prefix + "lines[].text").description("대사 (한국어, 160자 이내 — LUT-751)"),
            fieldWithPath(prefix + "lines[].text_en").description("대사 (영어, 약 80자)"),
            fieldWithPath(prefix + "lines[].text_ja").description("대사 (일본어)"),
            fieldWithPath(prefix + "lines[].text_zh")
                    .type(JsonFieldType.STRING)
                    .description("대사 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "lines[].text_ar").description("대사 (아랍어)"),
            fieldWithPath(prefix + "created_at").description("등록 시각").optional(),
            fieldWithPath(prefix + "modified_at").description("수정 시각").optional(),
            fieldWithPath(prefix + "auto_bubble").description("자동 말풍선 사용 (LUT-732)"),
            fieldWithPath(prefix + "bubble_interval_seconds").description("자동 말풍선 대사 간격(초, 5~60)"),
            fieldWithPath(prefix + "subscriber_only")
                    .description("LUT-882 구독자 전용 — 대사는 구독자만 받고 나머지는 대체 대사를 받는다"),
            fieldWithPath(prefix + "locked_lines")
                    .description("LUT-882 구독자가 아닌 사람에게 보여 줄 대체 대사 (비었으면 서버 기본 문장 ✧ ･ﾟ ♪ … ✧)"),
            fieldWithPath(prefix + "locked_lines[].text")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (한국어)")
                    .optional(),
            fieldWithPath(prefix + "locked_lines[].text_en")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (영어)")
                    .optional(),
            fieldWithPath(prefix + "locked_lines[].text_ja")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (일본어)")
                    .optional(),
            fieldWithPath(prefix + "locked_lines[].text_zh")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "locked_lines[].text_ar")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (아랍어)")
                    .optional()
        };
    }

    /** LUT-864: 움직이는 그림 문서 필드 (요청·응답·입장 스냅샷 공용 — 전부 선택) */
    static FieldDescriptor[] motionFields(String prefix) {
        return motionFields(
                prefix + "motion",
                "LUT-864 움직이는 그림(스프라이트 시트) — 없으면 null(앱은 원형 썸네일). LUT-879 부터는 서 있을 때(idle)의 그림."
                        + " 요청: 등록 때 비우면 없음, 수정 때 비우면 그대로, sheet_url 이 비었으면 지운다, 있으면 통째로 바꾼다. 값"
                        + " 관계가 맞지 않으면 400 150416, 업로드하지 않은 시트는 400 150417");
    }

    /** LUT-879: 걷는 동안의 그림 문서 필드 — motion 과 같은 모양 (요청·응답·입장 스냅샷 공용) */
    static FieldDescriptor[] walkMotionFields(String prefix) {
        return motionFields(
                prefix + "walk_motion",
                "LUT-879 걷는 동안의 그림 — motion 과 같은 모양·같은 검사(150416·150417). 없으면 null(웹은 motion"
                        + " 그림으로 걷는다), 산책이 꺼져 있어도 값이 있으면 내려간다. 요청: 등록 때 비우면 없음, 수정 때 비우면 그대로,"
                        + " sheet_url 이 비었으면 지운다, 있으면 통째로 바꾼다. 걷는 동안은 계속 재생하므로"
                        + " play_mode·interval_seconds 는 저장·전달만 한다");
    }

    /** LUT-879: 산책 설정 문서 필드 (요청·응답·입장 스냅샷 공용 — 전부 선택) */
    static FieldDescriptor[] walkFields(String prefix) {
        return new FieldDescriptor[] {
            fieldWithPath(prefix + "walk")
                    .type(JsonFieldType.OBJECT)
                    .description(
                            "LUT-879 산책 설정 — 켠 NPC 만 걷는다. 요청: 등록 때 비우면 꺼짐(기본값), 수정 때 비우면 그대로, 있으면"
                                + " 통째로 바꾼다(빠진 값은 기본값). 어드민 응답: 늘 채워서 준다(저장한 적 없으면 기본값 +"
                                + " enabled:false). 입장 스냅샷: 켜져 있을 때만, 꺼져 있으면 null(걷지 않음). 켜진 설정에서"
                                + " MASK 인데 마스크 없음·쉬는 시간 최소 > 최대 400 150419, 마스크 비율 불일치 400 150420,"
                                + " 못 읽음 150109")
                    .optional(),
            fieldWithPath(prefix + "walk.enabled")
                    .type(JsonFieldType.BOOLEAN)
                    .description("산책 켬 (비우면 false)")
                    .optional(),
            fieldWithPath(prefix + "walk.range_type")
                    .type(JsonFieldType.STRING)
                    .description("RADIUS(집 위치 반경, 비우면 이것) | MASK(칠한 영역 마스크)")
                    .optional(),
            fieldWithPath(prefix + "walk.radius")
                    .type(JsonFieldType.NUMBER)
                    .description("집 위치(NPC 자리) 반경 (배경 원본 px 20~400, 비우면 90)")
                    .optional(),
            fieldWithPath(prefix + "walk.mask_url")
                    .type(JsonFieldType.STRING)
                    .description(
                            "range_type=MASK 일 때 돌아다닐 영역 마스크 PNG (이미지 업로드 kind=MASK, https, 배경과 같은"
                                    + " 비율)")
                    .optional(),
            fieldWithPath(prefix + "walk.speed")
                    .type(JsonFieldType.NUMBER)
                    .description("걷는 속도 (배경 px/초 5~150, 비우면 30)")
                    .optional(),
            fieldWithPath(prefix + "walk.rest_min_seconds")
                    .type(JsonFieldType.NUMBER)
                    .description("한 번 걷고 쉬는 시간 최소 (초 0~60, 비우면 4)")
                    .optional(),
            fieldWithPath(prefix + "walk.rest_max_seconds")
                    .type(JsonFieldType.NUMBER)
                    .description("한 번 걷고 쉬는 시간 최대 (초 1~120, 비우면 10, 최소 이상)")
                    .optional(),
            fieldWithPath(prefix + "walk.art_facing")
                    .type(JsonFieldType.STRING)
                    .description(
                            "설정한 그림(뒤집기 반영 후)이 보는 쪽 LEFT(비우면 이것) | RIGHT — 웹은 반대쪽으로 걸을 때만 그림을 뒤집는다")
                    .optional()
        };
    }

    private static FieldDescriptor[] motionFields(String name, String description) {
        return new FieldDescriptor[] {
            fieldWithPath(name).type(JsonFieldType.OBJECT).description(description).optional(),
            fieldWithPath(name + ".sheet_url")
                    .type(JsonFieldType.STRING)
                    .description(
                            "시트 URL — 층 이미지 업로드 kind=NPC_MOTION(PNG·WebP 5MB)이 발급한 주소만(앱이"
                                    + " crossOrigin 으로 불러온다)")
                    .optional(),
            fieldWithPath(name + ".frames")
                    .type(JsonFieldType.ARRAY)
                    .description("재생 순서대로 한 장씩 (1~120장, 칸은 시트 한 변 4096px 안)")
                    .optional(),
            fieldWithPath(name + ".frames[].x")
                    .type(JsonFieldType.NUMBER)
                    .description("시트 안 칸 왼쪽 (px)")
                    .optional(),
            fieldWithPath(name + ".frames[].y")
                    .type(JsonFieldType.NUMBER)
                    .description("시트 안 칸 위쪽 (px)")
                    .optional(),
            fieldWithPath(name + ".frames[].w")
                    .type(JsonFieldType.NUMBER)
                    .description("칸 폭 (px, 1 이상)")
                    .optional(),
            fieldWithPath(name + ".frames[].h")
                    .type(JsonFieldType.NUMBER)
                    .description("칸 높이 (px, 1 이상)")
                    .optional(),
            fieldWithPath(name + ".frames[].duration_ms")
                    .type(JsonFieldType.NUMBER)
                    .description("한 장 시간 (ms, 16~5000)")
                    .optional(),
            fieldWithPath(name + ".foot_x")
                    .type(JsonFieldType.NUMBER)
                    .description("칸 안 발 가운데 x (px, 0 ~ 칸 폭, 모든 장 공통)")
                    .optional(),
            fieldWithPath(name + ".foot_y")
                    .type(JsonFieldType.NUMBER)
                    .description("칸 안 발(그림 맨 아래 줄) y (px, content_top 초과 ~ 칸 높이)")
                    .optional(),
            fieldWithPath(name + ".content_top")
                    .type(JsonFieldType.NUMBER)
                    .description("칸 안 그림 맨 위 y (px, 모든 장 중 가장 높은 곳)")
                    .optional(),
            fieldWithPath(name + ".height")
                    .type(JsonFieldType.NUMBER)
                    .description("화면 그림 키 (아바타 좌표 px 24~200, 원형 썸네일 = 40, 비우면 64)")
                    .optional(),
            fieldWithPath(name + ".flip")
                    .type(JsonFieldType.BOOLEAN)
                    .description("좌우 뒤집기 (비우면 false)")
                    .optional(),
            fieldWithPath(name + ".play_mode")
                    .type(JsonFieldType.STRING)
                    .description(
                            "LOOP(계속 반복) / OCCASIONAL(첫 장으로 쉬다가 interval_seconds 마다 한 번, 비우면 이것)")
                    .optional(),
            fieldWithPath(name + ".interval_seconds")
                    .type(JsonFieldType.NUMBER)
                    .description("OCCASIONAL 쉬는 시간 (초, 1~60, 비우면 6)")
                    .optional()
        };
    }

    /** LUT-760: 입력 받기 설정 문서 필드 (응답·요청 공용 — 요청은 전부 선택) */
    static FieldDescriptor[] formFields(String prefix) {
        return new FieldDescriptor[] {
            fieldWithPath(prefix + "form")
                    .type(JsonFieldType.OBJECT)
                    .description(
                            "LUT-760 입력 받기 설정 (없으면 null = 안 받음). 등록 때 비우면 없음, 수정 때 비우면 그대로, 있으면 통째로"
                                + " 바꾼다. 켜진 설정은 버튼 문구 4개 언어 필수, 이메일 받기면 동의 문구 4개 언어 필수 + 로그인 유저만 받기"
                                + " 강제, 공개 방식이면 공개 영역 마스크 필수 — 어기면 400 150408, 마스크 비율 불일치 150409, 못"
                                + " 읽음 150109")
                    .optional(),
            fieldWithPath(prefix + "form.form_enabled")
                    .type(JsonFieldType.BOOLEAN)
                    .description("입력 받기 켬")
                    .optional(),
            fieldWithPath(prefix + "form.body_type")
                    .type(JsonFieldType.STRING)
                    .description("INPUT(한 줄) | TEXTAREA(여러 줄), 비우면 INPUT")
                    .optional(),
            fieldWithPath(prefix + "form.placeholder")
                    .type(JsonFieldType.STRING)
                    .description("안내 문구 (한국어, 100자)")
                    .optional(),
            fieldWithPath(prefix + "form.placeholder_en")
                    .type(JsonFieldType.STRING)
                    .description("안내 문구 (영어)")
                    .optional(),
            fieldWithPath(prefix + "form.placeholder_ja")
                    .type(JsonFieldType.STRING)
                    .description("안내 문구 (일본어)")
                    .optional(),
            fieldWithPath(prefix + "form.placeholder_zh")
                    .type(JsonFieldType.STRING)
                    .description("안내 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "form.placeholder_ar")
                    .type(JsonFieldType.STRING)
                    .description("안내 문구 (아랍어)")
                    .optional(),
            fieldWithPath(prefix + "form.max_length")
                    .type(JsonFieldType.NUMBER)
                    .description("본문 최대 글자 수 (1~500, 비우면 100)")
                    .optional(),
            fieldWithPath(prefix + "form.submit_label")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (한국어, 30자)")
                    .optional(),
            fieldWithPath(prefix + "form.submit_label_en")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (영어)")
                    .optional(),
            fieldWithPath(prefix + "form.submit_label_ja")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (일본어)")
                    .optional(),
            fieldWithPath(prefix + "form.submit_label_zh")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "form.submit_label_ar")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (아랍어)")
                    .optional(),
            fieldWithPath(prefix + "form.login_required")
                    .type(JsonFieldType.BOOLEAN)
                    .description("로그인 유저만 받기 (이메일 받기를 켜면 서버가 true 로 강제)")
                    .optional(),
            fieldWithPath(prefix + "form.email_enabled")
                    .type(JsonFieldType.BOOLEAN)
                    .description("이메일 칸 + 동의 체크박스")
                    .optional(),
            fieldWithPath(prefix + "form.consent_text")
                    .type(JsonFieldType.STRING)
                    .description("동의 문구 (한국어, 200자)")
                    .optional(),
            fieldWithPath(prefix + "form.consent_text_en")
                    .type(JsonFieldType.STRING)
                    .description("동의 문구 (영어)")
                    .optional(),
            fieldWithPath(prefix + "form.consent_text_ja")
                    .type(JsonFieldType.STRING)
                    .description("동의 문구 (일본어)")
                    .optional(),
            fieldWithPath(prefix + "form.consent_text_zh")
                    .type(JsonFieldType.STRING)
                    .description("동의 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath(prefix + "form.consent_text_ar")
                    .type(JsonFieldType.STRING)
                    .description("동의 문구 (아랍어)")
                    .optional(),
            fieldWithPath(prefix + "form.display_mode")
                    .type(JsonFieldType.STRING)
                    .description("NONE | TAG(쪽지) | FLOAT(떠오르는 글), 비우면 NONE")
                    .optional(),
            fieldWithPath(prefix + "form.display_mask_url")
                    .type(JsonFieldType.STRING)
                    .description("공개 영역 마스크 PNG (이미지 업로드 kind=MASK, 배경과 같은 비율)")
                    .optional()
        };
    }

    private static FieldDescriptor[] npcFieldsWithCard(String prefix) {
        List<FieldDescriptor> all = new ArrayList<>(List.of(npcFields(prefix)));
        all.addAll(List.of(cardFields(prefix)));
        all.addAll(List.of(formFields(prefix)));
        all.addAll(List.of(motionFields(prefix)));
        all.addAll(List.of(walkMotionFields(prefix)));
        all.addAll(List.of(walkFields(prefix)));
        return all.toArray(new FieldDescriptor[0]);
    }

    private static FieldDescriptor[] withEnvelope(FieldDescriptor... fields) {
        List<FieldDescriptor> all = new ArrayList<>();
        all.add(fieldWithPath("code").description("응답 코드"));
        all.add(fieldWithPath("message").description("응답 메시지"));
        all.addAll(List.of(fields));
        return all.toArray(new FieldDescriptor[0]);
    }

    private static FieldDescriptor[] requestNpcFields() {
        return new FieldDescriptor[] {
            fieldWithPath("name").description("이름 (한국어, 필수, 30자)"),
            fieldWithPath("name_en").description("이름 (영어, 필수)"),
            fieldWithPath("name_ja").description("이름 (일본어, 필수)"),
            fieldWithPath("name_zh")
                    .type(JsonFieldType.STRING)
                    .description("이름 (중국어(간체), 필수)")
                    .optional(),
            fieldWithPath("name_ar").description("이름 (아랍어, 필수)"),
            fieldWithPath("profile_image_url").description("프로필 이미지 URL (https)"),
            fieldWithPath("status_text").description("상태 문구 (선택, 비우면 표시 안 함)").optional(),
            fieldWithPath("status_text_en").description("상태 문구 (영어)").optional(),
            fieldWithPath("status_text_ja").description("상태 문구 (일본어)").optional(),
            fieldWithPath("status_text_zh")
                    .type(JsonFieldType.STRING)
                    .description("상태 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath("status_text_ar").description("상태 문구 (아랍어)").optional(),
            fieldWithPath("seat_x")
                    .description("자리 X (배경 원본 픽셀) — 배경 그림 밖이면 150403, 이동 불가 영역도 된다(LUT-746)"),
            fieldWithPath("seat_y").description("자리 Y"),
            fieldWithPath("lines").description("대사 목록 (1~50개)"),
            fieldWithPath("lines[].text").description("대사 (한국어) — 160자를 넘으면 150404 (언어마다 같은 상한)"),
            fieldWithPath("lines[].text_en").description("대사 (영어)"),
            fieldWithPath("lines[].text_ja").description("대사 (일본어)"),
            fieldWithPath("lines[].text_zh")
                    .type(JsonFieldType.STRING)
                    .description("대사 (중국어(간체))")
                    .optional(),
            fieldWithPath("lines[].text_ar").description("대사 (아랍어)"),
            fieldWithPath("is_public").description("공개"),
            fieldWithPath("sort_order").description("정렬 (비우면 0)").optional(),
            fieldWithPath("auto_bubble")
                    .description("LUT-732 자동 말풍선 — 등록 때 비우면 꺼짐, 수정 때 비우면 그대로")
                    .optional(),
            fieldWithPath("bubble_interval_seconds")
                    .description("대사 간격(초) 5~60 — 등록 때 비우면 10, 수정 때 비우면 그대로, 범위 밖 400")
                    .optional(),
            fieldWithPath("subscriber_only")
                    .type(JsonFieldType.BOOLEAN)
                    .description("LUT-882 구독자 전용 — 등록 때 비우면 꺼짐, 수정 때 비우면 그대로")
                    .optional(),
            fieldWithPath("locked_lines")
                    .type(JsonFieldType.ARRAY)
                    .description(
                            "LUT-882 구독자가 아닌 사람에게 보여 줄 대체 대사 (0~50개) — 등록 때 비우면 없음, 수정 때 비우면 그대로, 빈"
                                    + " 목록이면 비운다(서버 기본 문장이 쓰인다)")
                    .optional(),
            fieldWithPath("locked_lines[].text")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (한국어) — 160자를 넘으면 150404")
                    .optional(),
            fieldWithPath("locked_lines[].text_en")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (영어)")
                    .optional(),
            fieldWithPath("locked_lines[].text_ja")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (일본어)")
                    .optional(),
            fieldWithPath("locked_lines[].text_zh")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (중국어(간체))")
                    .optional(),
            fieldWithPath("locked_lines[].text_ar")
                    .type(JsonFieldType.STRING)
                    .description("대체 대사 (아랍어)")
                    .optional(),
            fieldWithPath("card")
                    .type(JsonFieldType.OBJECT)
                    .description(
                            "LUT-733 창 이미지·이동 링크 — 등록 때 비우면 없음, 수정 때 비우면 그대로, 있으면 통째로 바꾼다(이미지·링크가 다"
                                    + " 비면 지움). 대상 없음 150405 · 링크 형식 150406 · 기간 역전 150407")
                    .optional(),
            fieldWithPath("card.image_url")
                    .type(JsonFieldType.STRING)
                    .description("창 이미지 URL (https)")
                    .optional(),
            fieldWithPath("card.link").type(JsonFieldType.OBJECT).description("이동 링크").optional(),
            fieldWithPath("card.link.type")
                    .type(JsonFieldType.STRING)
                    .description("SHOP_ITEM · EVENT · SUBSCRIPTION · PATH")
                    .optional(),
            fieldWithPath("card.link.target_id")
                    .type(JsonFieldType.NUMBER)
                    .description("SHOP_ITEM(판매 중)·EVENT 대상 ID")
                    .optional(),
            fieldWithPath("card.link.path")
                    .type(JsonFieldType.STRING)
                    .description("PATH 앱 경로 (/ 로 시작)")
                    .optional(),
            fieldWithPath("card.link_label")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (한국어, 30자)")
                    .optional(),
            fieldWithPath("card.link_label_en")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (영어)")
                    .optional(),
            fieldWithPath("card.link_label_ja")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (일본어)")
                    .optional(),
            fieldWithPath("card.link_label_zh")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (중국어(간체))")
                    .optional(),
            fieldWithPath("card.link_label_ar")
                    .type(JsonFieldType.STRING)
                    .description("버튼 문구 (아랍어)")
                    .optional(),
            fieldWithPath("card.starts_on")
                    .type(JsonFieldType.STRING)
                    .description("노출 시작일 (KST)")
                    .optional(),
            fieldWithPath("card.ends_on")
                    .type(JsonFieldType.STRING)
                    .description("노출 종료일 (KST, 포함)")
                    .optional()
        };
    }

    private static FieldDescriptor[] requestNpcFieldsWithForm() {
        List<FieldDescriptor> all = new ArrayList<>(List.of(requestNpcFields()));
        all.addAll(List.of(formFields("")));
        all.addAll(List.of(motionFields("")));
        all.addAll(List.of(walkMotionFields("")));
        all.addAll(List.of(walkFields("")));
        return all.toArray(new FieldDescriptor[0]);
    }

    @Test
    @DisplayName("GET·POST /api/internal/tower/floors/{floorId}/npcs : 층별 목록·등록")
    void listAndCreate() throws Exception {
        when(npcService.list(10L)).thenReturn(List.of(response()));
        when(npcService.create(eq(10L), any(TowerNpcAdminRequest.class))).thenReturn(response());

        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                "/api/internal/tower/floors/{floorId}/npcs", 10L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value[0].name").value("탑지기"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-tower-npcs-list",
                                ResourceSnippetParameters.builder()
                                        .tag("Tower - Admin Internal")
                                        .description("층 NPC 목록 (LUT-693)"),
                                pathParameters(parameterWithName("floorId").description("층 ID")),
                                responseFields(withEnvelope(npcFieldsWithCard("value[].")))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value.lines[0].text").value("어서 와"))
                .andExpect(jsonPath("$.value.form.display_mode").value("TAG"))
                .andExpect(jsonPath("$.value.motion.sheet_url").value(SHEET_IDLE))
                .andExpect(jsonPath("$.value.walk_motion.sheet_url").value(SHEET_WALK))
                .andExpect(jsonPath("$.value.walk_motion.frames[1].duration_ms").value(96))
                .andExpect(jsonPath("$.value.walk.enabled").value(true))
                .andExpect(jsonPath("$.value.walk.range_type").value("MASK"))
                .andExpect(jsonPath("$.value.walk.radius").value(120))
                .andExpect(jsonPath("$.value.walk.mask_url").value(WALK_MASK))
                .andExpect(jsonPath("$.value.walk.speed").value(40))
                .andExpect(jsonPath("$.value.walk.rest_min_seconds").value(3))
                .andExpect(jsonPath("$.value.walk.rest_max_seconds").value(8))
                .andExpect(jsonPath("$.value.walk.art_facing").value("RIGHT"))
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-tower-npcs-create",
                                ResourceSnippetParameters.builder()
                                        .tag("Tower - Admin Internal")
                                        .description(
                                                "층 NPC 등록 (LUT-693) — 층당 인원 제한 없음(LUT-836), 자동"
                                                        + " 말풍선(LUT-732)·창 이미지·이동 링크(LUT-733)·걷는"
                                                        + " 그림·산책 설정(LUT-879)"),
                                pathParameters(parameterWithName("floorId").description("층 ID")),
                                requestFields(requestNpcFieldsWithForm()),
                                responseFields(withEnvelope(npcFieldsWithCard("value.")))));
    }

    @Test
    @DisplayName("PUT·DELETE : 수정·삭제 · 거부는 400 + 1504xx, 없음 404 · @Valid 위반(대사 없음·http) 400")
    void updateDeleteRejected() throws Exception {
        when(npcService.update(eq(10L), eq(3L), any(TowerNpcAdminRequest.class)))
                .thenReturn(response());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(
                                        "/api/internal/tower/floors/{floorId}/npcs/{npcId}",
                                        10L,
                                        3L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isOk())
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-tower-npcs-update",
                                ResourceSnippetParameters.builder()
                                        .tag("Tower - Admin Internal")
                                        .description(
                                                "층 NPC 수정 (LUT-693) — 자동 말풍선"
                                                        + " 값·card·walk_motion·walk 가 없으면 그대로 둔다"),
                                pathParameters(
                                        parameterWithName("floorId").description("층 ID"),
                                        parameterWithName("npcId").description("NPC ID")),
                                responseFields(withEnvelope(npcFieldsWithCard("value.")))));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.delete(
                                "/api/internal/tower/floors/{floorId}/npcs/{npcId}", 10L, 3L))
                .andExpect(status().isOk())
                .andDo(
                        MockMvcRestDocumentationWrapper.document(
                                "internal-tower-npcs-delete",
                                ResourceSnippetParameters.builder()
                                        .tag("Tower - Admin Internal")
                                        .description("층 NPC 삭제 (LUT-693)"),
                                pathParameters(
                                        parameterWithName("floorId").description("층 ID"),
                                        parameterWithName("npcId").description("NPC ID"))));
        verify(npcService).delete(10L, 3L);

        // LUT-760: 입력 받기 설정 오류
        when(npcService.create(eq(10L), any(TowerNpcAdminRequest.class)))
                .thenThrow(TowerNpcException.formInvalid());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("150408"));
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY.replace("\"max_length\":100", "\"max_length\":501")))
                .andExpect(status().isBadRequest());

        when(npcService.list(11L)).thenThrow(TowerNpcException.notFound());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.get(
                                "/api/internal/tower/floors/{floorId}/npcs", 11L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("150401"));

        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY.replaceAll("\"lines\":\\[.*?\\]", "\"lines\":[]")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY.replace("https://cdn/npc.png", "http://x/npc.png")))
                .andExpect(status().isBadRequest());
        // LUT-732: 자동 말풍선 간격은 5~60초
        for (String interval : new String[] {"4", "61"}) {
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(
                                            "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            BODY.replace(
                                                    "\"bubble_interval_seconds\":8",
                                                    "\"bubble_interval_seconds\":" + interval)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName(
            "LUT-879 산책 설정: 범위 밖 숫자·모르는 enum·http 마스크는 요청 검증 400 · 관계 오류는 400 150419·150420 · 구"
                    + " 어드민 요청(walk·walk_motion 없음)은 그대로 받는다")
    void walkRejected() throws Exception {
        when(npcService.create(eq(10L), any(TowerNpcAdminRequest.class))).thenReturn(response());
        String[][] invalid = {
            {"\"radius\":120", "\"radius\":19"},
            {"\"radius\":120", "\"radius\":401"},
            {"\"speed\":40", "\"speed\":4"},
            {"\"speed\":40", "\"speed\":151"},
            {"\"rest_min_seconds\":3", "\"rest_min_seconds\":-1"},
            {"\"rest_min_seconds\":3", "\"rest_min_seconds\":61"},
            {"\"rest_max_seconds\":8", "\"rest_max_seconds\":0"},
            {"\"rest_max_seconds\":8", "\"rest_max_seconds\":121"},
            {"\"range_type\":\"MASK\"", "\"range_type\":\"CIRCLE\""},
            {"\"art_facing\":\"RIGHT\"", "\"art_facing\":\"UP\""},
            {"https://cdn/tower/mask/walk.png", "http://cdn/tower/mask/walk.png"},
            // 걷는 그림도 motion 과 같은 요청 검증
            {"\"foot_x\":120", "\"foot_x\":4097"}
        };
        for (String[] pair : invalid) {
            org.assertj.core.api.Assertions.assertThat(BODY).contains(pair[0]);
            mockMvc.perform(
                            RestDocumentationRequestBuilders.post(
                                            "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(BODY.replace(pair[0], pair[1])))
                    .andExpect(status().isBadRequest());
        }
        verify(npcService, org.mockito.Mockito.never())
                .create(eq(10L), any(TowerNpcAdminRequest.class));

        // 구 어드민 — walk·walk_motion 을 보내지 않는다
        String legacy = BODY.substring(0, BODY.indexOf(",\"walk_motion\"")) + "}";
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(legacy))
                .andExpect(status().isOk());
        org.mockito.ArgumentCaptor<TowerNpcAdminRequest> sent =
                org.mockito.ArgumentCaptor.forClass(TowerNpcAdminRequest.class);
        verify(npcService).create(eq(10L), sent.capture());
        org.assertj.core.api.Assertions.assertThat(sent.getValue().walk()).isNull();
        org.assertj.core.api.Assertions.assertThat(sent.getValue().walkMotion()).isNull();
        org.assertj.core.api.Assertions.assertThat(sent.getValue().motion()).isNotNull();

        // 새 어드민 — 그대로 읽는다
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isOk());
        verify(npcService, org.mockito.Mockito.times(2)).create(eq(10L), sent.capture());
        TowerNpcAdminRequest full = sent.getValue();
        org.assertj.core.api.Assertions.assertThat(full.walk().enabledOrFalse()).isTrue();
        org.assertj.core.api.Assertions.assertThat(full.walk().maskUrl())
                .isEqualTo("https://cdn/tower/mask/walk.png");
        org.assertj.core.api.Assertions.assertThat(full.walk().restMaxSeconds()).isEqualTo(8);
        org.assertj.core.api.Assertions.assertThat(full.walkMotion().sheetUrl())
                .isEqualTo("https://cdn/tower/npc-motion/cat-walk.webp");
        org.assertj.core.api.Assertions.assertThat(full.walkMotion().frames()).hasSize(2);

        when(npcService.create(eq(10L), any(TowerNpcAdminRequest.class)))
                .thenThrow(TowerNpcException.walkInvalid());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.post(
                                        "/api/internal/tower/floors/{floorId}/npcs", 10L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("150419"));
        when(npcService.update(eq(10L), eq(3L), any(TowerNpcAdminRequest.class)))
                .thenThrow(TowerNpcException.walkMaskAspectMismatch());
        mockMvc.perform(
                        RestDocumentationRequestBuilders.put(
                                        "/api/internal/tower/floors/{floorId}/npcs/{npcId}",
                                        10L,
                                        3L)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("150420"));
    }
}
