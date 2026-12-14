package com.morak.feature.challenge.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.challenge.application.dto.result.AdminChallengeItem;
import com.morak.feature.challenge.application.dto.result.FinishedChallenge;
import com.morak.feature.challenge.application.dto.result.MovedToLastDay;
import com.morak.feature.challenge.application.port.out.ChallengeCertificationTimeline;
import com.morak.feature.challenge.application.port.out.ChallengeFinalization;
import com.morak.feature.challenge.application.port.out.ChallengeParticipation;
import com.morak.feature.challenge.application.port.out.ChallengeParticipationReader;
import com.morak.feature.challenge.application.query.ChallengeReadQuery;
import com.morak.feature.challenge.application.query.ChallengeReadQuery.ChallengeDetail;
import com.morak.feature.challenge.domain.entity.Challenge;
import com.morak.feature.challenge.domain.enums.ChallengeStatus;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
import com.morak.feature.challenge.domain.repository.ChallengeRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 운영진의 챌린지 마지막 날 이동(D-60). 설정한 기간은 유지하고 오늘이 마지막 날이 되게 인증·퇴장 기록까지 옮긴다. 마지막 날 인증·검수·결과 확정을 확인하기 위한 운영 도구다. 정산이 끝난(ENDED) 챌린지는
 * 포인트·결과·메달을 되돌릴 수 없어 대상이 아니고, 조기 종료한 챌린지는 참가자 상태가 이미 끝나 있어 대상이 아니다.
 * 챌린지 행을 먼저 잠근다. 결과 확정·퇴장 판정도 같은 행을 잠그므로 겹치지 않는다.
 *
 * <p>TODO(D-60): 위키에 없는 운영 기능이다.
 */
@Service
public class AdminChallengeService {

	private static final Logger log = LoggerFactory.getLogger(AdminChallengeService.class);
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	private final ChallengeRepository challenges;
	private final ChallengeReadQuery query;
	private final ChallengeParticipationReader participants;
	private final ChallengeParticipation participation;
	private final ChallengeCertificationTimeline certifications;
	private final ChallengeFinalization finalization;
	private final TransactionTemplate transaction;
	private final Clock clock;

	public AdminChallengeService(ChallengeRepository challenges, ChallengeReadQuery query,
			ChallengeParticipationReader participants, ChallengeParticipation participation,
			ChallengeCertificationTimeline certifications, ChallengeFinalization finalization,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.challenges = challenges;
		this.query = query;
		this.participants = participants;
		this.participation = participation;
		this.certifications = certifications;
		this.finalization = finalization;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<AdminChallengeItem> list() {
		LocalDate today = today();
		return query.findRunning().stream().map(challenge -> toItem(challenge, today)).toList();
	}

	/** 이미 오늘이 마지막 날인 진행 중 챌린지에 다시 요청해도 결과는 같다. */
	@Transactional
	public MovedToLastDay moveToLastDay(long adminUserId, long challengeId) {
		Challenge challenge = challenges.findByIdForUpdate(challengeId)
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
		if (challenge.getStatus() == ChallengeStatus.FINALIZING && participants.hasEarlyEnded(challengeId)) {
			throw new BusinessException(ChallengeErrorCode.NOT_MOVABLE_TO_LAST_DAY);
		}
		ChallengeStatus before = challenge.getStatus();
		LocalDate previousEndDate = challenge.getEndDate();
		LocalDate today = today();
		int shiftDays = challenge.moveToLastDay(today);
		if (shiftDays != 0) {
			participation.shiftExpelledDates(challengeId, shiftDays);
			certifications.move(challengeId, shiftDays, challenge.getStartDate(), today);
		}
		log.info("챌린지 마지막 날 이동: adminUserId={}, challengeId={}, status={}->{}, endDate={}->{}", adminUserId,
				challengeId, before, challenge.getStatus(), previousEndDate, challenge.getEndDate());
		return new MovedToLastDay(challengeId, challenge.getStatus().name(), challenge.getStartDate(),
				challenge.getEndDate());
	}

	/**
	 * 챌린지를 끝내고 바로 정산한다. 날짜 이동을 먼저 커밋하고 정산한다(정산은 포인트 계정 → 챌린지 순으로 잠가서 챌린지를 잠근 채
	 * 부를 수 없다). 판정 대기 인증이 있으면 아무것도 바꾸지 않는다.
	 */
	public FinishedChallenge finish(long adminUserId, long challengeId) {
		transaction.executeWithoutResult(status -> passLastDay(adminUserId, challengeId));
		return new FinishedChallenge(challengeId, finalization.finalizeNow(challengeId));
	}

	private void passLastDay(long adminUserId, long challengeId) {
		Challenge challenge = challenges.findByIdForUpdate(challengeId)
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
		if (challenge.getStatus() == ChallengeStatus.FINALIZING && participants.hasEarlyEnded(challengeId)) {
			throw new BusinessException(ChallengeErrorCode.NOT_FINISHABLE);
		}
		LocalDate today = today();
		int shiftDays = challenge.passLastDay(today);
		if (certifications.hasPending(challengeId)) {
			throw new BusinessException(ChallengeErrorCode.PENDING_CERTIFICATIONS);
		}
		if (shiftDays != 0) {
			participation.shiftExpelledDates(challengeId, shiftDays);
			certifications.move(challengeId, shiftDays, challenge.getStartDate(), today);
		}
		log.info("챌린지 끝내기: adminUserId={}, challengeId={}, shiftDays={}, endDate={}", adminUserId, challengeId,
				shiftDays, challenge.getEndDate());
	}

	private AdminChallengeItem toItem(ChallengeDetail challenge, LocalDate today) {
		boolean finalizing = challenge.status() == ChallengeStatus.FINALIZING;
		boolean earlyEnded = finalizing && participants.hasEarlyEnded(challenge.id());
		boolean movable = !earlyEnded && (finalizing || !challenge.endDate().isEqual(today));
		int shiftDays = movable ? (int) ChronoUnit.DAYS.between(challenge.endDate(), today) : 0;
		return new AdminChallengeItem(challenge.id(), challenge.title(), challenge.status().name(),
				challenge.startDate(), challenge.endDate(), challenge.currentCount(), challenge.pointAmount(), earlyEnded,
				movable, shiftDays,
				!earlyEnded && !challenge.endDate().isAfter(today));
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), KST);
	}
}
