package com.morak.feature.ad.application.dto.result;

/**
 * 오늘 광고 보상을 더 받을 수 있는 횟수.
 *
 * @param remainingToday 오늘(KST) 남은 횟수. 0 이상
 * @param dailyLimit 하루 최대 횟수
 */
public record AdRemaining(int remainingToday, int dailyLimit) {
}
