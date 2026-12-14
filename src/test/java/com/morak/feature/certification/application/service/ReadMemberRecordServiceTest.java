package com.morak.feature.certification.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.certification.application.dto.result.MemberRecord;
import com.morak.feature.certification.application.dto.result.MemberRecordSummary;
import com.morak.feature.certification.application.dto.result.MyCertificationRecord;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets;
import com.morak.feature.certification.domain.exception.CertificationErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** 2026-12-02(수) 12:00 KST 기준. 챌린지는 11/20~12/14라 의무일은 11/20~12/01(12일)이다. */
class ReadMemberRecordServiceTest {

	private static final long CHALLENGE = 1L;
	private static final long VIEWER = 10L;
	private static final long TARGET = 11L;
	private static final LocalDate START = LocalDate.of(2026, 11, 20);
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

	private final FakeTargets targets = new FakeTargets();
	private final FakeStore store = new FakeStore();
	private final FakeTransactions transactions = new FakeTransactions();
	private final ReadMemberRecordService service = new ReadMemberRecordService(
			targets, store, keys -> {
				// 사진 서명은 외부 호출이라 DB 트랜잭션 밖에서 해야 한다.
				assertFalse(transactions.open, "서명은 트랜잭션 밖에서 해야 한다");
				Map<String, String> urls = new HashMap<>();
				keys.forEach(key -> urls.put(key, "https://img/" + key));
				return urls;
			}, transactions, Clock.fixed(Instant.parse("2026-12-02T03:00:00Z"), ZoneOffset.UTC));

	@Test
	void summarizesRateStreakWeekAndRecentPhotos() {
		targets.addMember(VIEWER, 100L, "ACTIVE");
		targets.addMember(TARGET, 101L, "ACTIVE");
		for (int day = 20; day <= 24; day++) {
			store.add(101L, date(11, day), "APPROVED");
		}
		store.add(101L, date(11, 25), "FAILED");
		for (int day = 26; day <= 30; day++) {
			store.add(101L, date(11, day), "AUTO_APPROVED");
		}
		store.add(101L, date(12, 1), "PENDING");
		store.add(101L, date(12, 2), "APPROVED");

		MemberRecord record = service.read(VIEWER, CHALLENGE, TARGET);

		assertEquals("다연", record.nickname());
		// 의무 12일 - 판정 대기 1일 = 11일, 승인 10일 → 90.9 → 91%
		assertEquals(10, record.approvedCount());
		assertEquals(11, record.totalCount());
		assertEquals(91, record.certificationRate());
		// 오늘(12/2) 승인, 어제는 판정 대기라 건너뛰고, 11/26~11/30 승인, 11/25 FAILED에서 끊김
		assertEquals(6, record.currentStreak());
		// 이번 주 월요일 11/30 ~ 오늘: 11/30, 12/2
		assertEquals(2, record.weeklyCount());
		assertEquals(List.of(date(12, 2), date(11, 30), date(11, 29), date(11, 28), date(11, 27)),
				record.recent().stream().map(MemberRecord.Recent::certDate).toList());
		assertEquals("https://img/k-2026-12-02", record.recent().get(0).imageUrl());
	}

	@Test
	void rejectedAndFailedDaysCountAgainstTheRateAndPhotosOfThemAreHidden() {
		targets.addMember(VIEWER, 100L, "ACTIVE");
		targets.addMember(TARGET, 101L, "ACTIVE");
		store.add(101L, date(11, 20), "REJECTED");
		store.add(101L, date(11, 21), "APPROVED");

		MemberRecord record = service.read(VIEWER, CHALLENGE, TARGET);

		assertEquals(1, record.approvedCount());
		assertEquals(12, record.totalCount());
		assertEquals(8, record.certificationRate()); // 1/12 = 8.3
		assertEquals(List.of(date(11, 21)), record.recent().stream().map(MemberRecord.Recent::certDate).toList());
	}

	@Test
	void noObligationDaysYetMeansNoRate() {
		targets.window = new CertificationMemberRecordTargets.Window(TODAY, TODAY.plusDays(13));
		targets.addMember(VIEWER, 100L, "ACTIVE");
		targets.addMember(TARGET, 101L, "ACTIVE");

		MemberRecord record = service.read(VIEWER, CHALLENGE, TARGET);

		assertNull(record.certificationRate());
		assertEquals(0, record.totalCount());
		assertEquals(0, record.currentStreak());
	}

	@Test
	void viewerMustBeAMemberAndTargetMustExist() {
		targets.addMember(TARGET, 101L, "ACTIVE");
		assertEquals(CertificationErrorCode.FEED_NOT_MEMBER,
				assertThrows(BusinessException.class, () -> service.read(VIEWER, CHALLENGE, TARGET)).getErrorCode());

		targets.addMember(VIEWER, 100L, "ACTIVE");
		assertEquals(CommonErrorCode.RESOURCE_NOT_FOUND,
				assertThrows(BusinessException.class, () -> service.read(VIEWER, CHALLENGE, 99L)).getErrorCode());
	}

	@Test
	void unknownChallengeIsNotFound() {
		targets.window = null;

		assertEquals(CommonErrorCode.RESOURCE_NOT_FOUND,
				assertThrows(BusinessException.class, () -> service.read(VIEWER, CHALLENGE, TARGET)).getErrorCode());
	}

	@Test
	void myRecordHasOneDayPerObligationDayUpToTodayWithFailCount() {
		targets.addMember(VIEWER, 100L, "ACTIVE");
		for (int day = 20; day <= 30; day++) {
			if (day != 22 && day != 25) {
				store.add(100L, date(11, day), "APPROVED");
			}
		}
		store.add(100L, date(11, 22), "REJECTED");
		store.add(100L, date(11, 25), "FAILED");
		store.add(100L, date(12, 1), "PENDING");

		MyCertificationRecord record = service.readMine(VIEWER, CHALLENGE);

		// 12/02~11/20 = 13칸, 최신순. 오늘(12/2)은 아직 제출 전이다.
		assertEquals(13, record.days().size());
		assertEquals(new MyCertificationRecord.Day(TODAY, "NOT_SUBMITTED", null, null, null), record.days().getFirst());

		// 오늘 거절돼도 퇴장 판정처럼 실패 수에는 내일부터 들어간다.
		store.add(100L, TODAY, "REJECTED");
		MyCertificationRecord rejectedToday = service.readMine(VIEWER, CHALLENGE);
		assertEquals("REJECTED", rejectedToday.days().getFirst().status());
		assertEquals(2, rejectedToday.failCount());
		assertEquals("PENDING", record.days().get(1).status());
		MyCertificationRecord.Day failed = record.days().get(7);
		assertEquals(date(11, 25), failed.certDate());
		assertEquals("FAILED", failed.status());
		assertNull(failed.imageUrl());
		assertEquals(date(11, 20), record.days().getLast().certDate());
		assertEquals("https://img/k-2026-11-20", record.days().getLast().imageUrl());
		// 11/20~12/01 중 판정 대기 1일을 뺀 11일, 성공 9일 → 81.8 → 82%
		assertEquals(82, record.certificationRate());
		assertEquals(2, record.failCount());
		// 11/20~12/14 = 25일 → (25*15+99)/100 = 4
		assertEquals(4, record.expelThreshold());
	}

	@Test
	void myRecordStopsTheDayBeforeAnEarlyEnd() {
		targets.window = new CertificationMemberRecordTargets.Window(START, date(11, 25));
		targets.addMember(VIEWER, 100L, "EARLY_ENDED");

		MyCertificationRecord record = service.readMine(VIEWER, CHALLENGE);

		assertEquals(date(11, 24), record.days().getFirst().certDate());
		assertEquals(5, record.days().size());
	}

	@Test
	void myRecordIsEmptyBeforeTheStartAndForbiddenToNonMembers() {
		targets.window = new CertificationMemberRecordTargets.Window(TODAY.plusDays(1), TODAY.plusDays(7));
		targets.addMember(VIEWER, 100L, "ACTIVE");
		MyCertificationRecord notStarted = service.readMine(VIEWER, CHALLENGE);
		assertEquals(List.of(), notStarted.days());
		assertNull(notStarted.certificationRate());

		assertEquals(CertificationErrorCode.FEED_NOT_MEMBER,
				assertThrows(BusinessException.class, () -> service.readMine(TARGET, CHALLENGE)).getErrorCode());
	}

	@Test
	void memberListHasEveryConfirmedMemberWithTheSameNumbersAsThePanel() {
		targets.addMember(TARGET, 101L, "ACTIVE");
		targets.addMember(VIEWER, 100L, "ACTIVE");
		targets.addMember(12L, 102L, "PENDING");
		targets.addMember(13L, 103L, "EXPELLED");
		for (int day = 20; day <= 30; day++) {
			store.add(101L, date(11, day), "APPROVED");
		}
		store.add(101L, date(12, 1), "PENDING");

		List<MemberRecordSummary> list = service.readAll(VIEWER, CHALLENGE);

		assertEquals(List.of(TARGET, VIEWER), list.stream().map(MemberRecordSummary::userId).toList());
		MemberRecordSummary target = list.getFirst();
		assertEquals(100, target.certificationRate());
		assertEquals(11, target.approvedCount());
		assertEquals(11, target.totalCount());
		assertEquals(11, target.currentStreak());
		// 판정 대기인 12/1은 마지막 인증 날짜로 보지 않는다.
		assertEquals(date(11, 30), target.lastCertifiedDate());

		MemberRecord panel = service.read(VIEWER, CHALLENGE, TARGET);
		assertEquals(panel.certificationRate(), target.certificationRate());
		assertEquals(panel.currentStreak(), target.currentStreak());

		MemberRecordSummary mine = list.get(1);
		assertEquals(0, mine.certificationRate());
		assertNull(mine.lastCertifiedDate());
	}

	@Test
	void earlyEndDayIsNotAnObligationDay() {
		targets.window = new CertificationMemberRecordTargets.Window(START, date(11, 25));
		targets.addMember(VIEWER, 100L, "EARLY_ENDED");
		for (int day = 20; day <= 24; day++) {
			store.add(100L, date(11, day), "APPROVED");
		}

		MemberRecordSummary summary = service.readAll(VIEWER, CHALLENGE).getFirst();
		MemberRecord panel = service.read(VIEWER, CHALLENGE, VIEWER);

		// 종료일 11/25는 세지 않으므로 5일 중 5일이고 연속도 끊기지 않는다.
		assertEquals(5, summary.totalCount());
		assertEquals(100, summary.certificationRate());
		assertEquals(5, summary.currentStreak());
		assertEquals(5, panel.totalCount());
		assertEquals(5, panel.currentStreak());
	}

	@Test
	void memberListIsForbiddenToNonMembersAndUnknownChallengeIsNotFound() {
		targets.addMember(TARGET, 101L, "ACTIVE");
		targets.addMember(VIEWER, 100L, "PENDING");
		assertEquals(CertificationErrorCode.FEED_NOT_MEMBER,
				assertThrows(BusinessException.class, () -> service.readAll(VIEWER, CHALLENGE)).getErrorCode());

		targets.window = null;
		assertEquals(CommonErrorCode.RESOURCE_NOT_FOUND,
				assertThrows(BusinessException.class, () -> service.readAll(VIEWER, CHALLENGE)).getErrorCode());
	}

	@Test
	void ratesRoundHalfUpToWholePercent() {
		assertEquals(92, ReadMemberRecordService.rate(11, 12));
		assertEquals(67, ReadMemberRecordService.rate(2, 3));
		assertEquals(13, ReadMemberRecordService.rate(1, 8)); // 12.5 → 13
		assertEquals(100, ReadMemberRecordService.rate(5, 5));
		assertNull(ReadMemberRecordService.rate(0, 0));
	}

	private static LocalDate date(int month, int day) {
		return LocalDate.of(2026, month, day);
	}

	private static class FakeTargets implements CertificationMemberRecordTargets {

		Window window = new Window(START, START.plusDays(24));
		private final Map<Long, Member> members = new LinkedHashMap<>();

		void addMember(long userId, long participationId, String status) {
			members.put(userId, new Member(participationId, userId, status, "MEMBER", userId == TARGET ? "다연" : "조회자", null));
		}

		@Override
		public Optional<Window> findWindow(long challengeId) {
			return Optional.ofNullable(window);
		}

		@Override
		public Optional<Member> findMember(long challengeId, long userId) {
			return Optional.ofNullable(members.get(userId));
		}

		@Override
		public List<Member> findMembers(long challengeId) {
			return List.copyOf(members.values());
		}
	}

	private static class FakeStore implements CertificationMemberRecordStore {

		private final List<Row> rows = new ArrayList<>();
		private final Map<Long, List<Row>> byParticipation = new HashMap<>();
		private long sequence;

		void add(long participationId, LocalDate certDate, String status) {
			boolean photo = !status.equals("FAILED");
			Row row = new Row(++sequence, certDate, status, photo ? "k-" + certDate : null, null);
			rows.add(row);
			byParticipation.computeIfAbsent(participationId, id -> new ArrayList<>()).add(row);
		}

		@Override
		public List<Row> findByParticipation(long participationId) {
			return byParticipation.getOrDefault(participationId, List.of()).stream()
					.sorted((a, b) -> b.certDate().compareTo(a.certDate()))
					.toList();
		}

		@Override
		public Map<Long, List<Row>> findByParticipations(Collection<Long> participationIds) {
			Map<Long, List<Row>> result = new HashMap<>();
			participationIds.stream()
					.filter(byParticipation::containsKey)
					.forEach(id -> result.put(id, findByParticipation(id)));
			return result;
		}
	}

	@Test
	void streakIgnoresTodayAndPendingButStopsAtFailure() {
		var window = new CertificationMemberRecordTargets.Window(START, START.plusDays(24));

		assertEquals(0, ReadMemberRecordService.currentStreak(window, TODAY, Set.of(), Set.of()));
		assertEquals(2, ReadMemberRecordService.currentStreak(window, TODAY,
				Set.of(date(12, 1), date(11, 30)), Set.of()));
		assertEquals(1, ReadMemberRecordService.currentStreak(window, TODAY,
				Set.of(date(12, 1), date(11, 29)), Set.of()));
	}

	private static class FakeTransactions implements PlatformTransactionManager {

		boolean open;

		@Override
		public TransactionStatus getTransaction(TransactionDefinition definition) {
			open = true;
			return new SimpleTransactionStatus();
		}

		@Override
		public void commit(TransactionStatus status) {
			open = false;
		}

		@Override
		public void rollback(TransactionStatus status) {
			open = false;
		}
	}
}
