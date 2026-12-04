package com.morak.feature.participation.application.port.out;

import java.time.LocalDate;
import java.util.Optional;

/** 지원·승인이 챌린지 도메인에서 읽고 바꾸는 것들. */
public interface ApplicationChallenges {

	/** 잠금 없이 읽는다. 개설 후 바뀌지 않는 값을 락 순서 때문에 먼저 알아야 할 때 쓴다. */
	Optional<ChallengeInfo> find(long challengeId);

	/** 챌린지 행을 잠그고 읽는다. */
	Optional<ChallengeInfo> lock(long challengeId);

	/** 승인으로 챌린지 참여 인원을 1 늘린다. */
	void acceptMember(long challengeId);

	/** 방장·부방장 승계로 챌린지의 방장을 바꾼다. 호출한 쪽의 트랜잭션에 참여한다. */
	void changeOwner(long challengeId, long newOwnerUserId);

	/** 조기 종료로 챌린지 종료일을 오늘로 바꾸고 FINALIZING으로 둔다. 호출한 쪽의 트랜잭션에 참여한다. */
	void endEarly(long challengeId, LocalDate today);

	/** 동시 참여 한도 안에서 더 참여할 수 있는지. 위키 §4.3, O-17. */
	boolean canJoinMore(long userId);

	/**
	 * 비공개 챌린지의 초대 코드가 맞는지 확인한다. 틀린 코드는 초대 코드 조회와 같은 실패 횟수에 더한다(위키 §4.2, D-40).
	 *
	 * @throws com.morak.common.exception.RateLimitedException 실패 한도를 넘었으면 맞는 코드여도 던진다
	 */
	boolean matchesInviteCode(long userId, ChallengeInfo challenge, String inviteCode);

	record ChallengeInfo(
			long challengeId,
			long ownerUserId,
			String title,
			boolean isPrivate,
			String inviteCode,
			boolean recruiting,
			boolean full,
			int pointAmount,
			int remainingSlots) {}
}
