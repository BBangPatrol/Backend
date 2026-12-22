package com.bbangpatrol.bakery.repository;

import com.bbangpatrol.bakery.entity.Bakery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BakeryRepository extends JpaRepository<Bakery, Long> {

    Optional<Bakery> findByIdAndDeletedAtIsNull(Long id);

    // 영수증만 보고 가게를 찾을 때 쓴다 (StoreResolver). 100곳 남짓이라 전부 읽어 메모리에서 맞춘다
    List<Bakery> findAllByDeletedAtIsNull();

    // 거리순(ST_Distance_Sphere + lat/lon)은 폐기했다. 프론트가 위치를 보낸 적이 없어 실제로 쓰이지 않았다.
    // 방문·평점이 아직 거의 없어 대부분 동점이다. 동점이면 시그니처 사진이 있는 빵집을 먼저 두고
    // 그다음 최근 등록 순으로 한다. 그냥 b.id DESC 만 두면 사진 없는 축제 시드(V20)가 목록 맨 앞을 다 차지한다
    // cursor 는 빵집 id 가 아니라 "건너뛴 개수"(미션 목록과 같다)라서 pageable 의 offset 으로 넘긴다.
    // 그래야 프론트가 전체 페이지 번호를 보여 주고 중간 페이지로 바로 건너뛸 수 있다
    @Query(value = """
            WITH ranked_bakery AS (
                SELECT b.id,
                       ROW_NUMBER() OVER (
                           ORDER BY
                             CASE WHEN :sort = 'rating' THEN b.avg_rating END DESC,
                             CASE WHEN :sort = 'visit' THEN COALESCE(SUM(v.count), 0) END DESC,
                             EXISTS (SELECT 1 FROM sig_image si WHERE si.bakery_id = b.id) DESC,
                             b.id DESC
                       ) AS sort_order
                FROM bakery b
                LEFT JOIN visits v ON v.bakery_id = b.id
                LEFT JOIN bookmark bm ON bm.bakery_id = b.id AND bm.user_id = :userId
                WHERE b.deleted_at IS NULL
                  AND (:name IS NULL OR LOWER(b.name) LIKE LOWER(CONCAT('%', :name, '%')))
                  AND (:favoriteOnly = FALSE OR bm.id IS NOT NULL)
                GROUP BY b.id, b.avg_rating
            )
            SELECT id
            FROM ranked_bakery
            ORDER BY sort_order
            """, nativeQuery = true)
    List<Long> findBakeryIdsForSearch(
            @Param("sort") String sort,
            @Param("name") String name,
            @Param("favoriteOnly") boolean favoriteOnly,
            @Param("userId") Long userId,
            Pageable pageable
    );

    // findBakeryIdsForSearch 와 같은 조건의 전체 개수. 프론트가 전체 페이지 수를 계산하는 데 쓴다
    @Query(value = """
            SELECT COUNT(DISTINCT b.id)
            FROM bakery b
            LEFT JOIN bookmark bm ON bm.bakery_id = b.id AND bm.user_id = :userId
            WHERE b.deleted_at IS NULL
              AND (:name IS NULL OR LOWER(b.name) LIKE LOWER(CONCAT('%', :name, '%')))
              AND (:favoriteOnly = FALSE OR bm.id IS NOT NULL)
            """, nativeQuery = true)
    long countBakeriesForSearch(
            @Param("name") String name,
            @Param("favoriteOnly") boolean favoriteOnly,
            @Param("userId") Long userId
    );

    // 인증 수가 같으면 시그니처 사진이 있는 빵집을 먼저 둔다(지도 검색과 같은 규칙).
    // 인증이 아직 거의 없어 대부분 동점이라, 이게 없으면 사진 없는 축제 시드(V20)가 메인 4칸을 다 차지한다
    @Query(value = """
            SELECT b.*
            FROM bakery b
            LEFT JOIN visits v ON v.bakery_id = b.id
            LEFT JOIN visit_detail vd ON vd.visit_id = v.id
            WHERE b.deleted_at IS NULL
            GROUP BY b.id
            ORDER BY COUNT(vd.id) DESC,
                     EXISTS (SELECT 1 FROM sig_image si WHERE si.bakery_id = b.id) DESC,
                     MAX(vd.visited_at) DESC,
                     b.id DESC
            LIMIT 4
            """, nativeQuery = true)
    List<Bakery> findHotBakeries();

    /**
     * 평점은 리뷰에서 계산하지 않고 bakery.avg_rating 에 저장된 값을 그대로 내려준다(V9 시드 주석 참고).
     * 그래서 리뷰가 바뀔 때마다 이 메서드로 그 행을 다시 채운다.
     * 살아 있는 리뷰가 하나도 없으면 NULL(별점 없음)이 된다.
     *
     * 평균을 애플리케이션으로 읽어 와 다시 쓰지 않고 UPDATE 한 문장으로 계산하는 이유:
     * 같은 가게에 리뷰가 동시에 달려도 UPDATE 가 bakery 행을 잠그고 최신 커밋된 리뷰를 보고
     * 계산하므로, 한쪽 리뷰만 반영된 값이 남지 않는다.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE bakery b
            SET b.avg_rating = (SELECT ROUND(AVG(r.rating), 1)
                                FROM review r
                                WHERE r.bakery_id = b.id
                                  AND r.deleted_at IS NULL),
                b.updated_at = NOW()
            WHERE b.id = :bakeryId
            """, nativeQuery = true)
    void refreshAvgRating(@Param("bakeryId") long bakeryId);
}
