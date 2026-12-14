package com.morak.feature.challenge.infrastructure.certification;

import com.morak.feature.certification.application.command.ChallengeFinalizeCommand;
import com.morak.feature.challenge.application.port.out.ChallengeFinalization;
import org.springframework.stereotype.Component;

/** 챌린지 포트를 인증 모듈의 결과 확정으로 연결한다. */
@Component
class ChallengeFinalizationAdapter implements ChallengeFinalization {

	private final ChallengeFinalizeCommand command;

	ChallengeFinalizationAdapter(ChallengeFinalizeCommand command) {
		this.command = command;
	}

	@Override
	public boolean finalizeNow(long challengeId) {
		return command.finalizeNow(challengeId);
	}
}
