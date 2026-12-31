package com.morak.feature.chat.infrastructure.notification;

import com.morak.feature.challenge.application.query.ChallengeReadQuery;
import com.morak.feature.chat.application.port.out.ChatPushNotifier;
import com.morak.feature.notification.application.dto.PushBroadcast;
import com.morak.feature.notification.application.service.PushBroadcastService;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantInfo;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantSummary;
import com.morak.feature.user.application.query.UserQuery;
import com.morak.feature.user.application.query.UserQuery.UserProfile;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 채팅 메시지를 푸시 문구와 받는 사람으로 바꿔 알림 모듈에 넘긴다. 앱 안 알림함에는 남기지 않는다(메시지마다 쌓이면 다른
 * 알림이 묻힌다).
 *
 * TODO(D-71): 받는 사람·문구·길이 제한은 위키에 없는 제안이다.
 */
@Component
class NotificationChatPushNotifier implements ChatPushNotifier {

	static final int MAX_PREVIEW_LENGTH = 100;

	private final PushBroadcastService pushes;
	private final ParticipationQuery participationQuery;
	private final ChallengeReadQuery challengeQuery;
	private final UserQuery userQuery;

	NotificationChatPushNotifier(
			PushBroadcastService pushes,
			ParticipationQuery participationQuery,
			ChallengeReadQuery challengeQuery,
			UserQuery userQuery) {
		this.pushes = pushes;
		this.participationQuery = participationQuery;
		this.challengeQuery = challengeQuery;
		this.userQuery = userQuery;
	}

	@Override
	public void messagePosted(Long challengeId, Long senderParticipationId, String content) {
		pushes.requestAfterCommit(() -> broadcast(challengeId, senderParticipationId, content));
	}

	/** 푸시 스레드에서 실행된다. 보낼 대상이 없으면 empty. */
	private Optional<PushBroadcast> broadcast(Long challengeId, Long senderParticipationId, String content) {
		List<Long> recipients = participationQuery.findParticipants(challengeId, Set.of("ACTIVE")).stream()
				.filter(participant -> !participant.participationId().equals(senderParticipationId))
				.map(ParticipantSummary::userId)
				.toList();
		if (recipients.isEmpty()) {
			return Optional.empty();
		}
		return challengeQuery.findById(challengeId)
				.map(challenge -> new PushBroadcast(
						recipients,
						challenge.title(),
						senderName(senderParticipationId) + ": " + preview(content),
						"/challenges/" + challengeId + "/chat"));
	}

	private String senderName(Long participationId) {
		ParticipantInfo sender = participationQuery.findParticipantsByIds(Set.of(participationId)).get(participationId);
		UserProfile profile = sender == null
				? null
				: userQuery.findProfilesByIds(Set.of(sender.userId())).get(sender.userId());
		return profile == null || profile.nickname() == null ? "팀원" : profile.nickname();
	}

	/** 이모지가 반으로 잘리지 않게 코드 포인트 단위로 자른다. */
	private static String preview(String content) {
		if (content.codePointCount(0, content.length()) <= MAX_PREVIEW_LENGTH) {
			return content;
		}
		return content.substring(0, content.offsetByCodePoints(0, MAX_PREVIEW_LENGTH)) + "…";
	}
}
