package com.morak.feature.certification.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 결과 확정의 상태 변경을 챌린지·참가 도메인에 맡긴다. 모두 호출한 트랜잭션에 함께 묶인다. */
public interface CertificationFinalizeTargets {

	/**
	 * 포인트 정산에 대비해 포인트가 걸린(HELD) 참가자의 포인트 계정을 사용자 번호 오름차순으로 잠그고 잠근 사용자 번호를 돌려준다.
	 * 락 순서(포인트 계정 → 챌린지 → 참가자)를 지키려고 {@link #lockForFinalizing} 전에 호출한다. 포인트 없는 챌린지면 비어 있다.
	 */
	Set<Long> lockPointAccounts(long challengeId);

	/**
	 * 챌린지를 잠그고, 진행 중이면 FINALIZING으로 바꾼다. 이미 FINALIZING이면 그대로, 이미 ENDED면(동시에 돈 다른 확정이 먼저 끝냄)
	 * 아무것도 바꾸지 않고 empty, 그 밖의 상태면 예외.
	 */
	Optional<FinalizingChallenge> lockForFinalizing(long challengeId, LocalDate today);

	/** 남은 ACTIVE 참가자를 COMPLETED로 바꾸고 그 참가 ID를 돌려준다. */
	List<Long> completeActive(long challengeId, Instant now);

	/** participation_result를 저장한다. 이미 있는 참가자는 건너뛴다. */
	void recordResults(List<Result> results, Instant finalizedAt);

	/**
	 * 포인트 챌린지의 걸린 포인트를 정산한다(위키 §4.5). {@link #completeActive} 뒤에 호출한다. 정상 종료의 완주자는 팀 달성률(결과의
	 * 합)로, 조기 종료의 남은 사람은 본인 결과의 개인 성공률로 반환량을 정해 포인트·장작으로 받고, 퇴장자는 0이다.
	 * {@code lockedUserIds}에 없는 포인트 보유자가 있거나 정산할 수 없는 참가자가 있으면 예외라 트랜잭션째 롤백된다.
	 *
	 * @param results 결과를 남긴 참가자 전원(퇴장자 포함)의 집계
	 * @return 정산한 참가자 수
	 */
	int settle(FinalizingChallenge challenge, List<Result> results, Set<Long> lockedUserIds);

	/** 챌린지 FINALIZING → ENDED. */
	void end(long challengeId);

	record Result(long participationId, int approvedCount, int totalCount, int currentStreak, int maxStreak,
			boolean completed) {}

	/** @param pointAmount 참여 포인트. 0이면 포인트 없는 챌린지라 정산하지 않는다 */
	record FinalizingChallenge(long challengeId, String title, int pointAmount, LocalDate startDate,
			LocalDate endDate) {

		public boolean hasPoints() {
			return pointAmount > 0;
		}
	}
}
