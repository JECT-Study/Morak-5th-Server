-- 메달 지급(D-50). 같은 메달은 사용자당 한 번만 받는다(위키 §4.1 "받은 메달은 유지한다").
-- 지금까지 user_medal 행을 넣는 코드가 없어 중복 행이 없다고 보고 유니크를 바로 바꾼다.

DROP INDEX uk_user_medal;
CREATE UNIQUE INDEX uk_user_medal ON user_medal (user_id, medal_id);

COMMENT ON COLUMN user_medal.challenge_id IS '메달을 받게 한 챌린지 ID (challenge 도메인, ID 참조). 개인 인증 메달은 기준에 닿은 승인 인증의 챌린지';

-- 방장 메달은 정상 종료 때 종료 시점의 방장에게 준다(위키 §4.1, O-25). 설명 문구를 그 기준에 맞춘다.
UPDATE medal SET description = '방장으로 챌린지 ' || threshold || '회 완주' WHERE category = 'HOST';
