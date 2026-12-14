package com.morak.feature.challenge.application.port.out;

/** 챌린지 결과 확정·정산을 바로 실행한다(D-60). */
public interface ChallengeFinalization {

	/** 트랜잭션 밖에서 부른다. @return 종료(ENDED)했으면 true. 실패하면 false이고 정기 배치가 다시 시도한다 */
	boolean finalizeNow(long challengeId);
}
