package com.morak.feature.certification.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.certification.application.dto.result.MemberRecord;
import com.morak.feature.certification.application.dto.result.MemberRecordSummary;
import com.morak.feature.certification.application.dto.result.MyCertificationRecord;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore.Row;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets.Member;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets.Window;
import com.morak.feature.certification.domain.exception.CertificationErrorCode;
import com.morak.feature.certification.domain.vo.ExpelThreshold;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 팀원 기록 패널(Figma "팀원 기록 패널"). 조회자와 대상 모두 그 챌린지의 참여 확정자여야 하고(피드와 같은 범위), 다른 팀원의 사진은 승인된
 * 것만 보인다(위키 §4.4).
 *
 * <p>TODO(D-51): 위키에 패널 정의가 없어 Figma에서 가져온 제안이다. 인증률은 D-12와 같은 기준(시작일~어제, 판정 대기는 분모에서
 * 뺌)이고 연속 인증·이번 주(월~일)는 새 규칙이다.
 */
@Service
public class ReadMemberRecordService {

	private static final Logger log = LoggerFactory.getLogger(ReadMemberRecordService.class);
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");
	private static final int RECENT_LIMIT = 5;

	private final CertificationMemberRecordTargets targets;
	private final CertificationMemberRecordStore store;
	private final CertificationImageUrls imageUrls;
	private final TransactionTemplate snapshot;
	private final Clock clock;

	public ReadMemberRecordService(CertificationMemberRecordTargets targets, CertificationMemberRecordStore store,
			CertificationImageUrls imageUrls, PlatformTransactionManager transactionManager, Clock clock) {
		this.targets = targets;
		this.store = store;
		this.imageUrls = imageUrls;
		// 조기 종료는 종료일과 참가 상태를 한 트랜잭션에서 바꾸므로, 두 값을 같은 스냅샷에서 읽는다.
		this.snapshot = new TransactionTemplate(transactionManager);
		this.snapshot.setReadOnly(true);
		this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
		this.clock = clock;
	}

	public MemberRecord read(long viewerUserId, long challengeId, long targetUserId) {
		Window window = targets.findWindow(challengeId)
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
		viewer(challengeId, viewerUserId);
		Member member = targets.findMember(challengeId, targetUserId)
				.filter(found -> ReadCertificationFeedService.VIEWABLE_STATUSES.contains(found.status()))
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));

		LocalDate today = LocalDate.now(clock.withZone(KST));
		List<Row> rows = store.findByParticipation(member.participationId());
		Tally tally = tally(window, member.status(), today, rows);

		return new MemberRecord(member.userId(), member.nickname(), member.profileImageUrl(), member.role(),
				rate(tally.approvedCount(), tally.totalCount()), tally.approvedCount(), tally.totalCount(),
				tally.currentStreak(), tally.weeklyCount(), recent(rows));
	}

	/**
	 * 팀원 현황 목록. 참여 확정자 전원(본인 포함)을 합류 순서로 돌려준다. 조회 범위와 수치의 기준은 팀원 기록 패널과 같다.
	 *
	 * <p>TODO(D-51): 경로·응답 필드와 lastCertifiedDate(마지막 승인 날짜)는 제안값이다.
	 */
	public List<MemberRecordSummary> readAll(long viewerUserId, long challengeId) {
		return snapshot.execute(status -> {
			Window window = targets.findWindow(challengeId)
					.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
			List<Member> members = targets.findMembers(challengeId).stream()
					.filter(member -> ReadCertificationFeedService.VIEWABLE_STATUSES.contains(member.status()))
					.toList();
			if (members.stream().noneMatch(member -> member.userId() == viewerUserId)) {
				throw notMember(challengeId, viewerUserId);
			}
			Map<Long, List<Row>> rows = store.findByParticipations(
					members.stream().map(Member::participationId).toList());
			LocalDate today = LocalDate.now(clock.withZone(KST));
			return members.stream().map(member -> {
				Tally tally = tally(window, member.status(), today,
						rows.getOrDefault(member.participationId(), List.of()));
				return new MemberRecordSummary(member.userId(), member.nickname(), member.profileImageUrl(),
						member.role(), rate(tally.approvedCount(), tally.totalCount()), tally.approvedCount(),
						tally.totalCount(), tally.currentStreak(), tally.lastCertifiedDate());
			}).toList();
		});
	}

	/** 한 참가자의 인증 행에서 팀원 기록 패널·현황 목록의 수치를 센다. */
	private static Tally tally(Window window, String status, LocalDate today, List<Row> rows) {
		Set<LocalDate> successDates = new HashSet<>();
		Set<LocalDate> pendingDates = new HashSet<>();
		for (Row row : rows) {
			if (isSuccess(row)) {
				successDates.add(row.certDate());
			} else if ("PENDING".equals(row.status())) {
				pendingDates.add(row.certDate());
			}
		}

		// 조기 종료일은 인증 의무가 없다(위키 §4.4 조기 종료).
		Window obligation = "EARLY_ENDED".equals(status)
				? new Window(window.startDate(), window.endDate().minusDays(1))
				: window;
		// 의무 기간 = 시작일 ~ min(마지막 의무일, 어제). 오늘 인증은 아직 마감 전이라 세지 않는다(D-12).
		LocalDate lastDay = min(obligation.endDate(), today.minusDays(1));
		int obligationDays = (int) Math.max(0, ChronoUnit.DAYS.between(obligation.startDate(), lastDay) + 1);
		int pendingInRange = (int) pendingDates.stream()
				.filter(date -> !date.isBefore(obligation.startDate()) && !date.isAfter(lastDay))
				.count();
		int approvedCount = (int) successDates.stream()
				.filter(date -> !date.isBefore(obligation.startDate()) && !date.isAfter(lastDay))
				.count();
		LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		int weeklyCount = (int) successDates.stream()
				.filter(date -> !date.isBefore(weekStart) && !date.isAfter(today))
				.count();
		return new Tally(approvedCount, obligationDays - pendingInRange,
				currentStreak(obligation, today, successDates, pendingDates), weeklyCount,
				successDates.stream().max(LocalDate::compareTo).orElse(null));
	}

	private record Tally(int approvedCount, int totalCount, int currentStreak, int weeklyCount,
			LocalDate lastCertifiedDate) {}

	/**
	 * 한 챌린지 안의 내 인증 기록(Figma "내 인증 기록"). 시작일부터 오늘까지 하루 1칸이고, 인증 행이 없는 날(오늘 제출 전)은
	 * NOT_SUBMITTED다. 지난 미제출은 00:00 배치가 만든 FAILED 행으로 나온다. 조회 범위는 피드와 같다.
	 *
	 * <p>TODO(D-58): 경로·응답 필드·NOT_SUBMITTED 표시는 제안값이다. 면제일(O-23)은 다루지 않는다.
	 */
	public MyCertificationRecord readMine(long userId, long challengeId) {
		// 사진 서명(외부 호출)은 DB 커넥션을 잡지 않도록 트랜잭션 밖에서 한다.
		Mine mine = snapshot.execute(status -> {
			Window found = targets.findWindow(challengeId)
					.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
			Member member = viewer(challengeId, userId);
			return new Mine(found, member, store.findByParticipation(member.participationId()));
		});
		Window window = mine.window();
		Member me = mine.me();
		List<Row> rows = mine.rows();
		LocalDate today = LocalDate.now(clock.withZone(KST));
		// 조기 종료일은 인증 의무가 없다(위키 §4.4 조기 종료).
		LocalDate lastDay = "EARLY_ENDED".equals(me.status()) ? window.endDate().minusDays(1)
				: min(window.endDate(), today);

		Map<LocalDate, Row> byDate = new HashMap<>();
		rows.forEach(row -> byDate.put(row.certDate(), row));
		Map<String, String> urls = imageUrls.resolveByKey(rows.stream()
				.filter(row -> !row.certDate().isBefore(window.startDate()) && !row.certDate().isAfter(lastDay))
				.map(Row::imageKey)
				.filter(Objects::nonNull)
				.toList());
		List<MyCertificationRecord.Day> days = new ArrayList<>();
		// "지난 인증" 목록이 최신순이라 오늘(마지막 의무일)부터 거꾸로 채운다.
		for (LocalDate day = lastDay; !day.isBefore(window.startDate()); day = day.minusDays(1)) {
			Row row = byDate.get(day);
			days.add(row == null ? new MyCertificationRecord.Day(day, "NOT_SUBMITTED", null, null, null)
					: new MyCertificationRecord.Day(day, row.status(), row.certificationId(),
							row.imageKey() == null ? null : urls.get(row.imageKey()), row.submittedAt()));
		}
		// 인증률은 팀원 기록과 같은 기준(D-12): 오늘은 마감 전이라 빼고, 판정 대기는 분모에서 뺀다.
		int approvedCount = 0;
		int totalCount = 0;
		for (LocalDate day = window.startDate(); !day.isAfter(min(lastDay, today.minusDays(1))); day = day.plusDays(1)) {
			Row row = byDate.get(day);
			if (row != null && "PENDING".equals(row.status())) {
				continue;
			}
			totalCount++;
			if (row != null && isSuccess(row)) {
				approvedCount++;
			}
		}
		// 퇴장 판정(JdbcCertificationExpelStore)처럼 오늘 날짜의 실패는 아직 세지 않는다.
		int failCount = (int) rows.stream()
				.filter(row -> row.certDate().isBefore(today))
				.filter(row -> "FAILED".equals(row.status()) || "REJECTED".equals(row.status()))
				.count();
		return new MyCertificationRecord(window.startDate(), window.endDate(), rate(approvedCount, totalCount), failCount,
				ExpelThreshold.of(window.startDate(), window.endDate()), days);
	}

	private record Mine(Window window, Member me, List<Row> rows) {}

	private Member viewer(long challengeId, long userId) {
		return targets.findMember(challengeId, userId)
				.filter(found -> ReadCertificationFeedService.VIEWABLE_STATUSES.contains(found.status()))
				.orElseThrow(() -> notMember(challengeId, userId));
	}

	private BusinessException notMember(long challengeId, long userId) {
		log.warn("인증 기록 조회 거절: 참여 확정자가 아니다. challengeId={} userId={}", challengeId, userId);
		return new BusinessException(CertificationErrorCode.FEED_NOT_MEMBER);
	}

	/**
	 * 의무일마다 성공이면 이어지고 실패(미제출·거절)면 끊긴다. 오늘은 마감 전이고 판정 대기는 아직 결과가 없어서, 둘 다 성공으로 세지도
	 * 끊지도 않는다.
	 */
	static int currentStreak(Window window, LocalDate today, Set<LocalDate> successDates, Set<LocalDate> pendingDates) {
		int streak = 0;
		for (LocalDate day = min(window.endDate(), today); !day.isBefore(window.startDate()); day = day.minusDays(1)) {
			if (successDates.contains(day)) {
				streak++;
			} else if (!day.equals(today) && !pendingDates.contains(day)) {
				break;
			}
		}
		return streak;
	}

	/** 정수 %, 소수 첫째 자리 half-up. 대상이 없으면 null. */
	static Integer rate(int approved, int total) {
		if (total <= 0) {
			return null;
		}
		return (2 * approved * 100 + total) / (2 * total);
	}

	private List<MemberRecord.Recent> recent(List<Row> rows) {
		List<Row> photos = rows.stream()
				.filter(ReadMemberRecordService::isSuccess)
				.filter(row -> row.imageKey() != null)
				.limit(RECENT_LIMIT)
				.toList();
		Map<String, String> urls = imageUrls.resolveByKey(
				photos.stream().map(Row::imageKey).filter(Objects::nonNull).toList());
		return photos.stream()
				.map(row -> new MemberRecord.Recent(row.certificationId(), row.certDate(), urls.get(row.imageKey())))
				.toList();
	}

	private static boolean isSuccess(Row row) {
		return "APPROVED".equals(row.status()) || "AUTO_APPROVED".equals(row.status());
	}

	private static LocalDate min(LocalDate a, LocalDate b) {
		return a.isBefore(b) ? a : b;
	}
}
