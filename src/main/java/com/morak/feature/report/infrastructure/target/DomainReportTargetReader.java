package com.morak.feature.report.infrastructure.target;

import com.morak.feature.certification.application.query.CertificationQuery;
import com.morak.feature.certification.application.query.CertificationQuery.CertificationContent;
import com.morak.feature.challenge.application.query.ChallengeQuery;
import com.morak.feature.chat.application.query.ChatMessageQuery;
import com.morak.feature.chat.application.query.ChatMessageQuery.UserMessage;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.MyParticipation;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantInfo;
import com.morak.feature.report.application.port.out.ReportTargetReader;
import com.morak.feature.user.application.query.UserQuery;
import com.morak.feature.user.application.query.UserQuery.UserProfile;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 신고 대상 포트를 각 모듈의 공개 조회 API로 연결한다. 열람 범위는 인증 피드·채팅 조회와 같다. */
@Component
class DomainReportTargetReader implements ReportTargetReader {

	/** 인증 피드 조회 범위(ReadCertificationFeedService)와 같다. */
	private static final Set<String> FEED_STATUSES = Set.of("ACTIVE", "COMPLETED", "EARLY_ENDED");
	/** 채팅 기록 열람 범위(ParticipationChatReaderAdapter)와 같다. */
	private static final Set<String> CHAT_STATUSES =
			Set.of("ACTIVE", "EXPEL_NOTICED", "COMPLETED", "EXPELLED", "EARLY_ENDED");
	private static final Set<String> APPROVED = Set.of("APPROVED", "AUTO_APPROVED");

	private final CertificationQuery certifications;
	private final ChatMessageQuery messages;
	private final ParticipationQuery participations;
	private final ChallengeQuery challenges;
	private final UserQuery users;

	DomainReportTargetReader(CertificationQuery certifications, ChatMessageQuery messages,
			ParticipationQuery participations, ChallengeQuery challenges, UserQuery users) {
		this.certifications = certifications;
		this.messages = messages;
		this.participations = participations;
		this.challenges = challenges;
		this.users = users;
	}

	@Override
	public Optional<Target> certification(long viewerUserId, long certificationId) {
		Optional<CertificationContent> found = certifications.findContent(certificationId)
				.filter(c -> participations.findMyParticipation(c.challengeId(), viewerUserId)
						.filter(mine -> FEED_STATUSES.contains(mine.status()))
						// 다른 사람의 인증은 승인된 것만 보인다. 본인 것은 뒤에서 본인 신고로 거절한다.
						.filter(mine -> APPROVED.contains(c.status()) || mine.participationId() == c.participationId())
						.isPresent());
		return found.flatMap(c -> author(c.participationId()).map(author -> new Target(author.userId(),
				author.nickname(), c.challengeId(), title(c.challengeId()), c.content(), c.imageKey(),
				c.submittedAt(), c.certDate(), certificationId)));
	}

	@Override
	public Optional<Target> chatMessage(long viewerUserId, long messageId) {
		Optional<UserMessage> found = messages.findUserMessage(messageId)
				.filter(message -> participations.findMyParticipation(message.challengeId(), viewerUserId)
						.filter(mine -> readable(mine, message))
						.isPresent());
		return found.flatMap(message -> author(message.participationId()).map(author -> {
			Optional<CertificationContent> replied = Optional.ofNullable(message.replyCertificationId())
					.flatMap(certifications::findContent);
			return new Target(author.userId(), author.nickname(), message.challengeId(),
					title(message.challengeId()), message.content(),
					replied.map(CertificationContent::imageKey).orElse(null), message.createdAt(),
					replied.map(CertificationContent::certDate).orElse(null), message.replyCertificationId());
		}));
	}

	@Override
	public Optional<Target> profile(long userId) {
		if (!users.isProfileVisible(userId)) {
			return Optional.empty();
		}
		UserProfile profile = users.findProfilesByIds(List.of(userId)).get(userId);
		return Optional.of(new Target(userId, profile.nickname(), null, null, users.findBio(userId).orElse(null),
				profile.profileImageUrl(), null, null, null));
	}

	/** 퇴장한 참가자는 퇴장 시각까지의 메시지만 볼 수 있다(위키 §4.7). */
	private static boolean readable(MyParticipation mine, UserMessage message) {
		if (!CHAT_STATUSES.contains(mine.status())) {
			return false;
		}
		return !"EXPELLED".equals(mine.status())
				|| mine.endedAt() != null && !message.createdAt().isAfter(mine.endedAt());
	}

	private Optional<Author> author(long participationId) {
		ParticipantInfo info = participations.findParticipantsByIds(List.of(participationId)).get(participationId);
		if (info == null) {
			return Optional.empty();
		}
		Map<Long, UserProfile> profiles = users.findProfilesByIds(List.of(info.userId()));
		UserProfile profile = profiles.get(info.userId());
		return Optional.of(new Author(info.userId(), profile == null ? null : profile.nickname()));
	}

	private String title(long challengeId) {
		return challenges.findTitle(challengeId).orElse(null);
	}

	private record Author(long userId, String nickname) {}
}
