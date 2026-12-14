package com.morak.feature.challenge.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.challenge.application.dto.result.AdminChallengeItem;
import com.morak.feature.challenge.application.dto.result.MovedToLastDay;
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
import org.springframework.transaction.annotation.Transactional;

/**
 * 운영진의 챌린지 마지막 날 되돌리기(D-60). 마지막 날 인증·검수·결과 확정을 확인하기 위한 운영 도구다. 정산이 끝난(ENDED) 챌린지는
 * 포인트·결과·메달을 되돌릴 수 없어 대상이 아니고, 조기 종료한 챌린지는 참가자 상태가 이미 끝나 있어 대상이 아니다.
 * 잠그는 것은 챌린지 행 하나뿐이다. 결과 확정도 같은 행을 잠그므로 둘이 겹치지 않는다.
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
	private final Clock clock;

	public AdminChallengeService(ChallengeRepository challenges, ChallengeReadQuery query,
			ChallengeParticipationReader participants, Clock clock) {
		this.challenges = challenges;
		this.query = query;
		this.participants = participants;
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
		challenge.moveToLastDay(today());
		log.info("챌린지 마지막 날 되돌리기: adminUserId={}, challengeId={}, status={}->{}, endDate={}->{}", adminUserId,
				challengeId, before, challenge.getStatus(), previousEndDate, challenge.getEndDate());
		return new MovedToLastDay(challengeId, challenge.getStatus().name(), challenge.getStartDate(),
				challenge.getEndDate());
	}

	private AdminChallengeItem toItem(ChallengeDetail challenge, LocalDate today) {
		boolean finalizing = challenge.status() == ChallengeStatus.FINALIZING;
		boolean earlyEnded = finalizing && participants.hasEarlyEnded(challenge.id());
		boolean movable = !earlyEnded && (finalizing || !challenge.endDate().isEqual(today));
		// 종료일 다음 날부터 어제까지가 새 의무일이다. 오늘은 아직 제출할 수 있다.
		int missedDays = movable
				? (int) Math.max(0, ChronoUnit.DAYS.between(challenge.endDate(), today) - 1)
				: 0;
		return new AdminChallengeItem(challenge.id(), challenge.title(), challenge.status().name(),
				challenge.startDate(), challenge.endDate(), challenge.currentCount(), challenge.pointAmount(), earlyEnded,
				movable, missedDays);
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), KST);
	}
}
