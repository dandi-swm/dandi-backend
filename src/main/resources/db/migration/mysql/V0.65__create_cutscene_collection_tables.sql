-- V0.65__create_cutscene_collection_tables.sql

-- 컷신 도감: 사용자가 만난 컷신, 묶음 보상 받은 기록.
--
-- 테이블 추가라 구버전은 이 테이블을 모른 채 그대로 동작하고, 롤백해도 남은 테이블이 기동을 막지 않는다.

-- user_cutscenes: 사용자가 만난 컷신. 사용자와 컷신마다 한 행이고 처음 만났을 때만 넣는다.
-- first_meal_id는 처음 만난 식사다. 식사를 지워도 기록은 남아야 해서 FK를 두지 않는다.
-- 튜토리얼에서 만난 기본 컷신은 meals 행이 없어(튜토리얼은 식사 기록을 만들지 않는다) NULL이다.
-- viewed_at은 도감에서 상세를 처음 연 시각이다. NULL이면 NEW로 보인다.
-- 회원 탈퇴는 소프트 삭제라 users 행이 남으므로, 탈퇴 처리에서 이 사용자의 행을 직접 지운다.
CREATE TABLE user_cutscenes
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT    NOT NULL,
    cutscene_id   BIGINT    NOT NULL,
    first_met_at  TIMESTAMP NOT NULL,
    first_meal_id BIGINT    NULL,
    viewed_at     TIMESTAMP NULL,
    CONSTRAINT uk_user_cutscenes_user_id_cutscene_id UNIQUE (user_id, cutscene_id),
    CONSTRAINT fk_user_cutscenes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_cutscenes_cutscene FOREIGN KEY (cutscene_id) REFERENCES cutscenes (id)
);

-- cutscene_bundle_rewards: 묶음을 다 모아 보상을 받은 기록. 사용자와 묶음마다 한 행이다.
-- coin_quantity는 받을 때 준 코인이다. 묶음의 보상 코인이 바뀌어도 받은 기록은 그대로 보여 준다.
CREATE TABLE cutscene_bundle_rewards
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT      NOT NULL,
    bundle_id     VARCHAR(20) NOT NULL,
    coin_quantity INT         NOT NULL,
    claimed_at    TIMESTAMP   NOT NULL,
    CONSTRAINT uk_cutscene_bundle_rewards_user_id_bundle_id UNIQUE (user_id, bundle_id),
    CONSTRAINT fk_cutscene_bundle_rewards_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_cutscene_bundle_rewards_cutscene_bundle FOREIGN KEY (bundle_id) REFERENCES cutscene_bundles (id)
);
