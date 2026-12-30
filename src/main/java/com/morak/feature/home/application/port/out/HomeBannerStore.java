package com.morak.feature.home.application.port.out;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** 홈 알림 칸에 필요한 값을 읽는다. 읽기만 한다. */
public interface HomeBannerStore {

	/** since(UTC) 이후에 온, 아직 읽지 않은 소식 알림. 최신 순. */
	List<News> findUnreadNews(long userId, LocalDateTime since);

	/** 오늘 인증해야 하는 내 챌린지(진행 중, 참여 중). 참가 순. */
	List<TodayChallenge> findTodayChallenges(long userId, LocalDate today);

	/** 내가 방장인 모집·시작 보류 챌린지 중 승인 대기 신청이 가장 오래 기다린 곳. */
	Optional<PendingApplications> findPendingApplications(long userId);

	/** 참여가 확정돼 시작을 기다리는 챌린지 중 가장 빨리 시작하는 곳. */
	Optional<Upcoming> findUpcoming(long userId, LocalDate today);

	/**
	 * @param type 알림 종류 이름
	 * @param certificationId 인증 거절 알림일 때만
	 * @param pointAmount 내가 그 챌린지에 건 포인트
	 */
	record News(long notificationId, String type, long challengeId, String challengeTitle, Long certificationId,
			int pointAmount) {}

	/**
	 * @param submitted 오늘 인증을 냈는지
	 * @param lastChance 한 번 더 실패하면 퇴장인지
	 */
	record TodayChallenge(long challengeId, String challengeTitle, boolean submitted, boolean lastChance) {}

	record PendingApplications(long challengeId, String challengeTitle, int count) {}

	record Upcoming(long challengeId, String challengeTitle, LocalDate startDate) {}
}
