package com.morak.feature.report.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/** 신고 대상을 다른 도메인에서 찾는 포트. 없거나 신고자가 볼 수 없는 대상은 empty다. */
public interface ReportTargetReader {

	Optional<Target> certification(long viewerUserId, long certificationId);

	Optional<Target> chatMessage(long viewerUserId, long messageId);

	Optional<Target> profile(long userId);

	/**
	 * 신고 시점의 대상. 나중에 프로필이 바뀌어도 운영진이 확인할 수 있게 그대로 저장한다.
	 *
	 * @param content 메시지 원문 / 인증 글 / 한 줄 소개. 없으면 null
	 * @param imageRef 인증 사진의 저장 키(답글이면 원본 인증의 사진), 프로필 신고는 프로필 사진 주소. 없으면 null
	 * @param targetAt 메시지 전송 / 인증 제출 시각. 프로필은 null
	 * @param certDate 인증 대상일(답글이면 원본 인증의 날짜). 없으면 null
	 * @param certificationId 신고한 인증 또는 답글의 원본 인증. 없으면 null
	 */
	record Target(long userId, String nickname, Long challengeId, String challengeTitle, String content,
			String imageRef, Instant targetAt, LocalDate certDate, Long certificationId) {}
}
