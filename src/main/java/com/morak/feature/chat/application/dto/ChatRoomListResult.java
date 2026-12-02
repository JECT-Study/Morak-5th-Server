package com.morak.feature.chat.application.dto;

import com.morak.feature.chat.domain.entity.ChatMessageType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 채팅방 목록(탭 화면).
 *
 * @param ongoingCount 진행중 채팅방 수(검색어와 무관)
 * @param endedCount 종료된 채팅방 수(검색어와 무관)
 * @param rooms 선택한 탭의 채팅방. 마지막 메시지가 최근인 순
 */
public record ChatRoomListResult(int ongoingCount, int endedCount, List<Room> rooms) {

	public enum RoomStatus {
		ONGOING,
		ENDED
	}

	/**
	 * @param writable 지금 메시지를 보낼 수 있으면 true. false면 입력창 대신 읽기 전용 안내를 보여 준다
	 * @param unreadCount 안 읽은 메시지 수. 종료된 채팅방은 0이고, {@code MAX_UNREAD}면 "999+"다
	 * @param lastMessage 대화가 없으면 null
	 */
	public record Room(
			long challengeId,
			String title,
			String coverImageUrl,
			String visibility,
			int durationDays,
			LocalDate startDate,
			LocalDate endDate,
			int memberCount,
			RoomStatus status,
			boolean writable,
			int unreadCount,
			LastMessage lastMessage) {}

	public record LastMessage(long id, ChatMessageType type, String content, Instant createdAt) {}
}
