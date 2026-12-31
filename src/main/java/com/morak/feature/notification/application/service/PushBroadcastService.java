package com.morak.feature.notification.application.service;

import com.morak.feature.notification.application.dto.PushBroadcast;
import com.morak.feature.notification.application.dto.PushBroadcastRequestedEvent;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/** 다른 도메인에 공개하는 "알림함 없이 푸시만" 요청 창구. */
@Service
public class PushBroadcastService {

	private final ApplicationEventPublisher events;

	public PushBroadcastService(ApplicationEventPublisher events) {
		this.events = events;
	}

	/** 호출한 트랜잭션이 커밋돼야 발송한다. 트랜잭션 밖에서 부르면 아무것도 보내지 않는다. */
	public void requestAfterCommit(Supplier<Optional<PushBroadcast>> broadcast) {
		events.publishEvent(new PushBroadcastRequestedEvent(broadcast));
	}
}
