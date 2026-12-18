package io.pinkspider.leveluptogethermvp.guildservice.application.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** LUT-962: 어드민의 길드 추가 정원 설정 거절. 문구에 숫자를 넣어 어드민 화면이 문구만 보여 줘도 까닭을 알 수 있게 한다. */
public class GuildCapacityException extends GuildException {

    /** 길드가 없다 — 404 */
    public static final String GUILD_NOT_FOUND = "040101";

    /** 추가 정원이 비었거나 범위(0 ~ 상한) 밖이다 — 400 */
    public static final String EXTRA_OUT_OF_RANGE = "040102";

    /** 그 추가 정원으로는 정원이 지금 활성 길드원 수보다 작아진다 — 400 */
    public static final String BELOW_MEMBER_COUNT = "040103";

    public static final String KEY_GUILD_NOT_FOUND = "error.guild.not_found";
    public static final String KEY_EXTRA_OUT_OF_RANGE =
            "error.guild.extra_max_members.out_of_range";
    public static final String KEY_BELOW_MEMBER_COUNT =
            "error.guild.extra_max_members.below_member_count";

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
}
