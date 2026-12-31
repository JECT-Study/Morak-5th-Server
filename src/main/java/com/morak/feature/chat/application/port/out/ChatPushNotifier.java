package com.morak.feature.chat.application.port.out;

/** 새 채팅 메시지를 팀원에게 푸시로 알리는 포트. */
public interface ChatPushNotifier {

	/** 메시지를 저장한 트랜잭션 안에서 부른다. 푸시는 커밋 뒤에 별도 스레드에서 나가고, 실패해도 전송에는 영향이 없다. */
	void messagePosted(Long challengeId, Long senderParticipationId, String content);
}
