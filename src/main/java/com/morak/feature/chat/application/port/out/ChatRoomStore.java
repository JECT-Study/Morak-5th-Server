package com.morak.feature.chat.application.port.out;

import com.morak.feature.chat.domain.entity.ChatMessageType;
import java.time.Instant;
import java.util.Optional;

/** 채팅방 목록용 마지막 메시지·안 읽은 수 조회와 읽음 위치 저장. */
public interface ChatRoomStore {

	/** 채팅방의 마지막 메시지. {@code until}이 있으면 그 시각(포함) 이전 메시지만 본다. 메시지가 없으면 empty. */
	Optional<LastMessage> findLastMessage(long challengeId, Instant until);

	/**
	 * 안 읽은 메시지 수(최대 {@link #MAX_UNREAD}). 내 읽음 위치 이후, 내가 합류한 뒤에 올라온, 내가 보내지 않은 메시지만 센다.
	 * 시스템 메시지도 센다.
	 */
	int countUnread(long challengeId, long userId, long participationId, Instant joinedAt);

	/** 읽음 위치를 앞으로만 옮긴다(이미 더 뒤까지 읽었으면 그대로). */
	void advanceReadCursor(long challengeId, long userId, long messageId, Instant now);

	/** 안 읽은 수 상한. 이 값이면 "999+"로 보여 준다. */
	int MAX_UNREAD = 1000;

	record LastMessage(long id, ChatMessageType type, String content, Instant createdAt) {}
}
