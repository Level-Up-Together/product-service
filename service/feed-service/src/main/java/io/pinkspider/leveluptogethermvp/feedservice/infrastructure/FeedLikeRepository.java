package io.pinkspider.leveluptogethermvp.feedservice.infrastructure;

import io.pinkspider.leveluptogethermvp.feedservice.domain.entity.FeedLike;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface FeedLikeRepository extends JpaRepository<FeedLike, Long> {

    Optional<FeedLike> findByFeedIdAndUserId(Long feedId, String userId);

    boolean existsByFeedIdAndUserId(Long feedId, String userId);

    @Query(
            "SELECT fl.feed.id FROM FeedLike fl WHERE fl.userId = :userId AND fl.feed.id IN"
                    + " :feedIds")
    List<Long> findLikedFeedIds(
            @Param("userId") String userId, @Param("feedIds") List<Long> feedIds);

    int countByFeedId(Long feedId);

    /** 특정 유저가 작성한 피드들에 받은 총 좋아요 수 */
    @Query("SELECT COUNT(fl) FROM FeedLike fl WHERE fl.feed.userId = :userId")
    long countLikesReceivedByUser(@Param("userId") String userId);

    /**
     * LUT-890 백필: 지금 켜져 있는 피드 좋아요 중 <b>남의 피드에 누른 것</b>을 좋아요 ID 순으로 읽는다. {@code afterId} 다음부터 — 페이지
     * 번호가 아니라 마지막으로 읽은 ID 로 이어 읽어, 도는 동안 좋아요가 늘거나 줄어도 건너뛰거나 두 번 읽지 않는다.
     */
    @Query(
            "SELECT new io.pinkspider.leveluptogethermvp.feedservice.infrastructure.GivenLikeRow("
                    + "fl.id, fl.userId, fl.feed.id) FROM FeedLike fl WHERE fl.id > :afterId AND"
                    + " fl.userId <> fl.feed.userId ORDER BY fl.id ASC")
    List<GivenLikeRow> findGivenLikesAfter(@Param("afterId") Long afterId, Pageable pageable);
}
