package com.morak.feature.chat.infrastructure.persistence;

import com.morak.feature.chat.application.query.ChatMessageQuery;
import com.morak.feature.chat.domain.entity.ChatMessageType;
import com.morak.feature.chat.domain.repository.ChatMessageRepository;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class ChatMessageQueryAdapter implements ChatMessageQuery {

	private final ChatMessageRepository messages;

	ChatMessageQueryAdapter(ChatMessageRepository messages) {
		this.messages = messages;
	}

	@Override
	public Optional<UserMessage> findUserMessage(long messageId) {
		return messages.findById(messageId)
				.filter(message -> message.getType() == ChatMessageType.USER)
				.map(message -> new UserMessage(message.getChallengeId(), message.getParticipationId(),
						message.getContent(), message.getReplyCertificationId(),
						message.getCreatedAt().toInstant(ZoneOffset.UTC)));
	}
}
