-- V0.64__create_cutscene_tables.sql

-- 컷신 목록: 묶음 7개와 컷신 59편. 지금까지 앱(Android MealCutscene)이 갖던 목록을 서버로 옮긴다.
--
-- 컷신 id는 숫자이고 앱 안의 그림·CDN 경로(cutscenes/{id}/...)와 맞추는 키라 한 번 정하면 바꾸지 않는다.
-- 처음 59편은 묶음 순서로 매겼고(평소 1-12, 아침 13-24, 점심 25-32, 저녁 33-40, 야식 41-50, 희귀 51-56, 요일 57-59), 새 편은 60부터 붙인다.
--
-- 앱에 보여 줄 문구는 원본(한국어)을 원래 컬럼에 두고, 번역은 언어 코드(ja·en)를 키로 ~_translations에 JSON으로 담는다(V0.57과 같은 방식).
-- 컷신 이름은 앱에도 같은 문구가 있으므로 바꿀 때는 앱과 함께 바꾼다.
--
-- 테이블 추가라 구버전은 이 테이블을 모른 채 그대로 동작하고, 롤백해도 남은 테이블이 기동을 막지 않는다.

-- cutscene_bundles: 컷신 묶음과 뽑는 조건. name은 관리용 한국어 이름이라 번역하지 않는다.
-- 시각은 Asia/Seoul의 시(0~23)이고 [start_hour, end_hour) 반개구간이다.
-- end_hour가 start_hour보다 작으면 자정을 넘는다(야식 21시 ~ 5시).
-- pick_rate가 있는 묶음은 시간대 묶음보다 먼저 0~100 퍼센트로 뽑는다(희귀 10, 요일 20). 순서는 display_order다.
-- 시각도 pick_rate도 없는 묶음(평소)은 다른 묶음이 정해지지 않을 때 쓰는 기본 묶음이고 하나만 둔다.
-- is_everyday_mixed는 그 시간대에 기본 묶음과 섞어 고르는지다(점심·저녁).
-- reward_coin_quantity는 묶음을 다 모으면 주는 코인이다. 기본값이 없고 0 이하도 막아, 새 묶음을 넣을 때 빠뜨리거나 틀리면 마이그레이션이 실패한다.
-- locked_description은 아직 못 만난 칸에 보여 줄 안내 글이다. 식사 종류가 아니라 기록한 시각과 요일로 뽑으므로 글도 그 조건으로 적는다.
-- 조건을 바꾸면 안내 글도 함께 고친다.
CREATE TABLE cutscene_bundles
(
    id                              VARCHAR(20) PRIMARY KEY,
    display_order                   INT          NOT NULL,
    name                            VARCHAR(30)  NOT NULL,
    start_hour                      INT          NULL,
    end_hour                        INT          NULL,
    pick_rate                       INT          NULL,
    is_everyday_mixed               BOOLEAN      NOT NULL DEFAULT FALSE,
    reward_coin_quantity            INT          NOT NULL,
    locked_description              VARCHAR(200) NOT NULL,
    locked_description_translations JSON         NOT NULL,
    CONSTRAINT uk_cutscene_bundles_display_order UNIQUE (display_order),
    CONSTRAINT ck_cutscene_bundles_reward_coin_quantity CHECK (reward_coin_quantity > 0)
);

-- cutscenes: 컷신 한 편. name은 앱에 보여 줄 이름이고, display_order는 묶음 안의 순서다.
-- days_of_week·start_hour·end_hour는 그 편만 나오는 요일(DayOfWeek 이름의 JSON 배열)과 시각이다. 비어 있으면 요일·시각을 가리지 않는다.
-- 지금은 요일 묶음 3편만 쓴다.
CREATE TABLE cutscenes
(
    id                BIGINT PRIMARY KEY,
    bundle_id         VARCHAR(20) NOT NULL,
    display_order     INT         NOT NULL,
    name              VARCHAR(30) NOT NULL,
    name_translations JSON        NOT NULL,
    days_of_week      JSON        NULL,
    start_hour        INT         NULL,
    end_hour          INT         NULL,
    CONSTRAINT uk_cutscenes_bundle_id_display_order UNIQUE (bundle_id, display_order),
    CONSTRAINT fk_cutscenes_cutscene_bundle FOREIGN KEY (bundle_id) REFERENCES cutscene_bundles (id)
);

INSERT INTO cutscene_bundles (id, display_order, name, start_hour, end_hour, pick_rate, is_everyday_mixed, reward_coin_quantity,
                              locked_description, locked_description_translations)
VALUES ('EVERYDAY', 1, '평소의 순간', NULL, NULL, NULL, FALSE, 300,
        '오전 11시부터 밤 9시 사이에 기록하면 만날 수 있어요.',
        '{"ja": "11時〜21時に記録すると会えます。", "en": "Log a meal between 11 AM and 9 PM to meet this one."}'),
       ('MORNING', 2, '아침의 순간', 5, 11, NULL, FALSE, 300,
        '오전 5시부터 11시 사이에 기록하면 만날 수 있어요.',
        '{"ja": "5時〜11時に記録すると会えます。", "en": "Log a meal between 5 and 11 AM to meet this one."}'),
       ('LUNCH', 3, '점심의 순간', 11, 15, NULL, TRUE, 300,
        '오전 11시부터 오후 3시 사이에 기록하면 만날 수 있어요.',
        '{"ja": "11時〜15時に記録すると会えます。", "en": "Log a meal between 11 AM and 3 PM to meet this one."}'),
       ('DINNER', 4, '저녁의 순간', 17, 21, NULL, TRUE, 300,
        '오후 5시부터 밤 9시 사이에 기록하면 만날 수 있어요.',
        '{"ja": "17時〜21時に記録すると会えます。", "en": "Log a meal between 5 and 9 PM to meet this one."}'),
       ('LATE_NIGHT', 5, '야식의 순간', 21, 5, NULL, FALSE, 300,
        '밤 9시부터 새벽 5시 사이에 기록하면 만날 수 있어요.',
        '{"ja": "21時〜5時に記録すると会えます。", "en": "Log a meal between 9 PM and 5 AM to meet this one."}'),
       ('RARE', 6, '희귀한 순간', NULL, NULL, 10, FALSE, 1000,
        '식사를 기록하다 보면 아주 가끔 만나요.',
        '{"ja": "ごはんを記録していると、ごくたまに会えます。", "en": "Keep logging meals. This one shows up once in a while."}'),
       ('WEEKDAY', 7, '요일의 순간', NULL, NULL, 20, FALSE, 300,
        '주말 오전 9시~오후 2시, 또는 월·금요일에 기록하면 만날 수 있어요.',
        '{"ja": "週末の9時〜14時、または月曜・金曜に記録すると会えます。", "en": "Log a meal anytime on Mon or Fri, or 9 AM–2 PM on weekends, to meet this one."}');

INSERT INTO cutscenes (id, bundle_id, display_order, name, name_translations, days_of_week, start_hour, end_hour)
VALUES
    (1, 'EVERYDAY', 1, '기본 띠욧', '{"ja": "定番ティヨッ", "en": "Classic Tiyot"}', NULL, NULL, NULL),
    (2, 'EVERYDAY', 2, '앗뜨거', '{"ja": "あちちっ", "en": "Too Hot!"}', NULL, NULL, NULL),
    (3, 'EVERYDAY', 3, '길냥이 습격', '{"ja": "のらねこ襲来", "en": "Stray Cat Raid"}', NULL, NULL, NULL),
    (4, 'EVERYDAY', 4, '미식 평론가', '{"ja": "グルメ評論家", "en": "Food Critic"}', NULL, NULL, NULL),
    (5, 'EVERYDAY', 5, '볼빵빵 햄스터', '{"ja": "ほっぺぱんぱん", "en": "Hamster Cheeks"}', NULL, NULL, NULL),
    (6, 'EVERYDAY', 6, '시치미 뚝', '{"ja": "知らんぷり", "en": "Sneaky Bite"}', NULL, NULL, NULL),
    (7, 'EVERYDAY', 7, '다이빙 캐치', '{"ja": "ダイビングキャッチ", "en": "Diving Catch"}', NULL, NULL, NULL),
    (8, 'EVERYDAY', 8, '푸드 파이터', '{"ja": "フードファイター", "en": "Food Fighter"}', NULL, NULL, NULL),
    (9, 'EVERYDAY', 9, '먹스타그램', '{"ja": "メシスタグラム", "en": "Foodstagram"}', NULL, NULL, NULL),
    (10, 'EVERYDAY', 10, '젓가락 대작전', '{"ja": "おはし大作戦", "en": "Chopstick Fail"}', NULL, NULL, NULL),
    (11, 'EVERYDAY', 11, '매운맛', '{"ja": "激辛", "en": "Spicy!"}', NULL, NULL, NULL),
    (12, 'EVERYDAY', 12, '끝없는 면', '{"ja": "終わらない麺", "en": "Endless Noodle"}', NULL, NULL, NULL),
    (13, 'MORNING', 1, '잠 깨는 맛', '{"ja": "目が覚める味", "en": "Wake-Up Taste"}', NULL, NULL, NULL),
    (14, 'MORNING', 2, '이불 밖은 위험해', '{"ja": "布団の外は危険", "en": "Blanket Burrito"}', NULL, NULL, NULL),
    (15, 'MORNING', 3, '지각 토스트', '{"ja": "遅刻トースト", "en": "Late Toast"}', NULL, NULL, NULL),
    (16, 'MORNING', 4, '우유 콧수염', '{"ja": "ミルクのおひげ", "en": "Milk Mustache"}', NULL, NULL, NULL),
    (17, 'MORNING', 5, '시리얼 대홍수', '{"ja": "シリアル大洪水", "en": "Cereal Flood"}', NULL, NULL, NULL),
    (18, 'MORNING', 6, '식빵 굽는 아침', '{"ja": "香箱座りの朝", "en": "Loaf Morning"}', NULL, NULL, NULL),
    (19, 'MORNING', 7, '쌍란', '{"ja": "ふたご卵", "en": "Double Yolk"}', NULL, NULL, NULL),
    (20, 'MORNING', 8, '기지개', '{"ja": "のびのび", "en": "Big Stretch"}', NULL, NULL, NULL),
    (21, 'MORNING', 9, '집사 깨우기', '{"ja": "飼い主おこし", "en": "Wake the Owner"}', NULL, NULL, NULL),
    (22, 'MORNING', 10, '참새 손님', '{"ja": "スズメのお客様", "en": "Sparrow Guest"}', NULL, NULL, NULL),
    (23, 'MORNING', 11, '믹서기 깜짝', '{"ja": "ミキサー！？", "en": "Blender Scare"}', NULL, NULL, NULL),
    (24, 'MORNING', 12, '밥 먹고 가!', '{"ja": "食べて行って！", "en": "Eat First!"}', NULL, NULL, NULL),
    (25, 'LUNCH', 1, '메뉴 룰렛', '{"ja": "メニュールーレット", "en": "Menu Roulette"}', NULL, NULL, NULL),
    (26, 'LUNCH', 2, '맛집 웨이팅', '{"ja": "人気店の行列", "en": "Lunch Line"}', NULL, NULL, NULL),
    (27, 'LUNCH', 3, '도시락 뚜껑', '{"ja": "お弁当のふた", "en": "Lunchbox Peek"}', NULL, NULL, NULL),
    (28, 'LUNCH', 4, '식곤증', '{"ja": "食後のねむけ", "en": "Food Coma"}', NULL, NULL, NULL),
    (29, 'LUNCH', 5, '국물 한 방울', '{"ja": "スープのしずく", "en": "Soup Splash"}', NULL, NULL, NULL),
    (30, 'LUNCH', 6, '김밥 꽁다리', '{"ja": "キンパの端っこ", "en": "Gimbap End"}', NULL, NULL, NULL),
    (31, 'LUNCH', 7, '샐러드의 반전', '{"ja": "サラダの大逆転", "en": "Salad Twist"}', NULL, NULL, NULL),
    (32, 'LUNCH', 8, '회전초밥', '{"ja": "回転寿司", "en": "Sushi Belt"}', NULL, NULL, NULL),
    (33, 'DINNER', 1, '퇴근 마중', '{"ja": "お出迎え", "en": "Welcome Home"}', NULL, NULL, NULL),
    (34, 'DINNER', 2, '고기 굽는 날', '{"ja": "焼肉の日", "en": "Grill Day"}', NULL, NULL, NULL),
    (35, 'DINNER', 3, '치즈 쭈욱', '{"ja": "チーズのびーる", "en": "Cheese Pull"}', NULL, NULL, NULL),
    (36, 'DINNER', 4, '밥친구 고르기', '{"ja": "ごはん動画選び", "en": "Meal Show"}', NULL, NULL, NULL),
    (37, 'DINNER', 5, '마지막 한 조각', '{"ja": "最後のひと切れ", "en": "Last Piece"}', NULL, NULL, NULL),
    (38, 'DINNER', 6, '간 보기', '{"ja": "味見", "en": "Taste Test"}', NULL, NULL, NULL),
    (39, 'DINNER', 7, '포장 봉지', '{"ja": "お持ち帰り袋", "en": "Takeout Bag"}', NULL, NULL, NULL),
    (40, 'DINNER', 8, '비 오는 날 파전', '{"ja": "雨の日のチヂミ", "en": "Rain & Pajeon"}', NULL, NULL, NULL),
    (41, 'LATE_NIGHT', 1, '한밤의 공범', '{"ja": "真夜中の共犯", "en": "Midnight Heist"}', NULL, NULL, NULL),
    (42, 'LATE_NIGHT', 2, '3분이 제일 길다', '{"ja": "3分が一番長い", "en": "Longest 3 Min"}', NULL, NULL, NULL),
    (43, 'LATE_NIGHT', 3, '배달 기다리는 귀', '{"ja": "出前を待つ耳", "en": "Delivery Ears"}', NULL, NULL, NULL),
    (44, 'LATE_NIGHT', 4, '한밤의 ASMR', '{"ja": "真夜中のASMR", "en": "Midnight ASMR"}', NULL, NULL, NULL),
    (45, 'LATE_NIGHT', 5, '편의점 삼각김밥', '{"ja": "コンビニおにぎり", "en": "Corner Store"}', NULL, NULL, NULL),
    (46, 'LATE_NIGHT', 6, '천사와 악마', '{"ja": "天使と悪魔", "en": "Angel & Devil"}', NULL, NULL, NULL),
    (47, 'LATE_NIGHT', 7, '치킨 다리', '{"ja": "チキンの足", "en": "Chicken Leg"}', NULL, NULL, NULL),
    (48, 'LATE_NIGHT', 8, '포장마차 어묵', '{"ja": "屋台のおでん", "en": "Fish Cake Cart"}', NULL, NULL, NULL),
    (49, 'LATE_NIGHT', 9, '호떡 같은 달', '{"ja": "ホットク満月", "en": "Hotteok Moon"}', NULL, NULL, NULL),
    (50, 'LATE_NIGHT', 10, '야근 메이트', '{"ja": "残業メイト", "en": "Overtime Mate"}', NULL, NULL, NULL),
    (51, 'RARE', 1, '우주의 맛', '{"ja": "宇宙の味", "en": "Cosmic Taste"}', NULL, NULL, NULL),
    (52, 'RARE', 2, '거대 냐미 출현', '{"ja": "巨大ニャミ出現", "en": "Giant Nyummy"}', NULL, NULL, NULL),
    (53, 'RARE', 3, '복냐미', '{"ja": "招きニャミ", "en": "Lucky Nyummy"}', NULL, NULL, NULL),
    (54, 'RARE', 4, '냐미 올스타', '{"ja": "ニャミ全員集合", "en": "All-Stars"}', NULL, NULL, NULL),
    (55, 'RARE', 5, '수라상 냐미', '{"ja": "王様のごちそう", "en": "Royal Feast"}', NULL, NULL, NULL),
    (56, 'RARE', 6, '명탐정 냐미', '{"ja": "名探偵ニャミ", "en": "Detective Cat"}', NULL, NULL, NULL),
    (57, 'WEEKDAY', 1, '월요일', '{"ja": "月曜日", "en": "Monday Blues"}', '["MONDAY"]', NULL, NULL),
    (58, 'WEEKDAY', 2, '금요일', '{"ja": "金曜日", "en": "Friday Party"}', '["FRIDAY"]', NULL, NULL),
    (59, 'WEEKDAY', 3, '주말 브런치', '{"ja": "週末ブランチ", "en": "Weekend Brunch"}', '["SATURDAY", "SUNDAY"]', 9, 14);
