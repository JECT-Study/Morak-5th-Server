package com.morak.feature.challenge.application.dto.result;

import java.time.LocalDate;

/**
 * 운영진 챌린지 목록의 한 줄(D-60).
 *
 * @param movable 마지막 날로 옮길 수 있는지. 이미 오늘이 마지막 날이거나 조기 종료한 챌린지는 false다.
 * @param shiftDays 옮기면 기간이 이동하는 일수. 음수면 그만큼 앞당겨 남은 날을 지난 것으로 만들고, 양수면 지난 챌린지를 뒤로 옮긴다.
 * @param finishable 끝낼 수 있는지. 마지막 날이 됐거나 지났고 조기 종료가 아니면 true다.
 */
public record AdminChallengeItem(long challengeId, String title, String status, LocalDate startDate, LocalDate endDate,
		int currentCount, int pointAmount, boolean earlyEnded, boolean movable, int shiftDays, boolean finishable) {}
