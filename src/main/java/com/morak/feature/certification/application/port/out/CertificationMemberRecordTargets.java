package com.morak.feature.certification.application.port.out;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 팀원 기록 패널이 챌린지·참가·유저 도메인에서 읽는 것들. */
public interface CertificationMemberRecordTargets {

	/** 챌린지 기간(KST). 챌린지가 없으면 empty. */
	Optional<Window> findWindow(long challengeId);

	/** 그 챌린지의 참여 확정자(승인 대기·거절·퇴장 제외) 중 한 명. 없으면 empty. */
	Optional<Member> findMember(long challengeId, long userId);

	/** 그 챌린지의 참가자 목록. 합류 순서. 상태 거르기는 호출하는 쪽이 한다. */
	List<Member> findMembers(long challengeId);

	record Window(LocalDate startDate, LocalDate endDate) {}

	/**
	 * @param status participation.status
	 * @param role HOST / DEPUTY / MEMBER
	 * @param nickname 탈퇴한 사용자는 null
	 */
	record Member(long participationId, long userId, String status, String role, String nickname,
			String profileImageUrl) {}
}
