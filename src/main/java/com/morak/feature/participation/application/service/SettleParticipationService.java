package com.morak.feature.participation.application.service;

import com.morak.feature.participation.application.command.ParticipationSettlementCommand;
import com.morak.feature.participation.application.port.out.ApplicantPoints;
import com.morak.feature.participation.application.port.out.SettlementPayouts;
import com.morak.feature.participation.domain.entity.Participation;
import com.morak.feature.participation.domain.policy.PointSettlement;
import com.morak.feature.participation.domain.repository.ParticipationRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 포인트 챌린지의 참가자별 정산(위키 §4.5). 계산은 {@link PointSettlement}가 하고, 이 서비스는 잠금 확인·상태 전이·지급 순서를 맡는다.
 * 결과 확정 트랜잭션 안에서 챌린지 FINALIZING → ENDED와 함께 커밋되므로 정산은 챌린지당 한 번이고, 실패하면 함께 롤백돼 FINALIZING에
 * 남는다.
 *
 * <p>정상 종료면 남은 사람이 COMPLETED, 조기 종료면 EARLY_ENDED라 참가자 상태로 어느 규칙인지 정한다. 한 챌린지에 둘이 함께 있지 않다.
 */
@Service
class SettleParticipationService implements ParticipationSettlementCommand {

	private static final Logger log = LoggerFactory.getLogger(SettleParticipationService.class);

	private final ParticipationRepository participations;
	private final ApplicantPoints points;
	private final SettlementPayouts payouts;

	SettleParticipationService(ParticipationRepository participations, ApplicantPoints points,
			SettlementPayouts payouts) {
		this.participations = participations;
		this.points = points;
		this.payouts = payouts;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Set<Long> lockPointAccounts(long challengeId) {
		Set<Long> userIds = new TreeSet<>();
		participations.findPointHeldByChallenge(challengeId).forEach(held -> userIds.add(held.getUserId()));
		points.lockAccounts(userIds);
		return userIds;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public List<SettledParticipation> settle(ChallengeSettlement settlement, Set<Long> lockedUserIds) {
		List<Participation> held = participations.findPointHeldByChallengeForUpdate(settlement.challengeId());
		for (Participation participation : held) {
			if (!lockedUserIds.contains(participation.getUserId())) {
				throw new IllegalStateException("포인트 계정을 잠그지 않은 정산 대상이 있습니다: challengeId="
						+ settlement.challengeId() + ", participationId=" + participation.getId());
			}
		}
		// 지급하기 전에 모두 상태를 바꿔, 정산할 수 없는 참가자가 하나라도 있으면 아무것도 지급하지 않고 거절한다.
		held.forEach(Participation::settle);
		Rates rates = Rates.of(settlement);
		return held.stream().map(participation -> pay(participation, settlement, rates)).toList();
	}

	private SettledParticipation pay(Participation participation, ChallengeSettlement settlement, Rates rates) {
		PointSettlement result = rates.calculate(participation);
		// 반환 0인 몫은 원장 거래를 만들지 않는다. 걸 때의 기록이 남아 결과 화면에서 차감으로 보인다(위키 §4.5).
		if (result.point() > 0) {
			payouts.payPoint(participation.getUserId(), participation.getId(), settlement.challengeTitle(),
					result.point());
		}
		if (result.wood() > 0) {
			payouts.payWood(participation.getUserId(), participation.getId(), settlement.challengeTitle(),
					result.wood());
		}
		log.info("포인트 정산: challengeId={}, participationId={}, status={}, point={}, wood={}, deducted={}",
				settlement.challengeId(), participation.getId(), participation.getStatus(), result.point(),
				result.wood(), result.deducted());
		return new SettledParticipation(participation.getId(), participation.getUserId(), result.point(),
				result.wood(), result.deducted());
	}

	/** 한 챌린지의 팀 달성률·기간과 참가자별 집계. */
	private record Rates(long challengeId, long teamSuccess, long teamTarget, long periodDays,
			Map<Long, MemberTally> tallies) {

		static Rates of(ChallengeSettlement settlement) {
			List<MemberTally> members = settlement.members();
			return new Rates(settlement.challengeId(),
					members.stream().mapToLong(MemberTally::successCount).sum(),
					members.stream().mapToLong(MemberTally::targetCount).sum(),
					PointSettlement.periodDays(settlement.startDate(), settlement.endDate()),
					members.stream().collect(Collectors.toMap(MemberTally::participationId, Function.identity())));
		}

		/** {@link Participation#settle}이 참여가 끝난 참가자(COMPLETED·EARLY_ENDED·EXPELLED)만 남긴 뒤라 그 밖의 상태는 없다. */
		PointSettlement calculate(Participation participation) {
			int pointAmount = participation.getPointAmount();
			return switch (participation.getStatus()) {
				case EXPELLED -> PointSettlement.expelled(pointAmount);
				case EARLY_ENDED -> {
					MemberTally own = tallies.get(participation.getId());
					if (own == null) {
						throw new IllegalStateException("조기 종료 참가자의 집계가 없습니다: challengeId=" + challengeId
								+ ", participationId=" + participation.getId());
					}
					yield PointSettlement.byPersonalRate(pointAmount, own.successCount(), own.targetCount());
				}
				default -> PointSettlement.byTeamRate(pointAmount, teamSuccess, teamTarget, periodDays);
			};
		}
	}
}
