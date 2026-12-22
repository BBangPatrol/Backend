package com.bbangpatrol.common.dto;

// totalElements: 조건에 맞는 전체 개수. 프론트가 전체 페이지 번호를 미리 보여 주는 데 쓴다
public record CursorPageInfo(
        int size,
        boolean hasNext,
        Long nextCursor,
        long totalElements
) {}
