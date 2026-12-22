-- =============================================================
-- V21: 수집품 도감 확인 시각
--
-- 도감에 마지막으로 들어온 시각. 이 시각 이후에 얻은 수집품(user_item.acquired_at)을
-- 새 수집품(NEW)으로 표시한다. NULL 이면 도감을 연 적이 없는 것이라 가진 수집품이 모두 새것이다.
--
-- 기존 사용자는 이미 가진 수집품이 한꺼번에 NEW 로 보이지 않게, 가장 최근 획득 시각
-- (수집품이 없으면 가입 시각)으로 채운다. DB 의 NOW() 대신 기존 값을 쓰는 이유는
-- acquired_at 이 애플리케이션 시계(LocalDateTime.now())로 기록돼 DB 세션 시간대와 다를 수 있어서다.
-- =============================================================
ALTER TABLE user ADD COLUMN collection_checked_at DATETIME NULL;

UPDATE user u
SET u.collection_checked_at = COALESCE(
        (SELECT MAX(ui.acquired_at) FROM user_item ui WHERE ui.user_id = u.id),
        u.created_at);
