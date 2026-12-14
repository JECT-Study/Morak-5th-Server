package com.morak.feature.certification.infrastructure.target;

import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets;
import com.morak.feature.challenge.application.query.ChallengeQuery;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantSummary;
import com.morak.feature.user.application.query.UserQuery;
import com.morak.feature.user.application.query.UserQuery.UserProfile;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 팀원 기록 패널 포트를 챌린지·참가·유저 모듈의 공개 조회 API로 연결한다. */
@Component
class ChallengeParticipationMemberRecordTargets implements CertificationMemberRecordTargets {

	private final ChallengeQuery challengeQuery;
	private final ParticipationQuery participationQuery;
	private final UserQuery userQuery;

	ChallengeParticipationMemberRecordTargets(ChallengeQuery challengeQuery, ParticipationQuery participationQuery,
			UserQuery userQuery) {
		this.challengeQuery = challengeQuery;
		this.participationQuery = participationQuery;
		this.userQuery = userQuery;
	}

	@Override
	public Optional<Window> findWindow(long challengeId) {
		return challengeQuery.findCertificationWindow(challengeId)
				.map(window -> new Window(window.startDate(), window.endDate()));
	}

	@Override
	public Optional<Member> findMember(long challengeId, long userId) {
		return participationQuery.findMembers(challengeId).stream()
				.filter(member -> member.userId() == userId)
				.findFirst()
				.map(member -> toMember(member, userQuery.findProfilesByIds(Set.of(userId))));
	}

	@Override
	public List<Member> findMembers(long challengeId) {
		List<ParticipantSummary> members = participationQuery.findMembers(challengeId);
		Map<Long, UserProfile> profiles = userQuery.findProfilesByIds(
				members.stream().map(ParticipantSummary::userId).collect(Collectors.toSet()));
		return members.stream().map(member -> toMember(member, profiles)).toList();
	}

	private static Member toMember(ParticipantSummary member, Map<Long, UserProfile> profiles) {
		UserProfile profile = profiles.get(member.userId());
		return new Member(member.participationId(), member.userId(), member.status(), member.role(),
				profile == null ? null : profile.nickname(), profile == null ? null : profile.profileImageUrl());
	}
}
