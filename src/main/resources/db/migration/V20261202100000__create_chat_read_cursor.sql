-- 채팅방 목록의 "안 읽은 메시지 수"용: 사용자가 챌린지 채팅방에서 마지막으로 읽은 메시지.
-- 참가자는 다른 도메인이라 FK 없이 ID만 저장한다. 커서는 앞으로만 움직인다.
CREATE TABLE chat_read_cursor (
    challenge_id         BIGINT       NOT NULL,
    user_id              BIGINT       NOT NULL,
    last_read_message_id BIGINT       NOT NULL,
    updated_at           TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (challenge_id, user_id)
);

COMMENT ON TABLE chat_read_cursor IS '채팅방 읽음 위치(안 읽은 메시지 수 계산용)';
