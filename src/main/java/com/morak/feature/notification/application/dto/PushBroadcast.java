package com.morak.feature.notification.application.dto;

import java.util.List;

/**
 * 알림함에 남기지 않고 여러 사용자에게 바로 보내는 푸시.
 *
 * @param url 눌렀을 때 앱이 이동할 경로(도메인 없이)
 */
public record PushBroadcast(List<Long> recipientUserIds, String title, String body, String url) {}
