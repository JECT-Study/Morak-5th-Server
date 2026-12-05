-- 메달 지급 조건표(2026-11-26 확정): 5종류 x Lv.1~5 = 25개 (D-53).
-- 먼저 들어간 구 완주 메달 7종(COMPLETE_N, V20261202110000, D-51)은 폐기한다. 기준 횟수가 같은 다섯 개(1·3·5·10·20회)는
-- 행을 지우지 않고 완주의 불꽃 Lv.1~5로 바꿔, 이미 받은 기록(user_medal)과 받은 시각을 그대로 둔다.
-- 30·50회는 대응하는 레벨이 없어 받은 기록과 함께 지운다.

DELETE FROM user_medal WHERE medal_id IN (SELECT id FROM medal WHERE code IN ('COMPLETE_30', 'COMPLETE_50'));
DELETE FROM medal WHERE code IN ('COMPLETE_30', 'COMPLETE_50');
UPDATE medal SET code = CASE code
        WHEN 'COMPLETE_1' THEN 'COMPLETION_1'
        WHEN 'COMPLETE_3' THEN 'COMPLETION_2'
        WHEN 'COMPLETE_5' THEN 'COMPLETION_3'
        WHEN 'COMPLETE_10' THEN 'COMPLETION_4'
        WHEN 'COMPLETE_20' THEN 'COMPLETION_5'
    END
WHERE code IN ('COMPLETE_1', 'COMPLETE_3', 'COMPLETE_5', 'COMPLETE_10', 'COMPLETE_20');

ALTER TABLE medal RENAME COLUMN icon_url TO icon_key;
ALTER TABLE medal ADD COLUMN category VARCHAR(30);
ALTER TABLE medal ADD COLUMN level INT;
ALTER TABLE medal ADD COLUMN threshold INT;

-- 위에서 바꾼 완주의 불꽃 다섯 행은 같은 code라 이름·설명 등만 덮어쓴다.
INSERT INTO medal (code, name, description, icon_key, category, level, threshold) VALUES
    ('COMPLETION_1', '완주의 불꽃', '챌린지 1회 완주', 'completion-1.png', 'COMPLETION', 1, 1),
    ('COMPLETION_2', '완주의 불꽃', '챌린지 3회 완주', 'completion-2.png', 'COMPLETION', 2, 3),
    ('COMPLETION_3', '완주의 불꽃', '챌린지 5회 완주', 'completion-3.png', 'COMPLETION', 3, 5),
    ('COMPLETION_4', '완주의 불꽃', '챌린지 10회 완주', 'completion-4.png', 'COMPLETION', 4, 10),
    ('COMPLETION_5', '완주의 불꽃', '챌린지 20회 완주', 'completion-5.png', 'COMPLETION', 5, 20),
    ('CERTIFICATION_1', '꾸준함의 불꽃', '인증 10회 승인', 'certification-1.png', 'CERTIFICATION', 1, 10),
    ('CERTIFICATION_2', '꾸준함의 불꽃', '인증 20회 승인', 'certification-2.png', 'CERTIFICATION', 2, 20),
    ('CERTIFICATION_3', '꾸준함의 불꽃', '인증 30회 승인', 'certification-3.png', 'CERTIFICATION', 3, 30),
    ('CERTIFICATION_4', '꾸준함의 불꽃', '인증 50회 승인', 'certification-4.png', 'CERTIFICATION', 4, 50),
    ('CERTIFICATION_5', '꾸준함의 불꽃', '인증 100회 승인', 'certification-5.png', 'CERTIFICATION', 5, 100),
    ('GROUP_COMPLETION_1', '함께의 불꽃', '5인 이상 챌린지 1회 완주', 'group-completion-1.png', 'GROUP_COMPLETION', 1, 1),
    ('GROUP_COMPLETION_2', '함께의 불꽃', '5인 이상 챌린지 2회 완주', 'group-completion-2.png', 'GROUP_COMPLETION', 2, 2),
    ('GROUP_COMPLETION_3', '함께의 불꽃', '5인 이상 챌린지 3회 완주', 'group-completion-3.png', 'GROUP_COMPLETION', 3, 3),
    ('GROUP_COMPLETION_4', '함께의 불꽃', '5인 이상 챌린지 5회 완주', 'group-completion-4.png', 'GROUP_COMPLETION', 4, 5),
    ('GROUP_COMPLETION_5', '함께의 불꽃', '5인 이상 챌린지 10회 완주', 'group-completion-5.png', 'GROUP_COMPLETION', 5, 10),
    ('HOST_1', '리더의 불꽃', '개설한 챌린지 1회 시작', 'host-1.png', 'HOST', 1, 1),
    ('HOST_2', '리더의 불꽃', '개설한 챌린지 2회 시작', 'host-2.png', 'HOST', 2, 2),
    ('HOST_3', '리더의 불꽃', '개설한 챌린지 3회 시작', 'host-3.png', 'HOST', 3, 3),
    ('HOST_4', '리더의 불꽃', '개설한 챌린지 5회 시작', 'host-4.png', 'HOST', 4, 5),
    ('HOST_5', '리더의 불꽃', '개설한 챌린지 10회 시작', 'host-5.png', 'HOST', 5, 10),
    ('PERFECT_COMPLETION_1', '퍼펙트 불꽃', '인증률 100%로 챌린지 1회 완주', 'perfect-completion-1.png', 'PERFECT_COMPLETION', 1, 1),
    ('PERFECT_COMPLETION_2', '퍼펙트 불꽃', '인증률 100%로 챌린지 2회 완주', 'perfect-completion-2.png', 'PERFECT_COMPLETION', 2, 2),
    ('PERFECT_COMPLETION_3', '퍼펙트 불꽃', '인증률 100%로 챌린지 3회 완주', 'perfect-completion-3.png', 'PERFECT_COMPLETION', 3, 3),
    ('PERFECT_COMPLETION_4', '퍼펙트 불꽃', '인증률 100%로 챌린지 5회 완주', 'perfect-completion-4.png', 'PERFECT_COMPLETION', 4, 5),
    ('PERFECT_COMPLETION_5', '퍼펙트 불꽃', '인증률 100%로 챌린지 10회 완주', 'perfect-completion-5.png', 'PERFECT_COMPLETION', 5, 10)
ON CONFLICT (code) DO UPDATE SET
    name = EXCLUDED.name,
    description = EXCLUDED.description,
    icon_key = EXCLUDED.icon_key,
    category = EXCLUDED.category,
    level = EXCLUDED.level,
    threshold = EXCLUDED.threshold;

-- 25개가 아닌 행이 남아 있으면 여기서 멈춘다. 모르는 행을 임의로 지우지 않는다.
ALTER TABLE medal ALTER COLUMN category SET NOT NULL;
ALTER TABLE medal ALTER COLUMN level SET NOT NULL;
ALTER TABLE medal ALTER COLUMN threshold SET NOT NULL;
ALTER TABLE medal ADD CONSTRAINT ck_medal_level CHECK (level BETWEEN 1 AND 5);
ALTER TABLE medal ADD CONSTRAINT ck_medal_threshold CHECK (threshold > 0);
CREATE UNIQUE INDEX uk_medal_category_level ON medal (category, level);

COMMENT ON COLUMN medal.name IS '메달 이름 (같은 종류는 레벨과 관계없이 같다)';
COMMENT ON COLUMN medal.description IS '획득 조건 설명';
COMMENT ON COLUMN medal.icon_key IS '아이콘 파일 이름 (메달 버킷·폴더 기준). 공개 URL은 서버가 만든다';
COMMENT ON COLUMN medal.category IS 'COMPLETION: 완주 누적, CERTIFICATION: 개인 인증 누적, GROUP_COMPLETION: 5인 이상 챌린지 완주, HOST: 방장 누적, PERFECT_COMPLETION: 100% 완주 누적';
COMMENT ON COLUMN medal.level IS '레벨 (1~5)';
COMMENT ON COLUMN medal.threshold IS '이 레벨을 받는 누적 횟수';
