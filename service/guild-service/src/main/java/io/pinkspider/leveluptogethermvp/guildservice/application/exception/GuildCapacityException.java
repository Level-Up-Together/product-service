package io.pinkspider.leveluptogethermvp.guildservice.application.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 길드 정원에 걸린 거절 — 어드민의 추가 정원 설정(040101~040103)과 가입·초대의 정원 초과(040104).
 *
 * <p>LUT-962: 추가 정원 설정 거절은 문구에 숫자를 넣어 어드민 화면이 문구만 보여 줘도 까닭을 알 수 있게 한다.
 *
 * <p>LUT-1005: 정원 초과는 예전에 한국어 문구를 박은 {@code IllegalStateException} 이라 플랫폼이 그 문구를 그대로 내보냈고(400
 * {@code 000710}), 다른 언어 화면에도 한국어가 보였다. 이 예외로 바꿔 요청 언어 문구가 나가게 한다 — 상태 코드는 400 그대로다.
 */
public class GuildCapacityException extends GuildException {

    /** 길드가 없다 — 404 */
    public static final String GUILD_NOT_FOUND = "040101";

    /** 추가 정원이 비었거나 범위(0 ~ 상한) 밖이다 — 400 */
    public static final String EXTRA_OUT_OF_RANGE = "040102";

    /** 그 추가 정원으로는 정원이 지금 활성 길드원 수보다 작아진다 — 400 */
    public static final String BELOW_MEMBER_COUNT = "040103";

    /** 길드 인원이 정원에 찼다 — 가입 신청·가입 승인·초대·초대 수락·초대 링크 합류를 거절한다 — 400 */
    public static final String GUILD_FULL = "040104";

    public static final String KEY_GUILD_NOT_FOUND = "error.guild.not_found";
    public static final String KEY_EXTRA_OUT_OF_RANGE =
            "error.guild.extra_max_members.out_of_range";
    public static final String KEY_BELOW_MEMBER_COUNT =
            "error.guild.extra_max_members.below_member_count";
    public static final String KEY_GUILD_FULL = "error.guild.full";

    /** 추가 정원의 하한 */
    public static final int MIN_EXTRA_MAX_MEMBERS = 0;

    private GuildCapacityException(
            String code, String messageKey, HttpStatus status, Object[] args, Object detail) {
        super(code, messageKey, status, args, detail);
    }

    public static GuildCapacityException guildNotFound() {
        return new GuildCapacityException(
                GUILD_NOT_FOUND, KEY_GUILD_NOT_FOUND, HttpStatus.NOT_FOUND, null, null);
    }

    /** 문구 {0} = 하한, {1} = 상한. {@code value} = {min_extra_max_members, max_extra_max_members} */
    public static GuildCapacityException extraOutOfRange(int max) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("min_extra_max_members", MIN_EXTRA_MAX_MEMBERS);
        detail.put("max_extra_max_members", max);
        return new GuildCapacityException(
                EXTRA_OUT_OF_RANGE,
                KEY_EXTRA_OUT_OF_RANGE,
                HttpStatus.BAD_REQUEST,
                new Object[] {String.valueOf(MIN_EXTRA_MAX_MEMBERS), String.valueOf(max)},
                detail);
    }

    /**
     * 문구 {0} = 지금 활성 길드원 수, {1} = 요청대로면 되는 정원, {2} = 받아들일 수 있는 가장 작은 추가 정원. {@code value} =
     * {current_member_count, level_max_members, requested_max_members, min_extra_max_members}
     *
     * @param memberCount 지금 활성 길드원 수
     * @param levelMaxMembers 지금 길드 레벨의 레벨 정원
     * @param requestedExtraMaxMembers 요청한 추가 정원
     */
    public static GuildCapacityException belowMemberCount(
            int memberCount, int levelMaxMembers, int requestedExtraMaxMembers) {
        int requestedMaxMembers = levelMaxMembers + requestedExtraMaxMembers;
        int minExtraMaxMembers = memberCount - levelMaxMembers;
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("current_member_count", memberCount);
        detail.put("level_max_members", levelMaxMembers);
        detail.put("requested_max_members", requestedMaxMembers);
        detail.put("min_extra_max_members", minExtraMaxMembers);
        return new GuildCapacityException(
                BELOW_MEMBER_COUNT,
                KEY_BELOW_MEMBER_COUNT,
                HttpStatus.BAD_REQUEST,
                new Object[] {
                    String.valueOf(memberCount),
                    String.valueOf(requestedMaxMembers),
                    String.valueOf(minExtraMaxMembers)
                },
                detail);
    }

    /**
     * 길드 인원이 정원에 찼다. 문구 인자·{@code value} 없음 — 화면은 문구만 보여 준다.
     *
     * <p>이 예외는 guildservice 패키지 컨트롤러에서 나갈 때만 400 이다({@code GuildExceptionHandler} 가 그 패키지 한정). 다른
     * 패키지의 컨트롤러가 정원 검사에 닿는 길을 새로 만들면 플랫폼이 500 으로 낸다 — 그 컨트롤러 쪽에서 받아 줄 것.
     */
    public static GuildCapacityException guildFull() {
        return new GuildCapacityException(
                GUILD_FULL, KEY_GUILD_FULL, HttpStatus.BAD_REQUEST, null, null);
    }
}
