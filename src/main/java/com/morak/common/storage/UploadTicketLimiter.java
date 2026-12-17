package com.morak.common.storage;

import com.morak.common.exception.CommonErrorCode;
import com.morak.common.exception.RateLimitedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 직접 업로드 URL 발급 횟수 제한(D-61). 사용자마다 첫 발급부터 1시간 안에 20번까지, 프로필·대표·인증 사진을 합쳐 센다.
 * 초대 코드 제한처럼 서버 1대 전제다. 서버를 여러 대로 늘릴 때는 Redis 구현으로 바꾼다.
 */
// TODO(D-61): 1시간 20회는 PM 확인 전 제안값이다.
@Component
public class UploadTicketLimiter {

	static final int MAX_TICKETS = 20;
	static final Duration WINDOW = Duration.ofHours(1);

	private final Map<Long, Window> windows = new ConcurrentHashMap<>();
	private final Clock clock;

	public UploadTicketLimiter(Clock clock) {
		this.clock = clock;
	}

	/** @throws RateLimitedException 한도를 넘음. Retry-After는 창이 끝날 때까지 */
	public void acquire(long userId) {
		Instant now = clock.instant();
		windows.values().removeIf(window -> window.endedAt(now));
		boolean[] denied = new boolean[1];
		// compute는 키 단위로 원자적이라 같은 사용자의 동시 요청도 한도를 넘지 못한다.
		Window window = windows.compute(userId, (id, current) -> {
			Window state = current == null || current.endedAt(now) ? new Window(now, 0) : current;
			denied[0] = state.count() >= MAX_TICKETS;
			return denied[0] ? state : new Window(state.start(), state.count() + 1);
		});
		if (denied[0]) {
			throw new RateLimitedException(CommonErrorCode.UPLOAD_LIMIT_EXCEEDED,
					Duration.between(now, window.start().plus(WINDOW)), "userId=" + userId);
		}
	}

	private record Window(Instant start, int count) {

		boolean endedAt(Instant now) {
			return !now.isBefore(start.plus(WINDOW));
		}
	}
}
