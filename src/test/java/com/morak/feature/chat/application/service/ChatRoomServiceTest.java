package com.morak.feature.chat.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.common.exception.BusinessException;
import com.morak.feature.chat.application.dto.ChatRoomListResult;
import com.morak.feature.chat.application.dto.ChatRoomListResult.Room;
import com.morak.feature.chat.application.dto.ChatRoomListResult.RoomStatus;
import com.morak.feature.chat.application.port.out.ChatParticipantReader;
import com.morak.feature.chat.application.port.out.ChatRoomReader;
import com.morak.feature.chat.application.port.out.ChatRoomReader.ChatRoomInfo;
import com.morak.feature.chat.application.port.out.ChatRoomStore;
import com.morak.feature.chat.domain.entity.ChatMessage;
import com.morak.feature.chat.domain.entity.ChatMessageType;
import com.morak.feature.chat.domain.exception.ChatErrorCode;
import com.morak.feature.chat.support.InMemoryChatMessageRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChatRoomServiceTest {

	private static final long USER = 10L;
	private static final Instant NOW = Instant.parse("2026-12-02T03:00:00Z");

	private final InMemoryChatMessageRepository messages = new InMemoryChatMessageRepository();
	private final FakeRoomReader rooms = new FakeRoomReader();
	private final FakeRoomStore store = new FakeRoomStore(messages);
	private final FakeParticipants participants = new FakeParticipants();
	private final ChatRoomService service = new ChatRoomService(
			rooms, store, participants, messages, Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void splitsRoomsIntoOngoingAndEndedTabsWithCounts() {
		rooms.add(room(1, "ACTIVE", "매일 아침 6시 기상", "2026-12-01", "2026-12-14", null));
		rooms.add(room(2, "ACTIVE", "영어 면접준비", "2026-12-01", "2026-12-14", null));
		rooms.add(room(3, "COMPLETED", "자소서 준비", "2026-11-01", "2026-11-14", null));
		rooms.add(room(4, "EXPELLED", "10분 운동하기", "2026-11-01", "2026-11-14", Instant.parse("2026-11-05T00:00:00Z")));
		rooms.add(room(5, "EARLY_ENDED", "독서", "2026-11-01", "2026-11-14", Instant.parse("2026-11-09T00:00:00Z")));

		ChatRoomListResult ongoing = service.list(USER, RoomStatus.ONGOING, null);
		ChatRoomListResult ended = service.list(USER, RoomStatus.ENDED, null);

		assertEquals(2, ongoing.ongoingCount());
		assertEquals(3, ongoing.endedCount());
		assertEquals(List.of(2L, 1L), ids(ongoing.rooms()));
		assertEquals(3, ended.rooms().size());
		assertTrue(ended.rooms().stream().allMatch(room -> room.status() == RoomStatus.ENDED));
	}

	@Test
	void discardedChallengesAreNotRooms() {
		ChatRoomInfo discarded = new ChatRoomInfo(9, 90, "ACTIVE", "폐기", "PRIVATE", "DISCARDED",
				LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14), 1, null, Instant.parse("2026-12-01T00:00:00Z"), null);
		rooms.add(discarded);

		ChatRoomListResult result = service.list(USER, RoomStatus.ONGOING, null);

		assertEquals(0, result.ongoingCount());
		assertTrue(result.rooms().isEmpty());
	}

	@Test
	void searchFiltersByTitleButNotTheTabCounts() {
		rooms.add(room(1, "ACTIVE", "영어 면접준비", "2026-12-01", "2026-12-14", null));
		rooms.add(room(2, "ACTIVE", "모닝 운동", "2026-12-01", "2026-12-14", null));
		rooms.add(room(3, "COMPLETED", "영어 회화", "2026-11-01", "2026-11-14", null));

		ChatRoomListResult result = service.list(USER, RoomStatus.ONGOING, "  영어 ");

		assertEquals(List.of(1L), ids(result.rooms()));
		assertEquals(2, result.ongoingCount());
		assertEquals(1, result.endedCount());
	}

	@Test
	void roomsAreOrderedByLastMessageThenRoomsWithoutMessagesLast() {
		rooms.add(room(1, "ACTIVE", "a", "2026-12-01", "2026-12-14", null));
		rooms.add(room(2, "ACTIVE", "b", "2026-12-01", "2026-12-14", null));
		rooms.add(room(3, "ACTIVE", "c", "2026-12-01", "2026-12-14", null));
		messages.save(ChatMessage.system(1L, "오래됨", LocalDateTime.of(2026, 12, 1, 1, 0)));
		messages.save(ChatMessage.system(2L, "최근", LocalDateTime.of(2026, 12, 2, 1, 0)));

		ChatRoomListResult result = service.list(USER, RoomStatus.ONGOING, null);

		assertEquals(List.of(2L, 1L, 3L), ids(result.rooms()));
		assertEquals("최근", result.rooms().get(0).lastMessage().content());
		assertNull(result.rooms().get(2).lastMessage());
	}

	@Test
	void unreadCountsOnlyOthersMessagesAfterTheReadCursor() {
		rooms.add(room(1, "ACTIVE", "a", "2026-12-01", "2026-12-14", null));
		participants.add(1L, USER, 100L, "ACTIVE");
		messages.save(userMessage(1L, 200L, "남1"));
		messages.save(userMessage(1L, 100L, "내가 보냄"));
		messages.save(userMessage(1L, 200L, "남2"));

		assertEquals(2, service.list(USER, RoomStatus.ONGOING, null).rooms().get(0).unreadCount());

		service.markRead(1L, USER, 1L);
		assertEquals(1, service.list(USER, RoomStatus.ONGOING, null).rooms().get(0).unreadCount());

		service.markRead(1L, USER, null);
		assertEquals(0, service.list(USER, RoomStatus.ONGOING, null).rooms().get(0).unreadCount());
	}

	@Test
	void readCursorOnlyMovesForwardAndIsClampedToTheLatestMessage() {
		participants.add(1L, USER, 100L, "ACTIVE");
		messages.save(userMessage(1L, 200L, "a"));
		messages.save(userMessage(1L, 200L, "b"));

		service.markRead(1L, USER, 999L);
		assertEquals(2L, store.cursor(1L, USER));

		service.markRead(1L, USER, 1L);
		assertEquals(2L, store.cursor(1L, USER));
	}

	@Test
	void markReadOnARoomWithoutMessagesDoesNothing() {
		participants.add(1L, USER, 100L, "ACTIVE");

		service.markRead(1L, USER, null);

		assertEquals(0L, store.cursor(1L, USER));
	}

	@Test
	void markReadRejectsNonParticipantsAndNonPositiveIds() {
		participants.add(1L, USER, 100L, "ACTIVE");

		assertEquals(ChatErrorCode.NOT_PARTICIPANT,
				assertThrows(BusinessException.class, () -> service.markRead(1L, 99L, null)).getErrorCode());
		assertEquals(ChatErrorCode.INVALID_CURSOR,
				assertThrows(BusinessException.class, () -> service.markRead(1L, USER, 0L)).getErrorCode());
	}

	@Test
	void endedRoomsHaveNoUnreadAndExpelledRoomsShowTheLastMessageBeforeExpel() {
		rooms.add(room(4, "EXPELLED", "퇴장", "2026-11-01", "2026-11-14", Instant.parse("2026-11-05T06:00:00Z")));
		messages.save(ChatMessage.system(4L, "퇴장 전", LocalDateTime.of(2026, 11, 5, 5, 0)));
		messages.save(ChatMessage.system(4L, "퇴장 후", LocalDateTime.of(2026, 11, 5, 7, 0)));

		Room room = service.list(USER, RoomStatus.ENDED, null).rooms().get(0);

		assertEquals(0, room.unreadCount());
		assertEquals("퇴장 전", room.lastMessage().content());
		assertFalse(room.writable());
	}

	@Test
	void writableOnlyForActiveMembersBeforeTheEndDateCloses() {
		// NOW = 2026-12-02 12:00 KST
		rooms.add(room(1, "ACTIVE", "진행", "2026-12-01", "2026-12-14", null));
		rooms.add(room(2, "ACTIVE", "어제 끝남", "2026-11-20", "2026-12-01", null));
		rooms.add(room(3, "ACTIVE", "오늘 끝남", "2026-11-20", "2026-12-02", null));

		Map<Long, Boolean> writable = new HashMap<>();
		service.list(USER, RoomStatus.ONGOING, null).rooms()
				.forEach(room -> writable.put(room.challengeId(), room.writable()));

		assertEquals(Map.of(1L, true, 2L, false, 3L, true), writable);
	}

	@Test
	void durationCountsBothEndDays() {
		rooms.add(room(1, "ACTIVE", "a", "2026-12-01", "2026-12-14", null));

		assertEquals(14, service.list(USER, RoomStatus.ONGOING, null).rooms().get(0).durationDays());
	}

	private static List<Long> ids(List<Room> list) {
		return list.stream().map(Room::challengeId).toList();
	}

	private static ChatRoomInfo room(
			long challengeId, String myStatus, String title, String start, String end, Instant endedAt) {
		return new ChatRoomInfo(challengeId, 100L, myStatus, title, "PRIVATE", "IN_PROGRESS",
				LocalDate.parse(start), LocalDate.parse(end), 4, null, Instant.parse("2026-11-01T00:00:00Z"), endedAt);
	}

	private static ChatMessage userMessage(long challengeId, long participationId, String content) {
		return ChatMessage.user(challengeId, participationId, UUID.randomUUID(), content, null,
				LocalDateTime.of(2026, 12, 2, 0, 0));
	}

	private static class FakeRoomReader implements ChatRoomReader {

		private final List<ChatRoomInfo> rooms = new java.util.ArrayList<>();

		void add(ChatRoomInfo room) {
			rooms.add(room);
		}

		@Override
		public List<ChatRoomInfo> findRooms(long userId) {
			return rooms;
		}
	}

	/** 인메모리 메시지 저장소를 보며 목록 집계와 읽음 위치를 흉내 낸다. */
	private static class FakeRoomStore implements ChatRoomStore {

		private final InMemoryChatMessageRepository messages;
		private final Map<String, Long> cursors = new HashMap<>();

		FakeRoomStore(InMemoryChatMessageRepository messages) {
			this.messages = messages;
		}

		long cursor(long challengeId, long userId) {
			return cursors.getOrDefault(challengeId + ":" + userId, 0L);
		}

		@Override
		public Optional<LastMessage> findLastMessage(long challengeId, Instant until) {
			return messages.messages.stream()
					.filter(m -> m.getChallengeId() == challengeId)
					.filter(m -> until == null || !m.getCreatedAt().toInstant(ZoneOffset.UTC).isAfter(until))
					.max(java.util.Comparator.comparing(ChatMessage::getId))
					.map(m -> new LastMessage(m.getId(), m.getType(), m.getContent(), m.getCreatedAt().toInstant(ZoneOffset.UTC)));
		}

		@Override
		public int countUnread(long challengeId, long userId, long participationId, Instant joinedAt) {
			long read = cursor(challengeId, userId);
			return (int) messages.messages.stream()
					.filter(m -> m.getChallengeId() == challengeId)
					.filter(m -> m.getId() > read)
					.filter(m -> m.getParticipationId() == null || m.getParticipationId() != participationId)
					.count();
		}

		@Override
		public void advanceReadCursor(long challengeId, long userId, long messageId, Instant now) {
			cursors.merge(challengeId + ":" + userId, messageId, Math::max);
		}
	}

	private static class FakeParticipants implements ChatParticipantReader {

		private final Map<String, ChatParticipant> byKey = new HashMap<>();

		void add(long challengeId, long userId, long participationId, String status) {
			byKey.put(challengeId + ":" + userId, new ChatParticipant(participationId, userId, "MEMBER", status));
		}

		@Override
		public Optional<ChatParticipant> findChatParticipant(Long challengeId, Long userId) {
			return Optional.ofNullable(byKey.get(challengeId + ":" + userId));
		}

		@Override
		public Map<Long, ChatSender> findSenders(Collection<Long> participationIds) {
			return Map.of();
		}

		@Override
		public Optional<LocalDate> findChallengeEndDate(Long challengeId) {
			return Optional.empty();
		}
	}
}
