package com.morak.feature.ad.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.morak.feature.ad.application.dto.result.AdRemaining;
import com.morak.feature.ad.application.port.out.AdRewardPoints;
import org.junit.jupiter.api.Test;

class ReadAdRemainingServiceTest {

	private static final long USER = 10L;

	private final AdRewardPoints points = mock(AdRewardPoints.class);
	private final ReadAdRemainingService service = new ReadAdRemainingService(points);

	@Test
	void fullLimitWhenNothingReceivedToday() {
		when(points.todayRewardCount(USER)).thenReturn(0);

		assertEquals(new AdRemaining(5, 5), service.read(USER));
	}

	@Test
	void subtractsRewardsReceivedToday() {
		when(points.todayRewardCount(USER)).thenReturn(2);

		assertEquals(new AdRemaining(3, 5), service.read(USER));
	}

	@Test
	void zeroWhenLimitIsReached() {
		when(points.todayRewardCount(USER)).thenReturn(5);

		assertEquals(new AdRemaining(0, 5), service.read(USER));
	}

	@Test
	void neverGoesNegative() {
		when(points.todayRewardCount(USER)).thenReturn(7);

		assertEquals(0, service.read(USER).remainingToday());
	}

	@Test
	void onlyReadsTheCount() {
		when(points.todayRewardCount(USER)).thenReturn(1);

		service.read(USER);

		verify(points).todayRewardCount(USER);
		verifyNoMoreInteractions(points);
	}
}
