package com.morak.feature.certification.application.service;

import com.morak.feature.certification.application.command.ChallengeFinalizeCommand;
import com.morak.feature.certification.application.dto.event.ChallengeFinalizedEvent;
import com.morak.feature.certification.application.port.out.CertificationFinalizeNotices;
import com.morak.feature.certification.application.port.out.CertificationFinalizeStore;
import com.morak.feature.certification.application.port.out.CertificationFinalizeStore.Member;
import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets;
import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets.FinalizingChallenge;
import com.morak.feature.certification.application.port.out.CertificationFinalizeTargets.Result;
import com.morak.feature.certification.domain.vo.CertificationTally;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 챌린지 결과 확정·종료와 포인트 정산(위키 §4.5 정산 실행 규칙, §4.9 ⑧). 종료일이 지난 IN_PROGRESS 챌린지를 FINALIZING으로 바꾸고,
 * FINALIZING에서 의무 기간 안의 판정 대기가 0건이면 같은 트랜잭션에서 남은 ACTIVE → COMPLETED, participation_result 저장, (포인트
 * 챌린지면) 정산, 챌린지 ENDED로 확정한다. 조기 종료된 챌린지는 남은 사람이 EARLY_ENDED라 완주가 아니고 메달도 없다. 완주자 메달(§4.1)은
 * 이 트랜잭션이 커밋된 뒤 메달 모듈이 {@link ChallengeFinalizedEvent}를 받아 따로 준다(D-54). 확정 시각은
 * participation_result.finalized_at에 남고 채팅 종료(⑨)는 이 값으로 계산한다.
 *
 * <p>챌린지마다 한 트랜잭션이라 한 건이 실패하면 그 챌린지만 롤백돼 그 전 상태에 남고 다음 실행에서 다시 시도한다. ENDED는 대상에서
 * 빠지고 결과 행은 참가자마다 한 번만 저장돼 여러 번 돌려도 결과가 같다.
 *
 * <p>포인트 챌린지는 정산을 FINALIZING → ENDED와 같은 트랜잭션에 묶어 챌린지당 한 번만 정산한다(§4.5). 정상 종료는 팀 달성률,
 * 조기 종료는 남은 사람의 개인 성공률(종료 전날까지)로 정산하고 퇴장자는 0이다. 락 순서(포인트 계정 → 챌린지 → 참가자 → 장작
 * 계정)를 지키려고 포인트가 걸린 참가자의 포인트 계정을 챌린지보다 먼저 잠근다. 두 실행이 겹치면 늦은 쪽은 잠금을 기다린 뒤 ENDED를
 * 보고 건너뛴다. 실행 시점은 둘이다.
 * <ul>
 *   <li>운영진 검수 직후({@link #runAfterReview}, ⑦): 검수로 마지막 미판정이 끝나면 바로 정산한다. 그 검수가 일으킨 퇴장으로 조기
 *       종료됐으면 그날 바로 정산한다.
 *   <li>매일 00:10 KST 보정({@link #runPointChallenges}): 검수 직후 정산이 실패했거나, 마지막 검수가 종료일 안에 끝나 종료일이 지나기
 *       전이었던 챌린지를 줍는다.
 * </ul>
 *
 * <p>TODO(D-47): 포인트 없는 챌린지는 실행 시각이 위키에 없어 12:05 퇴장 판정(⑥) 바로 뒤에 같은 스케줄러에서 돈다. 정오 자동
 * 승인(⑤)으로 마지막 의무일 인증까지 판정된 뒤라 정상 종료는 종료일 다음 날 12:05에, 조기 종료는 퇴장 당일 12:05에 확정된다. 판정
 * 대기가 남으면 다음 날 다시 본다.
 */
@Service
public class FinalizeChallengesService implements ChallengeFinalizeCommand {

	private static final Logger log = LoggerFactory.getLogger(FinalizeChallengesService.class);
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	private final CertificationFinalizeStore store;
	private final CertificationFinalizeTargets targets;
	private final CertificationFinalizeNotices notices;
	private final ApplicationEventPublisher events;
	private final TransactionTemplate transaction;
	private final Clock clock;

	public FinalizeChallengesService(CertificationFinalizeStore store, CertificationFinalizeTargets targets,
			CertificationFinalizeNotices notices, ApplicationEventPublisher events,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.store = store;
		this.targets = targets;
		this.notices = notices;
		this.events = events;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** 포인트 없는 챌린지를 확정한다(12:05). @return 종료(ENDED)한 챌린지 수 */
	public int run() {
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, KST);
		return finalizeAll(store.findCandidates(today), today, now);
	}

	/**
	 * 포인트 챌린지를 확정·정산한다(00:10 보정). TODO: 보정 실행 시각 00:10은 위키에 없어 2026-12-05 결정값으로 둔 임시값이다.
	 *
	 * @return 종료(ENDED)한 챌린지 수
	 */
	public int runPointChallenges() {
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, KST);
		return finalizeAll(store.findPointCandidates(today), today, now);
	}

	/**
	 * ⑦ 운영진 검수가 커밋된 직후 그 챌린지가 포인트 챌린지이고 FINALIZING(조기 종료 포함)이거나 종료일이 지났으면 바로 확정·정산한다.
	 * 의무 기간 안의 판정 대기가 남았으면 아무것도 확정하지 않는다. 같은 검수의 퇴장 판정({@link ExpelFailedParticipantsService#runAfterReview})
	 * 뒤에 불러야 그 퇴장으로 생긴 조기 종료가 바로 정산된다. 실패해도 검수 결과는 그대로 두고 로그만 남긴다(00:10 보정이 다시 시도한다).
	 *
	 * @return 이번 호출로 종료(ENDED)했는지
	 */
	public boolean runAfterReview(long challengeId) {
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, KST);
		try {
			if (!store.isPointCandidate(challengeId, today)) {
				return false;
			}
			return Boolean.TRUE.equals(transaction.execute(status -> finalizeOne(challengeId, today, now)));
		} catch (RuntimeException exception) {
			log.error("검수 후 결과 확정·정산 실패: challengeId={}", challengeId, exception);
			return false;
		}
	}

	@Override
	public boolean finalizeNow(long challengeId) {
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, KST);
		try {
			return Boolean.TRUE.equals(transaction.execute(status -> finalizeOne(challengeId, today, now)));
		} catch (RuntimeException exception) {
			log.error("운영진 요청 결과 확정·정산 실패: challengeId={}", challengeId, exception);
			return false;
		}
	}

	private int finalizeAll(List<Long> challengeIds, LocalDate today, Instant now) {
		int ended = 0;
		for (long challengeId : challengeIds) {
			try {
				if (Boolean.TRUE.equals(transaction.execute(status -> finalizeOne(challengeId, today, now)))) {
					ended++;
				}
			} catch (RuntimeException exception) {
				log.error("결과 확정 실패: challengeId={}", challengeId, exception);
			}
		}
		return ended;
	}

	private boolean finalizeOne(long challengeId, LocalDate today, Instant now) {
		// 포인트 없는 챌린지는 포인트가 걸린 참가자가 없어 아무것도 잠그지 않는다.
		Set<Long> lockedUserIds = targets.lockPointAccounts(challengeId);
		Optional<FinalizingChallenge> locked = targets.lockForFinalizing(challengeId, today);
		if (locked.isEmpty()) {
			return false;
		}
		FinalizingChallenge challenge = locked.get();
		List<Member> members = store.findMembers(challengeId);
		int pending = members.stream().mapToInt(Member::pendingCount).sum();
		if (pending > 0) {
			log.info("결과 확정 보류(판정 대기): challengeId={}, pending={}", challengeId, pending);
			return false;
		}
		List<Result> results = members.stream().map(FinalizeChallengesService::toResult).toList();
		List<Long> completed = targets.completeActive(challengeId, now);
		targets.recordResults(results, now);
		if (challenge.hasPoints()) {
			settle(challenge, results, lockedUserIds);
		}
		targets.end(challengeId);
		notices.ended(challengeId);
		events.publishEvent(new ChallengeFinalizedEvent(challengeId, completed, now));
		log.info("결과 확정: challengeId={}, members={}", challengeId, members.size());
		return true;
	}

	/**
	 * 정산은 저장한 참가자별 결과와 같은 집계를 쓴다(퇴장자의 퇴장 전 성공·실패 포함, 퇴장일·조기 종료일부터 제외). 팀 대상이나 조기 종료
	 * 남은 사람의 본인 대상이 0이면 정할 규칙이 없어 정산 쪽이 거절하고 FINALIZING에 남는다.
	 */
	private void settle(FinalizingChallenge challenge, List<Result> results, Set<Long> lockedUserIds) {
		int settled = targets.settle(challenge, results, lockedUserIds);
		log.info("포인트 정산: challengeId={}, settled={}", challenge.challengeId(), settled);
	}

	/** 아직 ACTIVE인 사람만 완주다. 퇴장자·조기 종료 남은 사람(EARLY_ENDED)은 완주가 아니다(위키 §2, §4.4). */
	private static Result toResult(Member member) {
		CertificationTally tally = CertificationTally.of(member.startDate(), member.lastDay(), member.successDates());
		return new Result(member.participationId(), tally.approvedCount(), tally.totalCount(), tally.currentStreak(),
				tally.maxStreak(), member.active());
	}
}
