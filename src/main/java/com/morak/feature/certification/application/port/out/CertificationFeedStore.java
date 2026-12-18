package com.morak.feature.certification.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 인증 피드 조회. */
public interface CertificationFeedStore {

	/**
	 * 그 챌린지·날짜의 피드 행. 승인된 인증(APPROVED·AUTO_APPROVED)과, 조회자 본인의 인증(FAILED 제외)을 제출 순으로 돌려준다.
	 *
	 * @param viewerParticipationId 조회자의 참가 ID
	 * @param viewerUserId 조회자가 좋아요를 눌렀는지 볼 사용자 ID
	 */
	List<FeedRow> find(long challengeId, LocalDate certDate, long viewerParticipationId, long viewerUserId);

	/**
	 * @param imageKey 사진이 없으면 null
	 * @param liked 조회자가 좋아요를 눌렀는지
	 */
	record FeedRow(long certificationId, long participationId, String status, Instant submittedAt, String imageKey,
			int likeCount, boolean liked, String content) {}

	/** 그 챌린지의 인증 한 건(모든 상태). 다른 챌린지의 인증이면 empty. 볼 수 있는지는 호출한 쪽이 판단한다. */
	Optional<DetailRow> findDetail(long challengeId, long certificationId);

	/**
	 * @param submittedAt 미제출 FAILED는 null
	 * @param imageKey 사진이 없으면 null
	 * @param judgedBy 판정한 사용자. 판정 전·자동 승인이면 null
	 * @param judgedByAdmin 운영진이 판정하는 챌린지(포인트 챌린지)인지
	 * @param judgeRole 판정한 사용자의 그 챌린지 참가 역할. 참가자가 아니면 null
	 * @param judgeNickname 판정한 사용자의 닉네임. 탈퇴했으면 null
	 */
	record DetailRow(long certificationId, long participationId, LocalDate certDate, String status,
			Instant submittedAt, String imageKey, Long judgedBy, boolean judgedByAdmin, String judgeRole,
			String judgeNickname, Instant judgedAt, String rejectReason, String content) {}
}
