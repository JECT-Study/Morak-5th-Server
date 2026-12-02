package com.morak.feature.medal.application.command;

import java.time.Instant;
import java.util.List;

/** 다른 모듈(인증 결과 확정 등)에 공개하는 메달 지급 API. */
public interface MedalCommand {

	/**
	 * 누적 완주 횟수에 맞는 메달 중 아직 없는 것을 지급한다. 이미 받은 메달은 건너뛰므로 여러 번 불러도 결과가 같다.
	 * 호출한 트랜잭션에 함께 묶인다.
	 *
	 * @param completedCount 이번 완주를 포함한 누적 완주 횟수
	 * @param challengeId 이번에 완주한 챌린지(메달을 받은 계기)
	 * @return 이번에 새로 받은 메달 코드(횟수가 적은 순). 없으면 빈 목록
	 */
	List<String> grantCompletionMedals(long userId, int completedCount, long challengeId, Instant now);
}
