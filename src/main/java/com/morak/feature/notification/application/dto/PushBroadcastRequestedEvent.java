package com.morak.feature.notification.application.dto;

import java.util.Optional;
import java.util.function.Supplier;

/** 커밋 뒤 푸시 스레드에서 내용을 만들어 보낸다. 푸시가 꺼져 있으면 만들지도 않는다. */
public record PushBroadcastRequestedEvent(Supplier<Optional<PushBroadcast>> broadcast) {}
