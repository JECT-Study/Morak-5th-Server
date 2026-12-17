package com.morak.common.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.exception.CommonErrorCode;
import com.morak.common.exception.RateLimitedException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class UploadTicketLimiterTest {

	private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-17T00:00:00Z"));
	private final UploadTicketLimiter limiter = new UploadTicketLimiter(new Clock() {
		@Override
		public ZoneOffset getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now.get();
		}
	});

	@Test
	void allowsTwentyPerHourPerUserThenTellsWhenToRetry() {
		for (int i = 0; i < UploadTicketLimiter.MAX_TICKETS; i++) {
			limiter.acquire(1L);
		}
		now.set(now.get().plusSeconds(600));

		var error = assertThrows(RateLimitedException.class, () -> limiter.acquire(1L));
		assertEquals(CommonErrorCode.UPLOAD_LIMIT_EXCEEDED, error.getErrorCode());
		assertEquals(3000, error.retryAfterSeconds());
		limiter.acquire(2L);

		now.set(now.get().plusSeconds(3000));
		limiter.acquire(1L);
	}
}
