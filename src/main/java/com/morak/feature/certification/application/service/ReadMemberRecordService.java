package com.morak.feature.certification.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.certification.application.dto.result.MemberRecord;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordStore.Row;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets.Member;
import com.morak.feature.certification.application.port.out.CertificationMemberRecordTargets.Window;
import com.morak.feature.certification.domain.exception.CertificationErrorCode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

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
	private final Clock clock;

	public ReadMemberRecordService(CertificationMemberRecordTargets targets, CertificationMemberRecordStore store,
			CertificationImageUrls imageUrls, Clock clock) {
		this.targets = targets;
		this.store = store;
		this.imageUrls = imageUrls;
		this.clock = clock;
	}

	public MemberRecord read(long viewerUserId, long challengeId, long targetUserId) {
		Window window = targets.findWindow(challengeId)
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
		targets.findMember(challengeId, viewerUserId)
				.filter(found -> ReadCertificationFeedService.VIEWABLE_STATUSES.contains(found.status()))
				.orElseThrow(() -> {
					log.warn("팀원 기록 조회 거절: 참여 확정자가 아니다. challengeId={} userId={}", challengeId, viewerUserId);
					return new BusinessException(CertificationErrorCode.FEED_NOT_MEMBER);
				});
		Member member = targets.findMember(challengeId, targetUserId)
				.filter(found -> ReadCertificationFeedService.VIEWABLE_STATUSES.contains(found.status()))
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));

		LocalDate today = LocalDate.now(clock.withZone(KST));
		List<Row> rows = store.findByParticipation(member.participationId());
		Set<LocalDate> successDates = new HashSet<>();
		Set<LocalDate> pendingDates = new HashSet<>();
		for (Row row : rows) {
			if (isSuccess(row)) {
				successDates.add(row.certDate());
			} else if ("PENDING".equals(row.status())) {
				pendingDates.add(row.certDate());
			}
		}

		// 의무 기간 = 시작일 ~ min(종료일, 어제). 오늘 인증은 아직 마감 전이라 세지 않는다(D-12).
		LocalDate lastDay = min(window.endDate(), today.minusDays(1));
		int obligationDays = (int) Math.max(0, ChronoUnit.DAYS.between(window.startDate(), lastDay) + 1);
		int pendingInRange = (int) pendingDates.stream()
				.filter(date -> !date.isBefore(window.startDate()) && !date.isAfter(lastDay))
				.count();
		int totalCount = obligationDays - pendingInRange;
		int approvedCount = (int) successDates.stream()
				.filter(date -> !date.isBefore(window.startDate()) && !date.isAfter(lastDay))
				.count();
		LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		int weeklyCount = (int) successDates.stream()
				.filter(date -> !date.isBefore(weekStart) && !date.isAfter(today))
				.count();

		return new MemberRecord(member.userId(), member.nickname(), member.profileImageUrl(), member.role(),
				rate(approvedCount, totalCount), approvedCount, totalCount,
				currentStreak(window, today, successDates, pendingDates), weeklyCount, recent(rows));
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
