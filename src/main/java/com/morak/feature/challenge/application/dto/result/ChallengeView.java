package com.morak.feature.challenge.application.dto.result;

import com.morak.feature.challenge.application.port.out.ChallengeMemberReader.ChallengeMember;
import com.morak.feature.challenge.domain.enums.ChallengeCategory;
import java.time.LocalDate;
import java.util.List;

/**
 * @param participants 참여 확정자 목록(합류 순, 방장 먼저). TODO(D-55): 공개 범위·포함 상태·필드는 PM 확인 전 제안값이다.
 * @param inviteCode 공유하기용 초대 코드. 상세를 볼 수 있으면 누구에게나 준다(D-65).
 */
public record ChallengeView(long id, String title, String description, String visibility, ChallengeCategory category,
		String purpose, String commonMission, String verificationRules, String expectations, String status,
		LocalDate startDate, LocalDate endDate, int capacity, int currentCount,
		int pointAmount, String myParticipationStatus, boolean canApply, String coverImageUrl,
		List<ChallengeMember> participants, String inviteCode) {}
