package com.morak.feature.chat.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** 참가자 도메인에서 채팅에 필요한 정보만 읽어오는 포트. */
public interface ChatParticipantReader {

	/**
	 * 채팅방 이용 대상(ACTIVE, EXPEL_NOTICED, COMPLETED) 참가자만 반환한다. 없으면 empty.
	 * 이 중 전송까지 가능한 것은 ACTIVE뿐이다.
	 */
	Optional<ChatParticipant> findChatParticipant(Long challengeId, Long userId);

	/**
	 * 채팅 기록을 읽을 수 있는 참가자. {@link #findChatParticipant}에 더해 퇴장(EXPELLED)·조기 종료(EARLY_ENDED)한
	 * 참가자도 반환한다(위키 §4.7: 종료·퇴장 후에는 읽기 전용). 전송·실시간 구독은 여전히 {@link #findChatParticipant}로 판단한다.
	 */
	default Optional<ChatParticipant> findReadableParticipant(Long challengeId, Long userId) {
		return findChatParticipant(challengeId, userId);
	}

	/** participationId -> 보낸 사람 표시 정보. 찾을 수 없는 participationId는 결과에 없다. */
	Map<Long, ChatSender> findSenders(Collection<Long> participationIds);

	Optional<LocalDate> findChallengeEndDate(Long challengeId);

	/** @param endedAt 퇴장·종료된 시각. 아직 참여 중이면 null */
	record ChatParticipant(Long participationId, Long userId, String role, String status, Instant endedAt) {

		public ChatParticipant(Long participationId, Long userId, String role, String status) {
			this(participationId, userId, role, status, null);
		}

		public boolean isActive() {
			return "ACTIVE".equals(status);
		}

		/** 퇴장한 참가자는 퇴장 시점까지의 채팅만 읽는다. */
		public boolean isExpelled() {
			return "EXPELLED".equals(status);
		}
	}

	record ChatSender(Long userId, String nickname, String profileImageUrl, String role) {}
}
