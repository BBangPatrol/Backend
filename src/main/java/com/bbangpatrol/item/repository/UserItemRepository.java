package com.bbangpatrol.item.repository;

import com.bbangpatrol.item.entity.UserItem;
import com.bbangpatrol.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface UserItemRepository extends JpaRepository<UserItem, Long> {
    Long countByUser(User user);

    List<UserItem> findTop8ByUserOrderByAcquiredAtDescIdDesc(User user);

    Boolean existsByUserIdAndItemId(Long userId, Long itemId);

    // 획득 시각으로 NEW 여부를 가리므로 UserItem 째로 가져온다
    @Query("SELECT ui FROM UserItem ui JOIN FETCH ui.item WHERE ui.user.id = :userId")
    List<UserItem> findWithItemByUserId(@Param("userId") Long userId);

    long countByUserAndAcquiredAtAfter(User user, LocalDateTime acquiredAt);
}
