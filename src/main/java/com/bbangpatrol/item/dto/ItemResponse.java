package com.bbangpatrol.item.dto;

import com.bbangpatrol.item.entity.ItemRank;

// isNew: 도감을 마지막으로 연 뒤에 얻은 수집품이면 true (type=all 은 항상 false).
// boolean 이 아니라 Boolean 인 이유: 원시 boolean 의 isXxx 는 Jackson 이 "new" 라는 이름으로도 내보낼 수 있다
public record ItemResponse(
        Long collectibleId,
        String name,
        ItemRank rank,
        String image,
        Boolean isNew
) {
}
