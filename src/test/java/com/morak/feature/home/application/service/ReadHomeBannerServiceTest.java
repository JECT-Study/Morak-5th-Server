package com.morak.feature.home.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.morak.feature.home.application.dto.HomeBanner;
import com.morak.feature.home.application.dto.HomeBanner.Type;
import com.morak.feature.home.application.port.out.HomeBannerStore;
import com.morak.feature.home.application.port.out.HomeBannerStore.News;
import com.morak.feature.home.application.port.out.HomeBannerStore.PendingApplications;
import com.morak.feature.home.application.port.out.HomeBannerStore.TodayChallenge;
import com.morak.feature.home.application.port.out.HomeBannerStore.Upcoming;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReadHomeBannerServiceTest {

	private final HomeBannerStore store = mock(HomeBannerStore.class);

	@Test
	void showsBrowseWhenThereIsNothingToTell() {
		assertEquals(Type.BROWSE, read("2026-11-18T01:00:00Z").type());
	}

	@Test
	void deadlineSoonStartsAtNinePmKstAndOutranksEverything() {
		today(new TodayChallenge(1, "운동", false, true));
		news(new News(9, "EXPELLED", 2, "독서", null, 0));

		// 20:59:59 KST에는 아직 소식(퇴장)이 먼저다.
		assertEquals(Type.EXPELLED, read("2026-11-18T11:59:59Z").type());
		HomeBanner soon = read("2026-11-18T12:00:00Z");
		assertEquals(Type.DEADLINE_SOON, soon.type());
		assertEquals(OffsetDateTime.parse("2026-11-18T23:59:59+09:00"), soon.deadline());
		assertEquals(1, soon.count());
	}

	@Test
	void newsOutranksTodoAndCarriesNotificationId() {
		today(new TodayChallenge(1, "운동", false, false));
		news(new News(12, "CHALLENGE_ENDED", 3, "기상", null, 0), new News(11, "CERTIFICATION_REJECTED", 2, "독서", 77L, 0));

		HomeBanner banner = read("2026-11-18T01:00:00Z");

		assertEquals(Type.CERTIFICATION_REJECTED, banner.type());
		assertEquals(77L, banner.certificationId());
		assertEquals(11L, banner.notificationId());
	}

	@Test
	void notJoinedShowsReturnedPointOnlyWhenPointWasHeld() {
		news(new News(1, "PARTICIPATION_REJECTED", 2, "독서", null, 1500));
		assertEquals(1500, read("2026-11-18T01:00:00Z").pointAmount());

		news(new News(1, "CHALLENGE_DISCARDED", 2, "독서", null, 0));
		assertNull(read("2026-11-18T01:00:00Z").pointAmount());
	}

	@Test
	void lastChanceThenPendingThenTodoThenStartThenAllDone() {
		when(store.findUpcoming(anyLong(), any())).thenReturn(Optional.of(new Upcoming(5, "수영", LocalDate.of(2026, 11, 21))));
		when(store.findPendingApplications(1L)).thenReturn(Optional.of(new PendingApplications(4, "기상", 2)));
		today(new TodayChallenge(1, "운동", false, false), new TodayChallenge(2, "독서", false, true));
		assertEquals(Type.LAST_CHANCE, read("2026-11-18T01:00:00Z").type());

		today(new TodayChallenge(1, "운동", false, false));
		assertEquals(2, read("2026-11-18T01:00:00Z").count());
		assertEquals(Type.PENDING_APPLICATIONS, read("2026-11-18T01:00:00Z").type());

		when(store.findPendingApplications(1L)).thenReturn(Optional.empty());
		assertEquals(Type.TODO_TODAY, read("2026-11-18T01:00:00Z").type());

		today(new TodayChallenge(1, "운동", true, false));
		HomeBanner soon = read("2026-11-18T01:00:00Z");
		assertEquals(Type.STARTS_SOON, soon.type());
		assertEquals(3, soon.daysLeft());

		when(store.findUpcoming(anyLong(), any())).thenReturn(Optional.empty());
		assertEquals(Type.ALL_DONE, read("2026-11-18T01:00:00Z").type());
	}

	private void today(TodayChallenge... challenges) {
		when(store.findTodayChallenges(anyLong(), any())).thenReturn(List.of(challenges));
	}

	private void news(News... news) {
		when(store.findUnreadNews(anyLong(), any())).thenReturn(List.of(news));
	}

	private HomeBanner read(String instant) {
		return new ReadHomeBannerService(store, Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)).read(1L);
	}
}
