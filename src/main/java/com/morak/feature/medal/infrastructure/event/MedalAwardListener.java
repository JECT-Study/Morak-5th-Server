package com.morak.feature.medal.infrastructure.event;

import com.morak.feature.certification.application.dto.event.CertificationApprovedEvent;
import com.morak.feature.certification.application.dto.event.ChallengeFinalizedEvent;
import com.morak.feature.medal.application.service.AwardMedalsService;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.ParticipantInfo;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 인증 승인·결과 확정이 커밋된 뒤 메달을 준다(위키 §4.1, D-54). 메달은 핵심 흐름보다 덜 중요해서 승인·결과 확정과 트랜잭션을 나눴다.
 * 지급이 실패해도 승인·확정은 그대로이고 로그만 남는다. 누적 횟수를 지급할 때마다 다시 세므로 빠진 레벨은 그 사람의 다음 승인·완주 때
 * 채워진다.
 *
 * <p>커밋한 스레드에서 바로 돈다. 원래 트랜잭션은 이미 끝났으므로 새 트랜잭션을 연다. 트랜잭션 밖에서 발행된 이벤트도 바로 처리한다.
 * 롤백되면 이벤트가 사라져 메달도 주지 않는다.
 */
@Component
class MedalAwardListener {

	private static final Logger log = LoggerFactory.getLogger(MedalAwardListener.class);

	private final AwardMedalsService awards;
	private final ParticipationQuery participationQuery;
	private final TransactionTemplate transaction;

	MedalAwardListener(AwardMedalsService awards, ParticipationQuery participationQuery,
			PlatformTransactionManager transactionManager) {
		this.awards = awards;
		this.participationQuery = participationQuery;
		this.transaction = new TransactionTemplate(transactionManager);
		this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	void onCertificationApproved(CertificationApprovedEvent event) {
		award("인증 승인", event.challengeId(), event.participationIds(),
				userIds -> awards.awardForCertification(event.challengeId(), userIds, event.approvedAt()));
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
	void onChallengeFinalized(ChallengeFinalizedEvent event) {
		award("결과 확정", event.challengeId(), event.completedParticipationIds(),
				userIds -> awards.awardForCompletion(event.challengeId(), userIds, event.finalizedAt()));
	}

	private void award(String trigger, long challengeId, Collection<Long> participationIds,
			Function<List<Long>, Integer> awardToUsers) {
		if (participationIds.isEmpty()) {
			return;
		}
		try {
			transaction.executeWithoutResult(status -> awardToUsers.apply(userIds(participationIds)));
		} catch (RuntimeException exception) {
			log.error("메달 지급 실패({}): challengeId={}, participationIds={}", trigger, challengeId, participationIds,
					exception);
		}
	}

	/** 메달은 사용자 단위라 참가 ID를 사용자 번호로 바꾼다. */
	private List<Long> userIds(Collection<Long> participationIds) {
		return participationQuery.findParticipantsByIds(participationIds).values().stream()
				.map(ParticipantInfo::userId)
				.distinct()
				.toList();
	}
}
