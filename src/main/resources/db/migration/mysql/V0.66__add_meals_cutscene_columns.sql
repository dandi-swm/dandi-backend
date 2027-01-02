-- V0.66__add_meals_cutscene_columns.sql

-- 컷신 받기: 식사마다 컷신을 한 번만 받게, 받을 수 있는 식사인지와 받은 컷신을 meals에 남긴다.
--
-- is_cutscene_eligible은 컷신을 받을 수 있는 식사로 기록했는지다. 새 코드가 v2 식사를 만들 때만 TRUE를 넣는다.
-- 기존 행과, v1 API·구버전이 만드는 행은 기본값 FALSE로 남아 컷신을 받을 수 없다(출시 전 기록으로는 도감을 채우지 않는다).
--
-- cutscene_id는 이 식사로 받은 컷신이다. NULL이면 아직 받지 않았다. 재분석해도 지우지 않는다.
-- FK는 INSTANT로 더할 수 없어 두지 않는다. 같은 트랜잭션에서 넣는 user_cutscenes에 cutscenes FK가 있다.
--
-- ALGORITHM = INSTANT를 명시해 두면 INSTANT가 불가능할 때 테이블을 복사하지 않고 실패한다.
-- 기본값이 있거나 nullable인 컬럼 추가라 구버전은 이 컬럼을 모른 채 그대로 동작하고, 롤백해도 남은 컬럼이 기동을 막지 않는다.
ALTER TABLE meals
    ADD COLUMN is_cutscene_eligible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN cutscene_id          BIGINT  NULL,
    ALGORITHM = INSTANT;
