package com.morak.feature.certification.application.service;

import com.morak.feature.certification.application.port.out.CertificationCardStore;
import com.morak.feature.certification.application.port.out.CertificationCardStore.CardRow;
import com.morak.feature.certification.application.port.out.CertificationCardStore.MemberRow;
import com.morak.feature.certification.application.port.out.CertificationCardStore.PhotoRow;
import com.morak.feature.certification.application.port.out.CertificationFeedTargets;
import com.morak.feature.certification.application.port.out.CertificationFeedTargets.Submitter;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.query.CertificationCardQuery;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * 홈 카드 인증 집계(위키 §4.5, D-23 ⑤~⑦). 카드 수와 상관없이 쿼리 두 번으로 읽는다.
 *
 * <p>TODO(D-44): 오늘 사진은 승인된 인증만 넣는다(판정 전 사진 노출은 PM 확인 전). 판정 대기 수는 판정 목록과 같이 마감 전·퇴장자 제외 PENDING을 센다.
 * TODO(O-23): 면제일은 정의가 없어 의무 횟수에서 빼지 않는다.
 * TODO(D-64): 팀원별 오늘 상태(members)의 값과 순서는 프론트와 확정 전 제안값이다.
 */
@Service
public class ReadCertificationCardsService implements CertificationCardQuery {

	private static final Set<String> APPROVED = Set.of("APPROVED", "AUTO_APPROVED");

	private final CertificationCardStore store;
	private final CertificationFeedTargets members;
	private final CertificationImageUrls imageUrls;
	private final Clock clock;

	public ReadCertificationCardsService(CertificationCardStore store, CertificationFeedTargets members,
			CertificationImageUrls imageUrls, Clock clock) {
		this.store = store;
		this.members = members;
		this.imageUrls = imageUrls;
		this.clock = clock;
	}

	@Override
	public Map<Long, CardStats> findCardStats(Collection<Long> participationIds, LocalDate today) {
		if (participationIds.isEmpty()) {
			return Map.of();
		}
		List<CardRow> cards = store.findCards(participationIds, today, clock.instant());
		List<Long> openChallenges =
				cards.stream().filter(CardRow::todayOpen).map(CardRow::challengeId).distinct().toList();
		List<PhotoRow> photos = openChallenges.isEmpty() ? List.of() : store.findApprovedPhotos(openChallenges, today);
		List<MemberRow> memberRows = openChallenges.isEmpty() ? List.of() : store.findTodayMembers(openChallenges, today);
		Map<String, String> urls = imageUrls.resolveByKey(Stream.concat(photos.stream().map(PhotoRow::imageKey),
				memberRows.stream().filter(row -> approved(row.status())).map(MemberRow::imageKey))
				.filter(Objects::nonNull).distinct().toList());
		Map<Long, Submitter> submitters = memberRows.isEmpty() ? Map.of()
				: members.findSubmitters(memberRows.stream().map(MemberRow::participationId).toList());
		Map<Long, List<TodayMember>> membersByChallenge = memberRows.stream()
				.filter(row -> submitters.containsKey(row.participationId()))
				.collect(Collectors.groupingBy(MemberRow::challengeId, Collectors.mapping(
						row -> todayMember(row, submitters.get(row.participationId()), urls), Collectors.toList())));
		Map<Long, List<TodayPhoto>> photosByChallenge = photos.stream().collect(Collectors.groupingBy(
				PhotoRow::challengeId,
				Collectors.mapping(row -> new TodayPhoto(row.userId(),
						row.imageKey() == null ? null : urls.get(row.imageKey()), row.submittedAt()),
						Collectors.toList())));

		Map<Long, CardStats> result = new HashMap<>();
		for (CardRow card : cards) {
			TodayTeam todayTeam = card.todayOpen()
					? new TodayTeam(card.todayCertified(), card.todayTarget(),
							photosByChallenge.getOrDefault(card.challengeId(), List.of()),
							membersByChallenge.getOrDefault(card.challengeId(), List.of()))
					: null;
			result.put(card.participationId(), new CardStats(teamAchievementRate(card.teamTarget(), card.teamFailed()),
					todayTeam, card.myTodayStatus(), card.pendingJudgeCount()));
		}
		return result;
	}

	// 제출 전 팀원은 status가 null이고 Set.of는 null 조회에서 예외를 던진다.
	private static boolean approved(String status) {
		return status != null && APPROVED.contains(status);
	}

	static TodayMember todayMember(MemberRow row, Submitter submitter, Map<String, String> urls) {
		boolean approved = approved(row.status());
		String status = row.status() == null ? "NOT_SUBMITTED" : approved ? "APPROVED" : row.status();
		String thumbnail = approved && row.imageKey() != null ? urls.get(row.imageKey()) : null;
		return new TodayMember(submitter.userId(), submitter.nickname(), submitter.profileImageUrl(), status, thumbnail,
				row.submittedAt());
	}

	/** (대상 − 실패) ÷ 대상 × 100을 소수 첫째 자리 half-up으로(위키 §3, §4.5). 정수 연산. 대상이 없으면 null. */
	static BigDecimal teamAchievementRate(Long target, long failed) {
		if (target == null || target <= 0) {
			return null;
		}
		long tenths = (2000 * (target - failed) + target) / (2 * target);
		return BigDecimal.valueOf(tenths, 1);
	}
}
