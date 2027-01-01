# Event-Driven 이벤트 흐름

서비스 간 비동기 통신을 위한 `ApplicationEvent` + `@TransactionalEventListener(AFTER_COMMIT)` 흐름 정리.
이벤트 레코드는 대부분 platform kernel `io.pinkspider.global.event`, 서비스 로컬 이벤트는 표에 (로컬)로 표기. 2027-01-01(`main`, v1.2.2) 코드 기준.

> **자동 피드 생성 축소 (QA-35)**: 칭호 획득/업적 달성/길드 가입/친구 추가/연속 출석 피드는 비활성화(`FeedProjectionEventListener` 핸들러가 로그만 남김). 레벨업/길드 레벨업 피드는 **10단위 마일스톤**(Lv 10, 20, 30…)에서만 생성. 길드 창설 피드는 **공개 길드만** (LUT-517).

> 알림 생성 이후의 저장/실시간/푸시 처리 흐름은 CLAUDE.md **"알림/푸시 파이프라인"** 섹션 참조.

## 이벤트 매핑 테이블

| 발행 서비스                       | 이벤트                                | 수신 리스너                               | 처리 내용                                   |
|------------------------------|------------------------------------|--------------------------------------|-----------------------------------------|
| `GuildService`·`GuildMemberService`·`GuildInvitationService` | `GuildJoinedEvent` | `AchievementEventListener` | 길드 가입 업적 체크(`GUILD_SERVICE`). 발행 = 창설·공개 가입·가입 승인·초대·초대 링크 참여의 바로 가입(`addActiveMember` — 공개 + 승인 가입 길드는 링크로 와도 가입 승인 때)·초대 수락 |
| 〃                            | `GuildJoinedEvent`                 | `FeedProjectionEventListener`        | 스킵 — 길드 가입 피드 비활성화 (QA-35)               |
| 〃                            | `GuildJoinedEvent`                 | `UserStatsCounterEventListener`      | guildJoinCount 를 distinct 가입 길드 수로 sync + 업적 체크(`USER_STATS`) (LUT-418) |
| 〃                            | `GuildJoinedEvent`                 | `GuildMissionEventListener` (mission) | 진행 중(OPEN·IN_PROGRESS) **고정** 길드 미션에만 자동 참여 — 일반 길드 미션 제외 (LUT-518) |
| GuildService                 | `GuildMasterAssignedEvent`         | `AchievementEventListener`           | 길드 창설 시 마스터 업적 체크(`GUILD_SERVICE`)          |
| GuildMasterSuccessionService | `GuildMasterAssignedEvent`         | `AchievementEventListener`           | 자동 승계로 마스터가 된 유저의 마스터 업적 체크 (직접 위임 `transferMaster` 는 발행하지 않는다) |
| GuildService                 | `GuildCreatedEvent`                | `FeedProjectionEventListener`        | 길드 창설 피드 생성 — 비공개 길드는 스킵 (LUT-517)       |
| GuildInvitationService       | `GuildInvitationEvent`             | `NotificationEventListener`          | 초대 알림 (초대 대상) — 양방향 차단 시 스킵              |
| GuildExperienceService       | `GuildLevelUpEvent`                | `FeedProjectionEventListener`        | 길드 레벨업 피드 생성 — 10단위 마일스톤만                 |
| FriendService                | `FriendRequestAcceptedEvent`       | `NotificationEventListener`          | 친구 수락 알림 (요청자에게)                         |
| FriendService                | `FriendRequestAcceptedEvent`       | `FeedProjectionEventListener`        | 스킵 — 친구 추가 피드 비활성화 (QA-35)               |
| FriendService                | `FriendRequestAcceptedEvent`       | `UserStatsCounterEventListener`      | friendCount 증가 (양쪽) + 업적 체크(`FRIEND_SERVICE`) |
| FriendService                | `FriendRemovedEvent`               | `UserStatsCounterEventListener`      | friendCount 감소 (양쪽). 발행 = 친구 삭제 + 친구였던 상대 차단 시 (LUT-367) |
| FriendService                | `FriendRequestEvent`               | `NotificationEventListener`          | 친구 요청 알림 (요청 대상에게). 상대가 나를 차단한 경우(shadow block) 미발행 (LUT-383) |
| — (발행처 없음)                  | `FriendRequestRejectedEvent`       | `NotificationEventListener`          | 핸들러만 잔존 — 거절은 요청자에게 알리지 않음 (LUT-396)       |
| FriendService                | `FriendRequestProcessedEvent`      | `NotificationEventListener`          | 수락·거절 시 처리 완료된 FRIEND_REQUEST 알림 삭제        |
| TitleService                 | `TitleAcquiredEvent`               | `NotificationEventListener`          | 칭호 획득 알림 (신규 획득 + notify 시에만) — 칭호 이름은 받는 사람 언어의 어드민 등록 이름 |
| TitleService                 | `TitleAcquiredEvent`               | `FeedProjectionEventListener`        | 스킵 — 칭호 획득 피드 비활성화 (QA-35)               |
| AchievementService           | `AchievementCompletedEvent`        | `NotificationEventListener`          | 업적 달성 알림 — 숨김 업적은 미발행. 업적 이름은 받는 사람 언어의 어드민 등록 이름 |
| AchievementService           | `AchievementCompletedEvent`        | `FeedProjectionEventListener`        | 스킵 — 업적 달성 피드 비활성화 (QA-35)               |
| TitleService                 | `TitleEquippedEvent`               | `FeedProjectionEventListener`        | 칭호 장착/해제 시 내 피드 칭호 일괄 업데이트                |
| TitleService                 | `TitleEquippedEvent`               | `HomeCacheEvictListener`             | `todayPlayers`·`todayPlayersByCategory`·`seasonMvpData` 무효화 (LUT-427) |
| UserExperienceService·AttendanceService | `AchievementCheckRequestedEvent` (로컬) | `AchievementEventListener`  | 커밋 후 업적 체크 — 경험치 `USER_EXPERIENCE`(+카테고리 `USER_CATEGORY_EXPERIENCE`), 출석 `USER_STATS` (QA-178) |
| LikeGivenService | `AchievementCheckRequestedEvent` (로컬) | `AchievementEventListener`  | 좋아요 주기 +1 된 요청만 커밋 후 `USER_STATS` 업적 체크(`givenLikeCount`) — feed 트랜잭션 안에서 불려도 gamification 커밋 뒤, 백필은 발행 안 함 (LUT-890) |
| SubscriptionStipendTxService | `SubscriptionStipendGrantedEvent`  | `NotificationEventListener`          | 구독 데일리 스티펜드 지급 알림 — referenceId=지급일 epochDay 로 하루 1회 dedup (LUT-489) |
| PracticeShieldNotifyTxService | `PracticeShieldUsedEvent`         | `NotificationEventListener`          | 연속 실천 방어권 사용 알림 — 방어된 다음 날 아침(유저 로컬)에 방어권 배치가 발행, referenceId=방어된 날 epochDay 로 하루 1회 dedup (LUT-924) |
| UserItemService·ItemGrantAdminService·ShopGiftRevokeService | `ItemEquippedEvent` | `HomeCacheEvictListener` | 아이템 장착/해제(+장착 중 아이템 관리자 회수·선물 회수 LUT-887) 시 MVP·시즌 캐시 무효화 (LUT-427) |
| UserItemService·ItemGrantAdminService·ShopGiftRevokeService | `ItemEquippedEvent` | `TowerAvatarChangeListener.onItemEquipped` (tower) | 탑에 있으면 아바타(장착 아이템)를 다시 채우고 같은 방에 `ENTER`. `fallbackExecution = true` (LUT-737) |
| ShopService                  | `ShopItemPurchasedEvent`           | `NotificationEventListener`          | 아이템 구매 알림 `ITEM_PURCHASED` — 수신자 locale 아이템명 (LUT-410) |
| AvatarPurchaseTxService      | `AvatarPartPurchasedEvent`         | `NotificationEventListener`          | 아바타 상점 구매 알림 `AVATAR_PART_PURCHASED` — 받는 사람 언어의 이름, `referenceId` = 구매 기록 ID, 누르면 받는 사람 프로필의 내 아바타 탭(`/profile/{userId}?tab=avatar`) |
| (아직 없음 — 운영 지급이 낸다) | `AvatarPartGrantedEvent`           | `NotificationEventListener`          | 사지 않고 받은 아바타 부위 하나의 알림 `AVATAR_PART_GRANTED` — `referenceId` = 부위 ID, 리스너는 `fallbackExecution` |
| AvatarLevelRewardTxService   | `AvatarLevelRewardGrantedEvent`(product `global/avatar/event`) | `NotificationEventListener` | 아바타 레벨 보상 알림 `AVATAR_PART_GRANTED` — **한 번의 레벨업에 한 건**(대표 부위 이름 + 함께 받은 다른 부위 수 "외 N개"), `referenceId` = 대표 부위 ID, 리스너는 `fallbackExecution`. 읽을 때 채우기·이미 넘은 유저 채우기는 내지 않는다 |
| SeasonRewardProcessorService | `SeasonRewardItemGrantedEvent`     | `NotificationEventListener`          | 시즌 보상 아이템 알림 `SEASON_REWARD_ITEM` — 신규 지급 시에만 (LUT-410) |
| ItemGrantAdminService        | `ItemGrantedByAdminEvent`          | `NotificationEventListener`          | 관리자 수동 지급 알림 `ITEM_GRANTED` (LUT-472)        |
| ShopGiftTxService            | `ShopGiftReceivedEvent`            | `NotificationEventListener`          | 선물 도착 알림 `GIFT_RECEIVED` — 받는 사람에게, referenceId = 선물 ID, 보낸 사람 닉네임·수신자 locale 아이템명·메시지 (LUT-887) |
| ShopGiftRevokeService        | `ShopGiftRevokedEvent`             | `NotificationEventListener`          | 선물 회수 알림 `GIFT_REVOKED` — 선물에 쓴 핑크의 원 결제 환불로 받는 사람 인벤토리에서 회수 (LUT-887). 장착 중이었으면 `ItemEquippedEvent(false)` 도 낸다 |
| LevelRewardItemService       | `LevelRewardItemGrantedEvent`      | `NotificationEventListener`          | 가입 직후 성장의 새싹 지급 알림 `ITEM_GRANTED` — 이미 보유면 미발행 (LUT-593 → LUT-607, 이벤트 이름은 그때 그대로) |
| ItemPushDispatchService      | `EquippedItemPushDueEvent`         | `NotificationEventListener`          | 장착 아이템 푸시 `EQUIPPED_ITEM_PUSH` — 유저별 트랜잭션 커밋 후 발송, 제목=아이템명·본문=대사(`{nickname}` 치환) (LUT-516/573) |
| UserExperienceService        | `UserLevelUpEvent`                 | `FeedProjectionEventListener`        | 레벨업 피드 생성 — 10단위 마일스톤만                    |
| UserExperienceService        | `UserLevelUpEvent`                 | `UserLevelUpProfileSyncListener`     | 프로필 캐시 evict + `UserProfileChangedEvent` 재발행(레벨 스냅샷 동기화) |
| UserExperienceService        | `UserLevelUpEvent`                 | `NotificationEventListener`          | 레벨업 알림 — 여러 레벨 동시 상승 시 최종 레벨 1건 (LUT-301) |
| UserExperienceService        | `UserLevelUpEvent`                 | `HomeCacheEvictListener`             | `todayPlayers`·`todayPlayersByCategory` 무효화      |
| UserExperienceService        | `GuildCreationEligibleEvent`       | `NotificationEventListener`          | 레벨 2 도달(이전 <2) 시 길드 창설 가능 알림 — 문구 레벨은 `event.level()` (LUT-626) |
| AttendanceService            | `AttendanceStreakEvent`            | `FeedProjectionEventListener`        | 스킵 — 연속 출석 피드 비활성화 (QA-35). 발행은 7·14·30·60·90일 |
| MissionService               | `MissionStateChangedEvent`         | `MissionStateHistoryEventListener`   | 미션 상태 이력 저장 (생성·모집·시작·완료·취소)              |
| MissionService               | `MissionDeletedEvent`              | `MissionFeedEventListener`           | 로그만 — 소프트 삭제 시 피드 유지                      |
| RegularMissionExecutionStrategy·DailyMissionInstanceService | `MissionFeedImageChangedEvent` | `MissionFeedEventListener` | 수행 기록 이미지 → 피드 이미지 동기화 (QA-53) |
| 〃                            | `MissionFeedNoteChangedEvent`      | `MissionFeedEventListener`           | 수행 기록 노트 → 피드 description 동기화             |
| 〃 · MissionExecutionCancelTxService | `MissionFeedUnsharedEvent`  | `MissionFeedEventListener`           | 피드 공유 취소 → 피드 삭제. 완료한 수행을 취소할 때도 낸다 (LUT-860) |
| GuildMemberService·GuildInvitationService | `GuildMemberJoinedChatNotifyEvent` | `ChatEventListener`         | 채팅방 입장 알림                               |
| GuildMemberService           | `GuildMemberLeftChatNotifyEvent`   | `ChatEventListener`                  | 단체채팅 '길드를 떠났습니다' 메시지 — 직접 나갈 때(`leaveGuild`)만. 회원 탈퇴 정리(마스터 승계 포함)에서는 내지 않는다 — 탈퇴한 유저의 정보는 길드원에게 알리지 않는다(LUT-972: 예전엔 익명화된 닉네임으로 `탈퇴한 사용자님이 길드를 떠났습니다.` 가 쌓였다) |
| GuildMemberService           | `GuildMemberKickedChatNotifyEvent` | `ChatEventListener`                  | 채팅방 추방 알림                               |
| Oauth2Service·TestLoginService | `UserSignedUpEvent`              | `UserSignedUpEventListener`          | 기본 칭호 부여·장착 + 기본 아이템 지급 (LUT-296) + 성장의 새싹 지급 (LUT-607) |
| MyPageService·UserLevelUpProfileSyncListener | `UserProfileChangedEvent` | `*ProfileSnapshotEventListener` (x4) | 비정규화 프로필 동기화 — chat·guild 닉네임 / feed 닉네임·이미지·**공개 국가**(LUT-904) / mission 댓글 닉네임·이미지·레벨. 국기 설정(`PUT /api/v1/mypage/country`)도 이 이벤트를 낸다 — 발행하는 쪽은 늘 지금 공개 국가(`countryCode`, 표시를 켠 경우에만 코드)를 싣는다 |
| MyPageService·UserLevelUpProfileSyncListener | `UserProfileChangedEvent` | `TowerAvatarChangeListener.onProfileChanged` | LUT-904: 탑에 있으면 아바타(닉네임·사진·레벨·공개 국가)를 다시 채워 같은 방에 `ENTER`(업서트). `fallbackExecution = true` |
| MyPageService·UserLevelUpProfileSyncListener | `UserProfileChangedEvent` | `HomeCacheEvictListener.handleProfileChanged` | LUT-905: 닉네임·사진·공개 국가가 실리는 홈 MVP(`todayPlayers*`)·시즌 MVP(`seasonMvpData`) 캐시를 비운다. `fallbackExecution = true` |
| MyPageService                | `UserWithdrawnEvent`               | `UserWithdrawnEventListener` (guild) | 회원 탈퇴 시 길드 멤버십 정리 — 마스터는 승계/해체 (LUT-287, 승계 대상자는 자동 승계와 같은 기준 — `GuildMasterSuccessionService.succeedOnWithdrawal`). 정리 중 `GuildMemberRemovedEvent` 재발행. 어드민 즉시 탈퇴도 같은 경로 (LUT-584) |
| MyPageService                | `UserWithdrawnEvent`               | `ChatEventListener`                  | 전 길드 DM 대화방 비활성화 + 단체 채팅 참여 정리 (LUT-287, LUT-471) |
| MyPageService                | `UserWithdrawnEvent`               | `AvatarUserWithdrawnListener` (gamification) | 회원 탈퇴 시 아바타 구성(아바타 행·입은 부위) 삭제 — 가진 부위·구매 기록은 남긴다. 커밋 뒤 콜백 안이라 삭제는 `REQUIRES_NEW`, 실패는 삼킨다 |
| GuildMemberService·GuildService | `GuildMemberRemovedEvent`       | `ChatEventListener`                  | 해당 길드 DM 대화방 비활성화 + 단체 채팅 참여 정리 (LUT-287, LUT-471). 발행 = 탈퇴·추방·회원 탈퇴 정리·길드 해체(마스터, QA-213) |
| 〃                            | `GuildMemberRemovedEvent`          | `GuildMissionEventListener` (mission) | 해당 길드 미션 참여 철회                          |
| FeedCommandService           | `FeedLikedEvent`                   | `UserStatsCounterEventListener`      | likesReceived 증가 + 업적 체크(`FEED_SERVICE`)    |
| FeedCommandService           | `FeedUnlikedEvent`                 | `UserStatsCounterEventListener`      | likesReceived 감소                        |
| MissionAutoCompleteScheduler | `MissionAutoEndWarningEvent`       | `NotificationEventListener`          | 자동종료 경고 — 시작 후 180·230분 FIRST/FINAL 2단계 (dedup) |
| MissionAutoCompleteScheduler·MissionExecutionService | `MissionAutoEndedEvent` | `NotificationEventListener` | 목표시간 도달 자동 종료 알림 `MISSION_AUTO_ENDED` — 스케줄러 (LUT-510) + 클라이언트 `autoEnded=true` 완료 (LUT-551) |
| RegularMissionExecutionStrategy·DailyMissionInstanceService | `MissionExecutionStartedEvent` | `TowerMissionEventListener` (tower) | 수행(타이머) 시작 → 탑에 있으면 미션 중 + 같은 방 `USER_STATE` 브로드캐스트(공개 미션만 미션명), 없으면 "탑 자동 착석" 설정이 켜진 유저 자동 착석 (LUT-632) |
| MissionCompletionSaga(완료)·MissionAutoCompleteScheduler(4시간)·strategy/instance skip(취소) | `MissionExecutionEndedEvent` | `TowerMissionEventListener` (tower) | 수행 종료 → 완료면 `MISSION_COMPLETED`(10초 응원 창) 브로드캐스트, 자동 착석자·연결 끊긴 유저 퇴장, 연결된 유저 휴식 중. 자정 MISSED 는 `TowerSeatReconcileScheduler` 가 대조 (LUT-632) |
| UserExperienceService | `UserLevelUpEvent` | `TowerLevelChangeListener` (tower) | 탑에 있는 유저(자리 유지·자동 착석 포함)면 presence 레벨 갱신 + 같은 방에 `LEVEL` 브로드캐스트(머리 위 이름표, LUT-631) |
| UserExperienceService | `UserLevelUpEvent` | `TowerFloorUnlockListener` (tower) | 공개 층 중 "이전 레벨 < 입장 레벨 ≤ 새 레벨"(제한 없는 층 제외)이면 가장 높은 층 1건으로 `TowerFloorUnlockedEvent` 재발행 (LUT-634) |
| UserExperienceService | `UserLevelUpEvent` | `AvatarLevelRewardListener` (gamification) | 아바타 레벨 보상 — 판매 중인 레벨 획득 부위 중 획득 레벨 ≤ 새 레벨이고 안 가진 것을 모두 준다(한 번에 여러 레벨이 올라도). 커밋 뒤 콜백 안이라 지급은 `REQUIRES_NEW`, 실패는 삼킨다 |
| TowerFloorUnlockListener | `TowerFloorUnlockedEvent` | `NotificationEventListener` (fallbackExecution) | `TOWER_FLOOR_UNLOCKED` 알림 — referenceId=층 번호 dedup, 장소명 수신자 locale, 링크 `/tower/{n}` (LUT-634) |
| TowerEntryService.enter | `TowerFloorFirstEnteredEvent` | `AchievementEventListener` (gamification) | 층 첫 입장(`tower_floor_visit` 1행) → `TOWER_SERVICE` 업적 재판정(visitedFloorCount·highestVisitedFloor), 보상 칭호는 `TitleAcquiredEvent` 흐름 (LUT-634) |
| MissionReminderScheduler     | `MissionReminderEvent`             | `NotificationEventListener`          | 미션 리마인더 — 설정 요일·시각(유저 타임존) 푸시 (LUT-282) |
| GuildChatService             | `GuildChatMessageEvent`            | `NotificationEventListener`          | 길드 채팅 알림 (발송자 제외 멤버 전원) — 차단 관계 스킵 (LUT-373), 사진만이면 `notification.preview.photo` (LUT-590) |
| GuildDirectMessageService    | `GuildDirectMessageEvent`          | `NotificationEventListener`          | 길드 DM 알림 — 레코드+실시간+푸시 통합 (LUT-224). 수신자가 방 열람 중(LUT-263)·발신자 차단(shadow block, LUT-383)이면 미발행. 사진만이면 `notification.preview.photo` (LUT-590) |
| MissionService               | `GuildMissionArrivedEvent`         | `NotificationEventListener`          | 길드 미션 생성·모집 시작(OPEN) 시 길드원 자동 참여 후 도착 알림 (생성자 제외 길드원 전원) |
| GuildPostService             | `GuildBulletinCreatedEvent`        | `NotificationEventListener`          | 길드 공지 알림 (작성자 제외 길드원 전원)                  |
| GuildMemberService           | `GuildJoinRequestedEvent`          | `NotificationEventListener`          | 길드 가입 신청 알림 (임원 전원). 발행 = 승인 가입 길드의 가입 신청·초대 링크 참여(새 대기 신청을 만들 때만) |
| GuildMemberService           | `GuildJoinApprovedEvent`           | `NotificationEventListener`          | 길드 가입 승인 알림 (신청자) (LUT-300)             |
| GuildMemberService           | `GuildJoinRejectedEvent`           | `NotificationEventListener`          | 길드 가입 거절 알림 (신청자) (LUT-300)             |
| GuildMasterSuccessionService | `GuildMasterChangeNoticeEvent`     | `NotificationEventListener`          | 길드 마스터 자동 승계 예고 — 3개월 미출석 마스터에게 (`GUILD_MASTER_CHANGE_NOTICE`, 길드 이름은 원문) |
| GuildMasterSuccessionService | `GuildMasterSucceededEvent`        | `NotificationEventListener`          | 길드 마스터 자동 승계(미출석·회원 탈퇴) — 새 마스터 `GUILD_MASTER_ASSIGNED` + 나머지 길드원 `GUILD_MASTER_CHANGED`, 길드 이름은 받는 사람 언어로 번역 |
| FeedCommandService           | `FeedCommentEvent`                 | `NotificationEventListener`          | 피드 댓글 알림 (최상위 댓글, 본인 제외) — 차단 관계 스킵       |
| FeedCommandService           | `FeedCommentEvent`                 | `UserStatsCounterEventListener`      | commentsReceived 증가 + 업적 체크(`USER_STATS`) (QA-113) |
| FeedCommandService           | `FeedCommentReplyEvent`            | `NotificationEventListener`          | 대댓글 알림 — 부모 작성자+스레드 참여자, 차단 관계 스킵 (QA-73) |
| FeedCommandService           | `FeedCommentLikedEvent`            | `NotificationEventListener`          | 댓글 좋아요 알림 — 차단 관계 스킵 (QA-73)             |
| MissionCommentService        | `MissionCommentEvent`              | `NotificationEventListener`          | 미션 댓글 알림 (미션 생성자, 본인 댓글 제외)               |
| MissionCommentService        | `MissionCommentEvent`              | `UserStatsCounterEventListener`      | commentsReceived 증가 + 업적 체크(`USER_STATS`) (QA-113) |
| FeedCommandService           | `FeedCommentDeletedEvent`          | `UserStatsCounterEventListener`      | commentsReceived 감소 — 작성 이벤트와 대칭 가드 (LUT-418) |
| MissionCommentService        | `MissionCommentDeletedEvent`       | `UserStatsCounterEventListener`      | commentsReceived 감소 — 작성 이벤트와 대칭 가드 (LUT-418) |
| ReportService                | `ContentReportedEvent`             | `NotificationEventListener`          | 신고 접수 알림 — 피신고 유저 + (길드 콘텐츠 시) 길드마스터    |
| AdminPushCampaignService     | `AdminPushCampaignCreatedEvent` (로컬) | `AdminPushCampaignDispatcher`    | 캠페인 이력 커밋 후 대상 유저별 `createNotification(ADMIN_PUSH)` — PENDING 아니면 스킵 (LUT-508) |
| FeedCommandService·GuildPostService·GuildPostAdminInternalService·GuildService·GuildMemberService·MissionService·MissionAdminService·GuildChatService·GuildDirectMessageService·MyPageService | `TranslationInvalidatedEvent` (로컬, global `translation/event`) | `TranslationInvalidationListener` | 원문 글 삭제·수정 → 그 글의 번역문(`content_translation` 행 + Redis 키)을 `TranslationService.deleteTranslationCaches`(REQUIRES_NEW)로 삭제. 실패는 error 로그만 (LUT-947, 내는 곳 목록은 CLAUDE.md "콘텐츠 번역") |

"차단 관계 스킵" = `NotificationEventListener.isBlockedInteraction` → `UserQueryFacade.isBlockedBetween` 양방향 판정 (LUT-367).

## 리스너 실행 방식

- **`@Async(eventExecutor)` + AFTER_COMMIT** (executor 는 platform infra `AsyncConfig`): `NotificationEventListener`, `AchievementEventListener`,
  `UserStatsCounterEventListener`, `MissionFeedEventListener`, `*ProfileSnapshotEventListener` x4, `UserWithdrawnEventListener`(guild),
  `AdminPushCampaignDispatcher`, `GuildMissionEventListener`·`MissionStateHistoryEventListener`(+ `REQUIRES_NEW` `missionTransactionManager`).
- **`@Async`(기본 executor)**: `UserSignedUpEventListener`.
- **동기**(커밋 후 발행 스레드에서 실행): `FeedProjectionEventListener`, `ChatEventListener`, `HomeCacheEvictListener`, `UserLevelUpProfileSyncListener`,
  탑 리스너 6개(`TowerMissionEventListener` x2·`TowerLevelChangeListener`·`TowerFloorUnlockListener`·`TowerAvatarChangeListener` x2), `TranslationInvalidationListener`(LUT-947), `AvatarLevelRewardListener`, `AvatarUserWithdrawnListener`.
- **`fallbackExecution = true`**(트랜잭션 밖 발행도 실행): `FeedProjectionEventListener`(`TitleEquippedEvent` 제외), `ChatEventListener` 전부,
  `UserSignedUpEventListener`, `UserWithdrawnEventListener`(guild), `NotificationEventListener.handleContentReported`·`handleTowerFloorUnlocked`·`handleAvatarPartGranted`·`handleAvatarLevelRewardGranted`,
  `*ProfileSnapshotEventListener` x4(LUT-653), `HomeCacheEvictListener.handleProfileChanged`(LUT-905), 위 탑 리스너 6개 전부, `TranslationInvalidationListener`(LUT-947), `AvatarLevelRewardListener`, `AvatarUserWithdrawnListener`. 그 외는 트랜잭션 밖에서 발행하면 실행되지 않는다.
- `UserLevelUpProfileSyncListener` 는 동기 AFTER_COMMIT 콜백 안(트랜잭션 동기화 해제 후)에서 `UserProfileChangedEvent` 를 발행한다. 수신 `*ProfileSnapshotEventListener` 4개는
  LUT-653(2026-11-02)부터 `fallbackExecution = true` 라 이 경로도 받는다 — 그 전엔 "활성 트랜잭션 없음"으로 **버려져** 레벨업 뒤 미션 댓글 `userLevel` 이 옛 값으로 남았다(dev 로그 재현 2026-10-28). 각 리스너 테스트가 어노테이션을 가드하고, app `UserLevelUpSnapshotSyncIntegrationTest` 가 실제 트랜잭션으로 "레벨업 → 미션 댓글 레벨 갱신" 을 확인한다. 이미 어긋난 행은 SQL 레포 1.1.4 V001 로 보정.
  **규칙**: AFTER_COMMIT 리스너 안에서 이벤트를 재발행하면 그 수신자는 반드시 `fallbackExecution = true` 여야 한다.
- **동기 AFTER_COMMIT 리스너 안에서 DB 에 쓰려면 `REQUIRES_NEW`**: 커밋 뒤 콜백 안에서는 방금 끝난 트랜잭션이 아직 스레드에 묶여 있어, 그냥 `@Transactional` 로 쓰면 거기에 합류하고 커밋이 다시 일어나지 않는다 — 오류 없이 저장되지 않는다. `AvatarLevelRewardListener` 의 지급(`AvatarLevelRewardTxService.grantMissing`)이 `REQUIRES_NEW` 인 까닭이다. 그 새 트랜잭션 안에서 낸 이벤트는 그 트랜잭션의 커밋 뒤에 수신자에게 간다. app `AvatarLevelRewardFlowIntegrationTest` 가 실제 레벨업으로 확인한다.

## 이벤트를 쓰지 않는 흐름 · 짝이 없는 이벤트

- **미션 완료 통계**: 이벤트가 아니라 saga step `UpdateUserStatsStep` 이 `GamificationQueryFacade.recordMissionCompletion` + `USER_STATS` 업적 체크를 직접 호출
  (예전 `MissionCompletedCountEvent`/`GuildMissionCompletedCountEvent` 는 코드에 없음). 연속 실천도 같은 step 이 `recordMissionPractice` 로 적립한다(LUT-717 — saga 를 거치지 않는 자동 종료 스케줄러 2곳도 직접 호출).
- **완료한 수행 취소** (LUT-860): `MissionExecutionCancelService`·`MissionExecutionCancelTxService` 가 파사드 `cancelExperience`·`undoMissionCompletion`·`undoMissionPractice`·`cancelGuildMissionExperience` 를 직접 호출. 이벤트는 피드 삭제(`MissionFeedUnsharedEvent`)만.
- **연속 실천 방어권 배치** (LUT-924): `PracticeShieldScheduler` → `PracticeShieldBatchService` 가 직접 방어권을 쓰고, 알림만 이벤트(`PracticeShieldUsedEvent`).
- **길드 마스터 자동 승계 배치**: `GuildMasterSuccessionScheduler` → `GuildMasterSuccessionBatchService` 가 파사드(출석 `findUserIdsAttendedSince`·길드 미션 참여 `getGuildMissionParticipation`·계정 상태 `getActiveUserIds`)를 직접 불러 판정하고, 알림과 업적 재판정만 이벤트.
- **가입 보상 성장의 새싹** (LUT-607): `UserSignedUpEventListener` 가 `LevelRewardItemService.grantOnSignup` 을 직접 호출, 알림만 이벤트(예전 LUT-593 의 레벨 5 레벨업 트리거는 없앴다).
- **원문 없는 번역문 정리** (LUT-947): 지운 ID 를 모르는 경로(피드 일괄 삭제·DB 연쇄 삭제 댓글·친구 요청 거절 등)는 이벤트가 아니라 `TranslationOrphanCleanupScheduler`(매일 04:30 KST)가 서비스별 `TranslationOriginLookup` 에 물어 지운다.
- **알림 문장 안 사용자 글 번역** (LUT-941): `NotificationEventListener` 가 `GuildDirectMessageEvent`·`GuildBulletinCreatedEvent`·`MissionCommentEvent`·`GuildInvitationEvent`·`ShopGiftReceivedEvent` 를 받을 때 `NotificationTextTranslator` 를 직접 불러 받는 사람 언어로 번역한다(이벤트 추가 없음).
- **채팅 이미지 파일 삭제** (LUT-590): 이벤트가 아니라 `ChatImageService.deleteAfterCommit` 이 `TransactionSynchronization.afterCommit` 으로 처리.
- **유저 일별 활동 수집** (LUT-598): 이벤트가 아니라 `UserActivityInterceptor` → `UserActivityRecorder.recordAsync`(`@Async`) 직접 호출.
- **실시간 STOMP 전파**: 이벤트가 아니라 Redis pub/sub 퍼블리셔(afterCommit 발행) → 릴레이. CLAUDE.md "WebSocket 실시간 전파" 참조.
- **발행처 없음**: `FriendRequestRejectedEvent`(LUT-396), `TokenRefreshEvent`(`TokenMetricsService.handleTokenRefreshEvent` `@EventListener` 만 존재).
- **수신처 없음**: platform saga `SagaCompletedEvent`/`SagaCompensatedEvent`(`SagaOrchestrator` → `DefaultSagaEventPublisher`).
- **프레임워크 이벤트**: `SessionDisconnectEvent` 를 세 리스너가 받는다 — `DmPresenceDisconnectListener`(DM presence 해제, LUT-263) · `TowerSessionDisconnectListener`(탑 연결 끊김 처리, LUT-631) · `WebSocketAnonymousDisconnectListener`(IP 당 익명 연결 수 반납, LUT-705). `ApplicationReadyEvent` 는 meta 캐시 워밍
  (`CommonCodeRedisConfig`·`CryptoMetaDataRedisConfig`·`MissionCategoryRedisConfig`) + `SeasonScheduledTaskManager.restorePendingSeasonTasks`.
