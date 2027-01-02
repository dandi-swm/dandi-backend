-- V0.67__add_cutscene_check_constraints.sql

-- 컷신 묶음과 컷신은 앱 코드가 아니라 마이그레이션 SQL로만 추가·수정한다. 잘못된 시각이나 pick_rate를 넣으면 마이그레이션이 실패하게 제약을 건다.
-- 제약이 없으면 오류 없이 잘못 동작한다. 시작과 끝이 같으면 나올 수 있는 시각이 없어 뽑히지 않는다.
-- 시각이 하나만 있으면 컷신과 pick_rate가 있는 묶음은 시각 제한이 없는 것으로 처리되고, pick_rate가 없는 묶음은 아예 뽑히지 않는다.
-- start_hour와 end_hour는 둘 다 NULL이거나 둘 다 0~23이며 서로 달라야 한다. 21~5시처럼 자정을 넘겨도 되며, pick_rate는 NULL 또는 0~100이다.
-- 이미 적용된 V0.64를 고치지 않으려고 새 파일로 나눴다. 기존 묶음 7개와 컷신 59편은 모두 조건에 맞고 값은 바뀌지 않는다.
-- 앱 코드는 이 두 테이블에 쓰지 않아 구버전도 그대로 동작하고, 롤백해도 ddl-auto: validate는 CHECK를 보지 않아 남은 제약이 기동을 막지 않는다.
ALTER TABLE cutscene_bundles
    ADD CONSTRAINT ck_cutscene_bundles_hours CHECK (
        (start_hour IS NULL AND end_hour IS NULL)
            OR (start_hour IS NOT NULL AND end_hour IS NOT NULL
            AND start_hour BETWEEN 0 AND 23 AND end_hour BETWEEN 0 AND 23
            AND start_hour <> end_hour)),
    ADD CONSTRAINT ck_cutscene_bundles_pick_rate CHECK (pick_rate BETWEEN 0 AND 100);

ALTER TABLE cutscenes
    ADD CONSTRAINT ck_cutscenes_hours CHECK (
        (start_hour IS NULL AND end_hour IS NULL)
            OR (start_hour IS NOT NULL AND end_hour IS NOT NULL
            AND start_hour BETWEEN 0 AND 23 AND end_hour BETWEEN 0 AND 23
            AND start_hour <> end_hour));
