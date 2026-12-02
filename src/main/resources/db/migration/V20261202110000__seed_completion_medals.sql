-- 완주 횟수 메달 7종(위키 §4.1: 완주 1·3·5·10·20·30·50회). code는 COMPLETE_N이고 코드의 CompletionMedal enum과 같아야 한다.
-- 이름·설명은 위키에 없어 임시 문구다(TODO(D-51)). 이미지는 FE가 code로 매칭하므로 icon_url은 비워 둔다.
INSERT INTO medal (code, name, description, icon_url)
SELECT v.code, v.name, v.description, NULL
FROM (VALUES
    ('COMPLETE_1',  '완주 1회',  '챌린지를 1회 완주했어요.'),
    ('COMPLETE_3',  '완주 3회',  '챌린지를 3회 완주했어요.'),
    ('COMPLETE_5',  '완주 5회',  '챌린지를 5회 완주했어요.'),
    ('COMPLETE_10', '완주 10회', '챌린지를 10회 완주했어요.'),
    ('COMPLETE_20', '완주 20회', '챌린지를 20회 완주했어요.'),
    ('COMPLETE_30', '완주 30회', '챌린지를 30회 완주했어요.'),
    ('COMPLETE_50', '완주 50회', '챌린지를 50회 완주했어요.')
) AS v(code, name, description)
WHERE NOT EXISTS (SELECT 1 FROM medal m WHERE m.code = v.code);
