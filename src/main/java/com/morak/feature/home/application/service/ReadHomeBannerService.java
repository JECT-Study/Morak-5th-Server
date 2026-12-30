package com.morak.feature.home.application.service;

import com.morak.feature.home.application.dto.HomeBanner;
import com.morak.feature.home.application.dto.HomeBanner.Type;
import com.morak.feature.home.application.port.out.HomeBannerStore;
import com.morak.feature.home.application.port.out.HomeBannerStore.News;
import com.morak.feature.home.application.port.out.HomeBannerStore.TodayChallenge;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 홈 알림 칸(D-69). 후보를 모두 모은 뒤 우선순위가 가장 높은 하나를 고른다. */
@Service
public class ReadHomeBannerService {

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");
	// TODO(D-69): 마감 임박 3시간, 안 읽은 소식 7일은 PM 확인 전 제안값이다.
	private static final Duration DEADLINE_SOON = Duration.ofHours(3);
	private static final Duration NEWS_LIFETIME = Duration.ofDays(7);
	/** 인증은 당일 23:59까지다(위키 §4.4). */
	private static final LocalTime DUE_TIME = LocalTime.of(23, 59, 59);

	private final HomeBannerStore store;
	private final Clock clock;

	public ReadHomeBannerService(HomeBannerStore store, Clock clock) {
		this.store = store;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public HomeBanner read(long userId) {
		ZonedDateTime now = ZonedDateTime.ofInstant(clock.instant(), KST);
		List<HomeBanner> candidates = new ArrayList<>();
		addNews(candidates, userId, now);
		addToday(candidates, userId, now);
		store.findPendingApplications(userId).ifPresent(pending -> candidates.add(new HomeBanner(Type.PENDING_APPLICATIONS,
				pending.challengeId(), pending.challengeTitle(), null, null, pending.count(), null, null, null)));
		LocalDate today = now.toLocalDate();
		store.findUpcoming(userId, today).ifPresent(upcoming -> candidates.add(new HomeBanner(Type.STARTS_SOON,
				upcoming.challengeId(), upcoming.challengeTitle(), null, null, null, null,
				(int) ChronoUnit.DAYS.between(today, upcoming.startDate()), null)));
		// min은 같은 종류면 먼저 넣은 것을 고른다(소식은 최신, 할 일은 참가 순).
		return candidates.stream().min(Comparator.comparing(HomeBanner::type))
				.orElse(new HomeBanner(Type.BROWSE, null, null, null, null, null, null, null, null));
	}

	private void addNews(List<HomeBanner> candidates, long userId, ZonedDateTime now) {
		LocalDateTime since = LocalDateTime.ofInstant(now.toInstant().minus(NEWS_LIFETIME), ZoneOffset.UTC);
		for (News news : store.findUnreadNews(userId, since)) {
			Type type = switch (news.type()) {
				case "EXPELLED" -> Type.EXPELLED;
				case "CERTIFICATION_REJECTED" -> Type.CERTIFICATION_REJECTED;
				case "PARTICIPATION_REJECTED", "CHALLENGE_DISCARDED", "CHALLENGE_AUTO_DISCARDED" -> Type.NOT_JOINED;
				case "CHALLENGE_ENDED" -> Type.CHALLENGE_ENDED;
				default -> throw new IllegalStateException("홈 알림 칸에 없는 알림 종류: " + news.type());
			};
			Integer point = type == Type.NOT_JOINED && news.pointAmount() > 0 ? news.pointAmount() : null;
			candidates.add(new HomeBanner(type, news.challengeId(), news.challengeTitle(), news.certificationId(),
					news.notificationId(), null, point, null, null));
		}
	}

	private void addToday(List<HomeBanner> candidates, long userId, ZonedDateTime now) {
		List<TodayChallenge> challenges = store.findTodayChallenges(userId, now.toLocalDate());
		if (challenges.isEmpty()) {
			return;
		}
		List<TodayChallenge> remaining = challenges.stream().filter(challenge -> !challenge.submitted()).toList();
		if (remaining.isEmpty()) {
			candidates.add(today(Type.ALL_DONE, challenges.getFirst(), null, null));
			return;
		}
		ZonedDateTime deadline = now.toLocalDate().atTime(DUE_TIME).atZone(KST);
		if (!now.isBefore(deadline.toLocalDate().plusDays(1).atStartOfDay(KST).minus(DEADLINE_SOON))) {
			candidates.add(today(Type.DEADLINE_SOON, remaining.getFirst(), remaining.size(), deadline));
		}
		remaining.stream().filter(TodayChallenge::lastChance).findFirst()
				.ifPresent(challenge -> candidates.add(today(Type.LAST_CHANCE, challenge, null, null)));
		candidates.add(today(Type.TODO_TODAY, remaining.getFirst(), remaining.size(), null));
	}

	private static HomeBanner today(Type type, TodayChallenge challenge, Integer count, ZonedDateTime deadline) {
		return new HomeBanner(type, challenge.challengeId(), challenge.challengeTitle(), null, null, count, null, null,
				deadline == null ? null : deadline.toOffsetDateTime());
	}
}
