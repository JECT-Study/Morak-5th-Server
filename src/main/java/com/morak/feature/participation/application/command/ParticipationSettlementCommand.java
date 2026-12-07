package com.morak.feature.participation.application.command;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * 다른 모듈(인증의 결과 확정)에 공개하는 포인트 정산 API(위키 §4.5). 정상 종료는 팀 달성률, 조기 종료는 남은 사람의 개인 성공률로
 * 정산한다.
 *
 * <p>모두 호출한 쪽의 트랜잭션에 참여한다. 트랜잭션 없이 호출하면 예외가 난다. 락 순서는 포인트 계정 → 챌린지 → 참가자 → 장작
 * 계정이다. {@link #lockPointAccounts}로 포인트 계정을 먼저 잠그고, 호출한 쪽이 챌린지를 잠근 뒤 {@link #settle}이 참가자 행을
 * 잠그고 장작을 줄 때 장작 계정을 잠근다.
 */
public interface ParticipationSettlementCommand {

	/**
	 * 정산에 대비해 포인트가 걸린(HELD) 참가자의 포인트 계정을 사용자 번호 오름차순으로 잠근다. 락 순서를 지키려고 챌린지를 잠그기 전에
	 * 호출한다. 잠근 사용자 번호를 돌려준다.
	 */
	Set<Long> lockPointAccounts(long challengeId);

	/**
	 * 포인트 챌린지의 걸린 포인트를 정산한다. 챌린지를 잠그고 남은 ACTIVE를 COMPLETED로 바꾼 뒤에 호출한다.
	 *
	 * <ul>
	 *   <li>완주자(COMPLETED, 정상 종료): 팀 달성률(모든 참가자 집계의 합)과 기간으로 반환량을 정한다. 추가 보상이 있을 수 있다.
	 *   <li>조기 종료 남은 사람(EARLY_ENDED): 본인 집계의 개인 성공률로 정하고 상한 100%, 추가 보상은 없다.
	 *   <li>퇴장자(EXPELLED): 0. 원장 거래를 만들지 않는다.
	 *   <li>반환량 중 원래 포인트까지는 85% 포인트·15% 장작, 추가 보상은 전부 장작이다. 원장 멱등키는 포인트·장작 모두
	 *       SETTLE:{participationId}이고 0인 몫은 원장 거래를 만들지 않는다.
	 *   <li>포인트 상태를 HELD → SETTLED로 바꾸므로 다시 호출하면 정산할 참가자가 없다.
	 *   <li>참여가 끝나지 않은 참가자에게 포인트가 걸려 있거나 {@code lockedUserIds}에 없는 포인트 보유자가 있으면 아무것도 지급하기
	 *       전에 예외.
	 * </ul>
	 */
	List<SettledParticipation> settle(ChallengeSettlement settlement, Set<Long> lockedUserIds);

	/**
	 * 챌린지 정산 입력.
	 *
	 * @param challengeTitle 원장에 남길 거래 당시 챌린지 이름
	 * @param members 결과를 남긴 참가자 전원(퇴장자 포함)의 집계. 팀 달성률은 이 합이다
	 */
	record ChallengeSettlement(long challengeId, String challengeTitle, LocalDate startDate, LocalDate endDate,
			List<MemberTally> members) {}

	/**
	 * 참가자 한 명의 의무 기간 집계. 퇴장일·조기 종료일부터는 빠져 있다.
	 *
	 * @param successCount 의무 기간 안의 성공(APPROVED·AUTO_APPROVED) 수
	 * @param targetCount 의무 일수
	 */
	record MemberTally(long participationId, int successCount, int targetCount) {}

	/**
	 * 정산한 참가자.
	 *
	 * @param returnedPoint 포인트로 돌려준 양
	 * @param returnedWood 장작으로 준 양(원금 반환의 장작 몫 + 기간별 추가 보상)
	 * @param deductedPoint 차감 = 걸어 둔 포인트 − 원금 반환. 저장하지 않는다
	 */
	record SettledParticipation(long participationId, long userId, int returnedPoint, int returnedWood,
			int deductedPoint) {}
}
