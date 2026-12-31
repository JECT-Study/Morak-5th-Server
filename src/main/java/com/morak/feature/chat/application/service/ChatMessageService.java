package com.morak.feature.chat.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.feature.chat.application.dto.ChatMessageResult;
import com.morak.feature.chat.application.dto.ChatMessageResult.Reply;
import com.morak.feature.chat.application.dto.ChatMessageResult.Sender;
import com.morak.feature.chat.application.port.out.ChatCertificationReader;
import com.morak.feature.chat.application.port.out.ChatCertificationReader.ReplyTarget;
import com.morak.feature.chat.application.port.out.ChatParticipantReader;
import com.morak.feature.chat.application.port.out.ChatParticipantReader.ChatParticipant;
import com.morak.feature.chat.application.port.out.ChatParticipantReader.ChatSender;
import com.morak.feature.chat.application.port.out.ChatPushNotifier;
import com.morak.feature.chat.domain.entity.ChatMessage;
import com.morak.feature.chat.domain.exception.ChatErrorCode;
import com.morak.feature.chat.domain.repository.ChatMessageRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatMessageService {

	public static final int DEFAULT_LIMIT = 30;
	public static final int MAX_LIMIT = 100;
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	private final ChatMessageRepository messageRepository;
	private final ChatParticipantReader participantReader;
	private final ChatCertificationReader certificationReader;
	private final ChatPushNotifier pushNotifier;
	private final Clock clock;

	public ChatMessageService(
			ChatMessageRepository messageRepository,
			ChatParticipantReader participantReader,
			ChatCertificationReader certificationReader,
			ChatPushNotifier pushNotifier,
			Clock clock) {
		this.messageRepository = messageRepository;
		this.participantReader = participantReader;
		this.certificationReader = certificationReader;
		this.pushNotifier = pushNotifier;
		this.clock = clock;
	}

	/**
	 * 메시지 전송. 참여중(ACTIVE)이고 챌린지 종료일 다음 날 00:00(KST) 전일 때만 가능.
	 * 같은 참가자가 같은 clientMessageId로 다시 보내면 새로 저장하지 않고 이미 저장된 메시지를 돌려준다(멱등).
	 *
	 * 퇴장 공지~퇴장(EXPEL_NOTICED)은 읽기만 허용한다(백엔드 위키 D-11).
	 *
	 * TODO: 위키의 종료 기준은 "최종 결과 확정일 24:00"이지만 정산(finalized_at)이 생기기 전까지는 챌린지 종료일을 기준으로 한다.
	 */
	@Transactional
	public ChatMessageResult send(
			Long challengeId, Long userId, UUID clientMessageId, String content, Long replyCertificationId) {
		ChatParticipant participant = requireParticipant(challengeId, userId);
		if (!participant.isActive()) {
			throw new BusinessException(ChatErrorCode.SEND_FORBIDDEN);
		}
		if (isClosed(challengeId)) {
			throw new BusinessException(ChatErrorCode.CHAT_CLOSED);
		}
		if (clientMessageId == null) {
			throw new BusinessException(ChatErrorCode.INVALID_CLIENT_MESSAGE_ID);
		}
		if (content == null || content.isBlank() || content.length() > ChatMessage.MAX_CONTENT_LENGTH) {
			throw new BusinessException(ChatErrorCode.INVALID_MESSAGE);
		}

		Optional<ChatMessage> existing = messageRepository
				.findByParticipationIdAndClientMessageId(participant.participationId(), clientMessageId);
		ChatMessage message = existing.orElseGet(() -> {
			requireReplyTarget(challengeId, replyCertificationId);
			ChatMessage saved = messageRepository.save(ChatMessage.user(
					challengeId,
					participant.participationId(),
					clientMessageId,
					content,
					replyCertificationId,
					LocalDateTime.now(clock.withZone(ZoneOffset.UTC))));
			// 재전송(existing)에는 다시 알리지 않는다.
			pushNotifier.messagePosted(challengeId, participant.participationId(), content);
			return saved;
		});
		return toResults(challengeId, List.of(message)).get(0);
	}

	/**
	 * 서버 안내(SYSTEM) 메시지를 남긴다(위키 §4.7: 판정 경고 누적 안내). 다른 도메인의 배치가 부르며 그 트랜잭션에 함께 묶인다.
	 * 중복 방지는 부르는 쪽이 한다.
	 *
	 * <p>shortcut: 저장만 하고 STOMP로 바로 내보내지 않는다. 구독 중인 화면은 다음 조회(after 커서) 때 받는다. 실시간 표시가 필요하면 커밋 뒤
	 * 이벤트로 내보낸다.
	 */
	@Transactional
	public void postSystem(Long challengeId, String content) {
		if (content == null || content.isBlank() || content.length() > ChatMessage.MAX_CONTENT_LENGTH) {
			throw new BusinessException(ChatErrorCode.INVALID_MESSAGE);
		}
		messageRepository.save(ChatMessage.system(challengeId, content, LocalDateTime.now(clock.withZone(ZoneOffset.UTC))));
	}

	/**
	 * 메시지 조회. 반환은 항상 id 오름차순.
	 *
	 * <p>퇴장(EXPELLED)한 참가자는 퇴장 시각까지의 메시지만 읽는다(위키 §4.7). 조기 종료(EARLY_ENDED)·정상 종료 참가자는 전체를
	 * 읽는다. 읽기 범위는 "퇴장 시각 이전 마지막 메시지 ID"로 잘라 커서 조회와 함께 쓴다.
	 */
	@Transactional(readOnly = true)
	public List<ChatMessageResult> list(Long challengeId, Long userId, Long before, Long after, Integer limit) {
		if (before != null && after != null) {
			throw new BusinessException(ChatErrorCode.INVALID_CURSOR);
		}
		ChatParticipant participant = participantReader.findReadableParticipant(challengeId, userId)
				.orElseThrow(() -> new BusinessException(ChatErrorCode.NOT_PARTICIPANT));
		int size = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limit, MAX_LIMIT));

		// 이 id 이하만 읽을 수 있다. 제한이 없으면 Long.MAX_VALUE.
		final long lastReadableId;
		if (participant.isExpelled()) {
			if (participant.endedAt() == null) {
				return List.of();
			}
			Optional<Long> lastId = messageRepository.findLastIdAtOrBefore(
					challengeId, LocalDateTime.ofInstant(participant.endedAt(), ZoneOffset.UTC));
			if (lastId.isEmpty()) {
				return List.of();
			}
			lastReadableId = lastId.get();
		} else {
			lastReadableId = Long.MAX_VALUE;
		}

		List<ChatMessage> messages;
		if (after != null) {
			messages = messageRepository.findAfter(challengeId, after, size).stream()
					.filter(message -> message.getId() <= lastReadableId)
					.toList();
		} else {
			long beforeLimit = lastReadableId == Long.MAX_VALUE ? Long.MAX_VALUE : lastReadableId + 1;
			long beforeId = before == null ? beforeLimit : Math.min(before, beforeLimit);
			messages = new ArrayList<>(beforeId == Long.MAX_VALUE
					? messageRepository.findLatest(challengeId, size)
					: messageRepository.findBefore(challengeId, beforeId, size));
			Collections.reverse(messages);
		}
		return toResults(challengeId, messages);
	}

	private ChatParticipant requireParticipant(Long challengeId, Long userId) {
		return participantReader.findChatParticipant(challengeId, userId)
				.orElseThrow(() -> new BusinessException(ChatErrorCode.NOT_PARTICIPANT));
	}

	private void requireReplyTarget(Long challengeId, Long replyCertificationId) {
		if (replyCertificationId == null) {
			return;
		}
		if (!certificationReader.findReplyTargets(challengeId, Set.of(replyCertificationId))
				.containsKey(replyCertificationId)) {
			throw new BusinessException(ChatErrorCode.INVALID_REPLY_TARGET);
		}
	}

	private boolean isClosed(Long challengeId) {
		LocalDate endDate = participantReader.findChallengeEndDate(challengeId)
				.orElseThrow(() -> new BusinessException(ChatErrorCode.CHALLENGE_NOT_FOUND));
		return !clock.instant().isBefore(endDate.plusDays(1).atStartOfDay(KST).toInstant());
	}

	private List<ChatMessageResult> toResults(Long challengeId, List<ChatMessage> messages) {
		Set<Long> replyIds = new HashSet<>();
		messages.stream()
				.map(ChatMessage::getReplyCertificationId)
				.filter(Objects::nonNull)
				.forEach(replyIds::add);
		Map<Long, ReplyTarget> replyTargets = certificationReader.findReplyTargets(challengeId, replyIds);

		Set<Long> participationIds = new HashSet<>();
		messages.stream()
				.map(ChatMessage::getParticipationId)
				.filter(Objects::nonNull)
				.forEach(participationIds::add);
		replyTargets.values().forEach(target -> participationIds.add(target.authorParticipationId()));
		Map<Long, ChatSender> senders = participantReader.findSenders(participationIds);

		return messages.stream()
				.map(message -> toResult(message, senders, replyTargets))
				.toList();
	}

	private ChatMessageResult toResult(
			ChatMessage message, Map<Long, ChatSender> senders, Map<Long, ReplyTarget> replyTargets) {
		return new ChatMessageResult(
				message.getId(),
				message.getType(),
				message.getClientMessageId(),
				toSender(senders.get(message.getParticipationId())),
				message.getContent(),
				toReply(message.getReplyCertificationId(), senders, replyTargets),
				message.getCreatedAt().toInstant(ZoneOffset.UTC));
	}

	private Sender toSender(ChatSender sender) {
		if (sender == null) {
			return null;
		}
		return new Sender(sender.userId(), sender.nickname(), sender.profileImageUrl(), sender.role());
	}

	private Reply toReply(Long certificationId, Map<Long, ChatSender> senders, Map<Long, ReplyTarget> replyTargets) {
		if (certificationId == null) {
			return null;
		}
		ReplyTarget target = replyTargets.get(certificationId);
		if (target == null) {
			return new Reply(certificationId, null, null);
		}
		ChatSender author = senders.get(target.authorParticipationId());
		return new Reply(certificationId, author == null ? null : author.nickname(), target.certDate());
	}
}
