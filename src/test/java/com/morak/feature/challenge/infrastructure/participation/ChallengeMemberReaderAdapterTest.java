package com.morak.feature.challenge.infrastructure.participation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.morak.feature.challenge.application.port.out.ChallengeMemberReader.ChallengeMember;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantSummary;
import com.morak.feature.user.application.query.UserQuery;
import com.morak.feature.user.application.query.UserQuery.UserProfile;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChallengeMemberReaderAdapterTest {

	private static final Instant T0 = Instant.parse("2026-11-01T10:00:00Z");

	private final ParticipationQuery participationQuery = mock(ParticipationQuery.class);
	private final UserQuery userQuery = mock(UserQuery.class);
	private final ChallengeMemberReaderAdapter adapter = new ChallengeMemberReaderAdapter(participationQuery, userQuery);

	@Test
	void attachesProfilesKeepingJoinOrder() {
		when(participationQuery.findMembers(10L)).thenReturn(List.of(
				new ParticipantSummary(100L, 1L, "HOST", "ACTIVE", T0),
				new ParticipantSummary(101L, 2L, "DEPUTY", "ACTIVE", T0.plusSeconds(60))));
		when(userQuery.findProfilesByIds(Set.of(1L, 2L))).thenReturn(Map.of(
				1L, new UserProfile(1L, "방장", "https://img.test/1"),
				2L, new UserProfile(2L, "부방장", null)));

		List<ChallengeMember> members = adapter.findMembers(10L);

		assertEquals(List.of(
				new ChallengeMember(1L, "방장", "https://img.test/1", "HOST"),
				new ChallengeMember(2L, "부방장", null, "DEPUTY")), members);
	}

	@Test
	void leavesProfileFieldsNullWhenUserIsMissing() {
		when(participationQuery.findMembers(10L)).thenReturn(List.of(new ParticipantSummary(100L, 1L, "HOST", "ACTIVE", T0)));
		when(userQuery.findProfilesByIds(Set.of(1L))).thenReturn(Map.of());

		assertEquals(List.of(new ChallengeMember(1L, null, null, "HOST")), adapter.findMembers(10L));
	}

	@Test
	void excludesRetiredExpelNoticedStatus() {
		when(participationQuery.findMembers(10L)).thenReturn(List.of(
				new ParticipantSummary(100L, 1L, "HOST", "ACTIVE", T0),
				new ParticipantSummary(101L, 2L, "MEMBER", "EXPEL_NOTICED", T0.plusSeconds(60))));
		when(userQuery.findProfilesByIds(Set.of(1L))).thenReturn(Map.of(1L, new UserProfile(1L, "방장", null)));

		assertEquals(List.of(new ChallengeMember(1L, "방장", null, "HOST")), adapter.findMembers(10L));
	}

	@Test
	void skipsUserLookupWhenNoMembers() {
		when(participationQuery.findMembers(10L)).thenReturn(List.of());

		assertEquals(List.of(), adapter.findMembers(10L));
		verifyNoInteractions(userQuery);
	}
}
