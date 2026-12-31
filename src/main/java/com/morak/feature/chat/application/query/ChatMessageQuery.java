package com.morak.feature.chat.application.query;

import java.time.Instant;
import java.util.Optional;

/** 다른 모듈(신고)에 공개하는 채팅 메시지 조회 API. */
public interface ChatMessageQuery {

	/** 참가자가 보낸 메시지(USER). 없거나 시스템 메시지면 empty. 열람 권한은 부르는 쪽이 본다. */
	Optional<UserMessage> findUserMessage(long messageId);

	/** @param replyCertificationId 인증 스토리 답글이 아니면 null */
	record UserMessage(long challengeId, long participationId, String content, Long replyCertificationId,
			Instant createdAt) {}
}
