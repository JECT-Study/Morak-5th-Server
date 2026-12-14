package com.morak.feature.certification.application.command;

/** 다른 모듈에 공개하는 결과 확정 API(D-60). */
public interface ChallengeFinalizeCommand {

	/** 종료일이 지난 챌린지 하나를 바로 확정·정산한다. 자체 트랜잭션을 쓴다. @return 종료(ENDED)했으면 true */
	boolean finalizeNow(long challengeId);
}
