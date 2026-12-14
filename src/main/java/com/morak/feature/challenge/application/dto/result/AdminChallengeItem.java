package com.morak.feature.challenge.application.dto.result;

import java.time.LocalDate;

/**
 * 운영진 챌린지 목록의 한 줄(D-60).
 *
 * @param movable 마지막 날로 되돌릴 수 있는지. 이미 오늘이 마지막 날이거나 조기 종료한 챌린지는 false다.
 * @param missedDays 되돌리면 새로 의무일이 되는 지난 날짜 수. 종료일이 이미 지난 챌린지에서만 0보다 크고, 그날 인증이 없는 참가자는
 *     실패로 집계된다.
 */
public record AdminChallengeItem(long challengeId, String title, String status, LocalDate startDate, LocalDate endDate,
		int currentCount, int pointAmount, boolean earlyEnded, boolean movable, int missedDays) {}
