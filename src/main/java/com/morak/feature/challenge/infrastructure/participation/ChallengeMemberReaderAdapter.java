package com.morak.feature.challenge.infrastructure.participation;

import com.morak.feature.challenge.application.port.out.ChallengeMemberReader;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantSummary;
import com.morak.feature.user.application.query.UserQuery;
import com.morak.feature.user.application.query.UserQuery.UserProfile;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 참가 도메인의 참여 확정자 목록에 사용자 프로필(닉네임·프로필 사진)을 붙인다. */
@Component
class ChallengeMemberReaderAdapter implements ChallengeMemberReader {

	/** {@code ParticipationQuery.findMembers}는 폐지된 EXPEL_NOTICED도 돌려주므로 포트 계약에 맞게 한 번 더 거른다. */
	private static final Set<String> MEMBER_STATUSES = Set.of("ACTIVE", "COMPLETED", "EARLY_ENDED");

	private final ParticipationQuery participationQuery;
	private final UserQuery userQuery;

	ChallengeMemberReaderAdapter(ParticipationQuery participationQuery, UserQuery userQuery) {
		this.participationQuery = participationQuery;
		this.userQuery = userQuery;
	}

	@Override
	public List<ChallengeMember> findMembers(long challengeId) {
		List<ParticipantSummary> members = participationQuery.findMembers(challengeId).stream()
				.filter(member -> MEMBER_STATUSES.contains(member.status()))
				.toList();
		if (members.isEmpty()) {
			return List.of();
		}
		Set<Long> userIds = members.stream().map(ParticipantSummary::userId).collect(Collectors.toSet());
		Map<Long, UserProfile> profiles = userQuery.findProfilesByIds(userIds);
		return members.stream().map(member -> {
			UserProfile profile = profiles.get(member.userId());
			return new ChallengeMember(member.userId(), profile == null ? null : profile.nickname(),
					profile == null ? null : profile.profileImageUrl(), member.role());
		}).toList();
	}
}
