package com.morak.feature.challenge.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.common.exception.RateLimitedException;
import com.morak.feature.challenge.application.dto.query.ListChallengesQuery;
import com.morak.feature.challenge.application.port.out.ChallengeMemberReader;
import com.morak.feature.challenge.application.port.out.ChallengeMemberReader.ChallengeMember;
import com.morak.feature.challenge.application.port.out.ChallengeParticipationReader;
import com.morak.feature.challenge.application.port.out.InviteCodeAttemptLimiter;
import com.morak.feature.challenge.application.port.out.InviteCodeAttemptLimiter.Decision;
import com.morak.feature.challenge.application.query.ChallengeReadQuery;
import com.morak.feature.challenge.application.query.ChallengeReadQuery.ChallengeDetail;
import com.morak.feature.challenge.application.query.ChallengeReadQuery.ChallengeSummary;
import com.morak.feature.challenge.domain.enums.ChallengeCategory;
import com.morak.feature.challenge.domain.enums.ChallengeStatus;
import com.morak.feature.challenge.domain.enums.ChallengeVisibility;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReadChallengeServiceTest {

	private final ChallengeReadQuery challenges = mock(ChallengeReadQuery.class);
	private final ChallengeParticipationReader participations = mock(ChallengeParticipationReader.class);
	private final ChallengeCoverImages coverImages = mock(ChallengeCoverImages.class);
	private final InviteCodeAttemptLimiter attemptLimiter = mock(InviteCodeAttemptLimiter.class);
	private final ChallengeMemberReader members = mock(ChallengeMemberReader.class);
	private final ReadChallengeService service =
			new ReadChallengeService(challenges, participations, coverImages, attemptLimiter, members);

	@BeforeEach
	void allowInviteCodeAttempts() {
		when(attemptLimiter.tryAcquire(anyLong())).thenReturn(Decision.allow());
	}

	@Test
	void returnsNextCursorFromLastReturnedRowWhenMoreResultsExist() {
		when(challenges.findRecruitingPublic(ChallengeCategory.READING, "책", 40L, 3)).thenReturn(List.of(
				new ChallengeSummary(39, "독서 A", "함께 읽어요", ChallengeCategory.READING, LocalDate.now(), LocalDate.now().plusDays(6), 3, 1, 1000, null),
				new ChallengeSummary(38, "독서 B", null, ChallengeCategory.READING, LocalDate.now(), LocalDate.now().plusDays(6), 3, 1, 0, null),
				new ChallengeSummary(37, "독서 C", null, ChallengeCategory.READING, LocalDate.now(), LocalDate.now().plusDays(6), 3, 1, 0, null)));

		var page = service.list(new ListChallengesQuery(ChallengeCategory.READING, "책", 40L, 2));

		assertEquals(2, page.items().size());
		assertEquals("함께 읽어요", page.items().getFirst().description());
		assertEquals(1000, page.items().getFirst().pointAmount());
		assertEquals(38L, page.nextCursor());
		assertTrue(page.hasNext());
	}

	@Test
	void rejectsOversizedPageBeforeQuerying() {
		BusinessException error = assertThrows(BusinessException.class,
				() -> service.list(new ListChallengesQuery(null, null, null, 101)));
		assertEquals(CommonErrorCode.INVALID_REQUEST, error.getErrorCode());
		verifyNoInteractions(challenges);
	}

	@Test
	void allowsAnonymousToReadPublicChallengeButCannotApply() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 10L)));

		var result = service.get(10L, null);

		assertFalse(result.canApply());
		assertEquals(null, result.myParticipationStatus());
		assertEquals("123456", result.inviteCode());
	}

	@Test
	void anonymousCannotReadPrivateChallenge() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));

		BusinessException error = assertThrows(BusinessException.class, () -> service.get(10L, null));

		assertEquals(ChallengeErrorCode.PRIVATE_CHALLENGE_FORBIDDEN, error.getErrorCode());
	}

	@Test
	void includesParticipantsInJoinOrderForAnonymousOnPublicChallenge() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L)));
		var host = new ChallengeMember(20L, "방장", "https://img.test/host", "HOST");
		var deputy = new ChallengeMember(31L, "부방장", null, "DEPUTY");
		when(members.findMembers(10L)).thenReturn(List.of(host, deputy));

		var result = service.get(10L, null);

		assertEquals(List.of(host, deputy), result.participants());
	}

	@Test
	void includesParticipantsWhenEnteringPrivateChallengeByInviteCode() {
		when(challenges.findByInviteCode("123456")).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.empty());
		var host = new ChallengeMember(20L, "방장", null, "HOST");
		when(members.findMembers(10L)).thenReturn(List.of(host));

		var result = service.getByInviteCode("123456", 30L);

		assertEquals(List.of(host), result.participants());
	}

	@ParameterizedTest
	@ValueSource(strings = {"REJECTED", "INVALIDATED", "DISCARDED"})
	void hidesPrivateChallengeParticipantsFromNotAdmittedApplicant(String status) {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.of(status));

		var result = service.get(10L, 30L);

		assertEquals(List.of(), result.participants());
		verifyNoInteractions(members);
	}

	@Test
	void showsPrivateChallengeParticipantsToPendingApplicant() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.of("PENDING"));
		var host = new ChallengeMember(20L, "방장", null, "HOST");
		when(members.findMembers(10L)).thenReturn(List.of(host));

		assertEquals(List.of(host), service.get(10L, 30L).participants());
	}

	@Test
	void showsPublicChallengeParticipantsToRejectedApplicant() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.of("REJECTED"));
		var host = new ChallengeMember(20L, "방장", null, "HOST");
		when(members.findMembers(10L)).thenReturn(List.of(host));

		assertEquals(List.of(host), service.get(10L, 30L).participants());
	}

	@Test
	void doesNotReadParticipantsWhenPrivateChallengeIsForbidden() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.empty());

		assertThrows(BusinessException.class, () -> service.get(10L, 30L));

		verifyNoInteractions(members);
	}

	@Test
	void allowsPrivateChallengeForApplicant() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.of("PENDING"));
		when(coverImages.urls(List.of("challenges/test"))).thenReturn(Map.of("challenges/test", "https://storage.test/signed"));

		var result = service.get(10L, 30L);

		assertEquals("PENDING", result.myParticipationStatus());
		assertEquals("123456", result.inviteCode());
		assertEquals("함께 읽어요", result.description());
		assertEquals("https://storage.test/signed", result.coverImageUrl());
		assertFalse(result.canApply());
	}

	@Test
	void rejectsPrivateChallengeForNonApplicant() {
		when(challenges.findById(10L)).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.empty());

		BusinessException error = assertThrows(BusinessException.class, () -> service.get(10L, 30L));

		assertEquals(ChallengeErrorCode.PRIVATE_CHALLENGE_FORBIDDEN, error.getErrorCode());
		verifyNoInteractions(coverImages);
	}

	@Test
	void allowsPrivateChallengeByInviteCodeForNonApplicantWithoutJoining() {
		when(challenges.findByInviteCode("123456")).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.empty());

		var result = service.getByInviteCode("123456", 30L);

		assertEquals(10L, result.id());
		assertEquals(null, result.myParticipationStatus());
		assertTrue(result.canApply());
	}

	@Test
	void findsChallengeByUppercaseAlphanumericInviteCodeWithoutCountingFailure() {
		when(challenges.findByInviteCode("AB12CZ")).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.empty());

		var result = service.getByInviteCode("AB12CZ", 30L);

		assertEquals(10L, result.id());
		verify(attemptLimiter).release(30L, false);
	}

	@Test
	void showsMyStatusWhenEnteringByInviteCode() {
		when(challenges.findByInviteCode("123456")).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L)));
		when(participations.findStatus(10L, 30L)).thenReturn(Optional.of("PENDING"));

		var result = service.getByInviteCode("123456", 30L);

		assertEquals("PENDING", result.myParticipationStatus());
		assertFalse(result.canApply());
	}

	@Test
	void rejectsUnknownInviteCode() {
		when(challenges.findByInviteCode("000000")).thenReturn(Optional.empty());

		BusinessException error = assertThrows(BusinessException.class, () -> service.getByInviteCode("000000", 30L));

		assertEquals(ChallengeErrorCode.INVALID_INVITE_CODE, error.getErrorCode());
		assertEquals("유효하지 않은 코드입니다", error.getErrorCode().message());
		verify(attemptLimiter).release(30L, true);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "12345", "1234567", "12a456", "１２３４５６"})
	void rejectsInviteCodeWithWrongFormatWithoutQuerying(String code) {
		BusinessException error = assertThrows(BusinessException.class, () -> service.getByInviteCode(code, 30L));

		assertEquals(ChallengeErrorCode.INVALID_INVITE_CODE, error.getErrorCode());
		verify(attemptLimiter).release(30L, true);
		verifyNoInteractions(challenges);
	}

	@Test
	void blocksEvenValidInviteCodeWhenAttemptsExceeded() {
		when(attemptLimiter.tryAcquire(30L)).thenReturn(Decision.deny(Duration.ofSeconds(90)));

		RateLimitedException error = assertThrows(RateLimitedException.class, () -> service.getByInviteCode("123456", 30L));

		assertEquals(ChallengeErrorCode.INVITE_CODE_ATTEMPTS_EXCEEDED, error.getErrorCode());
		assertEquals(429, error.getErrorCode().status().value());
		assertEquals(90, error.retryAfterSeconds());
		assertEquals("userId=30", error.getDetail());
		verifyNoInteractions(challenges);
		verify(attemptLimiter, never()).release(anyLong(), anyBoolean());
	}

	@Test
	void doesNotCountValidOrEndedInviteCodeAsFailure() {
		when(challenges.findByInviteCode("123456")).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L)));
		when(challenges.findByInviteCode("654321"))
				.thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L, ChallengeStatus.ENDED)));

		service.getByInviteCode("123456", 30L);
		assertThrows(BusinessException.class, () -> service.getByInviteCode("654321", 30L));

		verify(attemptLimiter, times(2)).release(30L, false);
		verify(attemptLimiter, never()).release(30L, true);
	}

	@Test
	void releasesAttemptWithoutFailureWhenLookupThrows() {
		when(challenges.findByInviteCode("123456")).thenThrow(new IllegalStateException("db down"));

		assertThrows(IllegalStateException.class, () -> service.getByInviteCode("123456", 30L));

		verify(attemptLimiter).release(30L, false);
	}

	@ParameterizedTest
	@EnumSource(value = ChallengeStatus.class, names = {"FINALIZING", "ENDED", "DISCARDED"})
	void rejectsEndedChallengeByInviteCode(ChallengeStatus status) {
		when(challenges.findByInviteCode("123456")).thenReturn(Optional.of(challenge(ChallengeVisibility.PRIVATE, 20L, status)));

		BusinessException error = assertThrows(BusinessException.class, () -> service.getByInviteCode("123456", 30L));

		assertEquals(ChallengeErrorCode.ALREADY_ENDED, error.getErrorCode());
		assertEquals("CHALLENGE_ALREADY_ENDED", error.getErrorCode().code());
		assertEquals("이미 종료된 챌린지입니다", error.getErrorCode().message());
		verifyNoInteractions(participations, coverImages);
	}

	@ParameterizedTest
	@EnumSource(value = ChallengeStatus.class, names = {"START_HELD", "IN_PROGRESS"})
	void allowsNotEndedChallengeByInviteCode(ChallengeStatus status) {
		when(challenges.findByInviteCode("123456")).thenReturn(Optional.of(challenge(ChallengeVisibility.PUBLIC, 20L, status)));

		var result = service.getByInviteCode("123456", 30L);

		assertEquals(status.name(), result.status());
		assertEquals(status == ChallengeStatus.START_HELD, result.canApply());
	}

	private ChallengeDetail challenge(ChallengeVisibility visibility, long ownerId) {
		return challenge(visibility, ownerId, ChallengeStatus.RECRUITING);
	}

	private ChallengeDetail challenge(ChallengeVisibility visibility, long ownerId, ChallengeStatus status) {
		return new ChallengeDetail(10L, ownerId, "독서", "함께 읽어요", visibility, ChallengeCategory.READING, "목적", "매일 독서",
				"인증 규칙", null, status, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), 3, 1, 0, "challenges/test", "123456");
	}
}
