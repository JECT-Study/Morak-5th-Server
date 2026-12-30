package com.morak.feature.certification.application.port.out;

/** 결과 확정 알림. 확정 트랜잭션 안에서 부르므로 롤백되면 알림도 사라진다. */
public interface CertificationFinalizeNotices {

	/** 확정한 챌린지의 완주·조기 종료 참여자에게 종료를 알린다. TODO(D-69) */
	void ended(long challengeId);
}
