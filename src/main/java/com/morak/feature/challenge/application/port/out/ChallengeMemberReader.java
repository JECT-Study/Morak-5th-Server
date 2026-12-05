package com.morak.feature.challenge.application.port.out;

import java.util.List;

/** 챌린지 상세에 보여 줄 참여자 목록을 참가·사용자 도메인에서 읽어오는 포트. */
public interface ChallengeMemberReader {

	/**
	 * 참여 확정자(ACTIVE, COMPLETED, EARLY_ENDED. 승인 대기·퇴장 고려 대상·퇴장·거절 제외)를 합류 순서로 반환한다. 방장이 맨 앞이다.
	 * role은 위키 §5 enum 문자열(HOST, DEPUTY, MEMBER) 그대로다.
	 */
	List<ChallengeMember> findMembers(long challengeId);

	/** nickname, profileImageUrl은 사용자 정보를 찾지 못하면 null이다. */
	record ChallengeMember(long userId, String nickname, String profileImageUrl, String role) {}
}
