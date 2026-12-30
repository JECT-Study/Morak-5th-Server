-- 탈퇴 3개월 뒤 기록 삭제(D-70)를 마친 시각. NULL이면 아직 삭제 전이다.
ALTER TABLE users ADD COLUMN records_purged_at TIMESTAMP(6);

COMMENT ON COLUMN users.records_purged_at IS '탈퇴 후 보관 기간이 끝나 기록을 삭제한 시각 (NULL = 삭제 전)';
