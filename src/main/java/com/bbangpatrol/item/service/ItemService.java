package com.bbangpatrol.item.service;

import com.bbangpatrol.common.exception.ApiException;
import com.bbangpatrol.common.service.R2Service;
import com.bbangpatrol.common.util.code.ErrorCode;
import com.bbangpatrol.item.dto.DrawResultResponse;
import com.bbangpatrol.item.dto.ItemListResponse;
import com.bbangpatrol.item.dto.ItemResponse;
import com.bbangpatrol.item.entity.Item;
import com.bbangpatrol.item.entity.UserItem;
import com.bbangpatrol.item.repository.ItemRepository;
import com.bbangpatrol.item.repository.UserItemRepository;
import com.bbangpatrol.item.event.ItemDrawnEvent;
import com.bbangpatrol.point.service.PointService;
import com.bbangpatrol.user.entity.User;
import com.bbangpatrol.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class ItemService {

    private static final int ITEM_COST = 100;
    private static final int DUPLICATE_REFUND_POINT = 20;

    private final ItemRepository itemRepository;
    private final UserItemRepository userItemRepository;
    private final UserRepository userRepository;
    private final R2Service r2Service;
    private final ApplicationEventPublisher eventPublisher;
    private final PointService pointService;

    @Transactional
    public DrawResultResponse drawItem(Long userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

        pointService.updatePoint(userId, ITEM_COST, false, "수집품 뽑기");
        
        Item drawItem = drawRandomItem();
        boolean isDuplicated = userItemRepository.existsByUserIdAndItemId(userId, drawItem.getId());
        int refundPoint = 0;
        if (isDuplicated) {
            pointService.updatePoint(userId, DUPLICATE_REFUND_POINT, true, "중복 수집품 환급");
            refundPoint = DUPLICATE_REFUND_POINT;
        } else {
            userItemRepository.save(UserItem.builder()
                    .acquiredAt(LocalDateTime.now())
                    .user(user)
                    .item(drawItem)
                    .build());
        }
        // 수집품 미션 진행도 갱신은 커밋 뒤에 한다 (미션 오류가 뽑기를 롤백시키지 않도록)
        eventPublisher.publishEvent(new ItemDrawnEvent(userId));

        // 결과 화면이 도감 목록을 다시 받지 않아도 되도록 아이템 정보를 함께 내려준다
        return new DrawResultResponse(
                drawItem.getId(),
                drawItem.getName(),
                drawItem.getRank(),
                r2Service.getPublicUrl(drawItem.getImageUrl()),
                isDuplicated,
                refundPoint,
                user.getPointBalance());
    }

    private Item drawRandomItem() {
        List<Item> items = itemRepository.findAll();
        int index = ThreadLocalRandom.current().nextInt(items.size());
        return items.get(index);
    }


    @Transactional(readOnly = true)
    public ItemListResponse getItems(Long userId, String type) {
        List<ItemResponse> itemResponses;

        if ("all".equals(type)) {
            // 전체 목록은 가진 것과 무관해 NEW 표시가 없다
            itemResponses = itemRepository.findAll().stream()
                    .map(item -> toResponse(item, false))
                    .toList();
        } else {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
            itemResponses = userItemRepository.findWithItemByUserId(userId).stream()
                    .map(userItem -> toResponse(userItem.getItem(), user.isNewCollectible(userItem.getAcquiredAt())))
                    .toList();
        }
        return new ItemListResponse(itemResponses, (long) itemResponses.size());
    }

    /**
     * 수집품 도감에 들어왔다고 기록한다. 지금까지 얻은 수집품은 다음 조회부터 NEW 가 아니다.
     * 도감 화면은 들어올 때 받은 목록으로 이번 방문 동안 NEW 를 계속 보여 준다.
     */
    @Transactional
    public void checkCollection(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
        user.checkCollection(LocalDateTime.now());
    }

    private ItemResponse toResponse(Item item, boolean isNew) {
        return new ItemResponse(
                item.getId(),
                item.getName(),
                item.getRank(),
                r2Service.getPublicUrl(item.getImageUrl()),
                isNew
        );
    }
}
