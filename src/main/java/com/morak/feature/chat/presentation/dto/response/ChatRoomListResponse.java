package com.morak.feature.chat.presentation.dto.response;

import com.morak.feature.chat.application.dto.ChatRoomListResult;
import com.morak.feature.chat.application.dto.ChatRoomListResult.RoomStatus;
import com.morak.feature.chat.domain.entity.ChatMessageType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ChatRoomListResponse(
		@Schema(description = "진행중 채팅방 수(검색어와 무관). 탭 숫자", example = "3")
		int ongoingCount,
		@Schema(description = "종료된 채팅방 수(검색어와 무관). 탭 숫자", example = "2")
		int endedCount,
		@Schema(description = "선택한 탭의 채팅방. 마지막 메시지가 최근인 순")
		List<RoomResponse> rooms) {

	public static ChatRoomListResponse from(ChatRoomListResult result) {
		return new ChatRoomListResponse(
				result.ongoingCount(),
				result.endedCount(),
				result.rooms().stream().map(RoomResponse::from).toList());
	}

	public record RoomResponse(
			@Schema(description = "챌린지 ID. 채팅방 ID와 같다", example = "12")
			long challengeId,
			@Schema(description = "챌린지명")
			String title,
			@Schema(description = "대표 사진 URL. 없으면 null", nullable = true)
			String coverImageUrl,
			@Schema(description = "PUBLIC(공개) 또는 PRIVATE(비공개)", example = "PRIVATE")
			String visibility,
			@Schema(description = "챌린지 기간(일). 시작일~종료일 포함", example = "14")
			int durationDays,
			@Schema(description = "시작일(KST)", example = "2026-12-01")
			LocalDate startDate,
			@Schema(description = "종료일(KST)", example = "2026-12-14")
			LocalDate endDate,
			@Schema(description = "현재 참여 인원", example = "8")
			int memberCount,
			@Schema(description = "ONGOING(진행중) 또는 ENDED(종료·퇴장·조기 종료로 읽기 전용)")
			RoomStatus status,
			@Schema(description = "지금 메시지를 보낼 수 있으면 true. false면 읽기 전용 안내를 보여 준다")
			boolean writable,
			@Schema(description = "안 읽은 메시지 수. 종료된 방은 0, 1000이면 \"999+\"로 보여 준다", example = "3")
			int unreadCount,
			@Schema(description = "마지막 메시지. 대화가 없으면 null", nullable = true)
			LastMessageResponse lastMessage) {

		static RoomResponse from(ChatRoomListResult.Room room) {
			return new RoomResponse(
					room.challengeId(),
					room.title(),
					room.coverImageUrl(),
					room.visibility(),
					room.durationDays(),
					room.startDate(),
					room.endDate(),
					room.memberCount(),
					room.status(),
					room.writable(),
					room.unreadCount(),
					room.lastMessage() == null ? null : LastMessageResponse.from(room.lastMessage()));
		}
	}

	public record LastMessageResponse(
			@Schema(description = "메시지 ID", example = "101")
			long id,
			@Schema(description = "USER: 참가자 메시지, SYSTEM: 서버 안내 메시지")
			ChatMessageType type,
			@Schema(description = "미리보기 내용")
			String content,
			@Schema(description = "작성 시각 (UTC, 화면에는 KST로 변환)", example = "2026-12-02T01:00:00Z")
			Instant createdAt) {

		static LastMessageResponse from(ChatRoomListResult.LastMessage message) {
			return new LastMessageResponse(message.id(), message.type(), message.content(), message.createdAt());
		}
	}
}
