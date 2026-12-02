package com.morak.feature.chat.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.feature.chat.application.dto.ChatRoomListResult;
import com.morak.feature.chat.application.dto.ChatRoomListResult.LastMessage;
import com.morak.feature.chat.application.dto.ChatRoomListResult.Room;
import com.morak.feature.chat.application.dto.ChatRoomListResult.RoomStatus;
import com.morak.feature.chat.application.port.out.ChatParticipantReader;
import com.morak.feature.chat.application.port.out.ChatRoomReader;
import com.morak.feature.chat.application.port.out.ChatRoomReader.ChatRoomInfo;
import com.morak.feature.chat.application.port.out.ChatRoomStore;
import com.morak.feature.chat.domain.exception.ChatErrorCode;
import com.morak.feature.chat.domain.repository.ChatMessageRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 채팅방 목록(진행중·종료 탭, 마지막 메시지, 안 읽은 수, 이름 검색)과 읽음 위치.
 *
 * <p>TODO(D-51): 목록·안 읽은 수·읽음 위치는 위키 §4.7에 없고 Figma "채팅"에서 가져온 제안이다. 위키는 "읽음 표시 없음"(메시지별 읽음
 * 표시)만 정하고, 채팅방 단위 안 읽은 수 배지는 정하지 않았다.
 */
@Service
public class ChatRoomService {

	/** 읽기 전용으로 끝난 방. 나머지(참여 중)는 진행중 탭이다. */
	private static final Set<String> ENDED_MY_STATUSES = Set.of("COMPLETED", "EXPELLED", "EARLY_ENDED");

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	private final ChatRoomReader roomReader;
	private final ChatRoomStore roomStore;
	private final ChatParticipantReader participantReader;
	private final ChatMessageRepository messageRepository;
	private final Clock clock;

	public ChatRoomService(
			ChatRoomReader roomReader,
			ChatRoomStore roomStore,
			ChatParticipantReader participantReader,
			ChatMessageRepository messageRepository,
			Clock clock) {
		this.roomReader = roomReader;
		this.roomStore = roomStore;
		this.participantReader = participantReader;
		this.messageRepository = messageRepository;
		this.clock = clock;
	}

	/**
	 * 내 채팅방 목록.
	 *
	 * @param status 보여 줄 탭
	 * @param keyword 챌린지명 검색어(앞뒤 공백 제외, 대소문자 무시). 없으면 전체
	 */
	@Transactional(readOnly = true)
	public ChatRoomListResult list(long userId, RoomStatus status, String keyword) {
		List<ChatRoomInfo> rooms = roomReader.findRooms(userId).stream()
				.filter(room -> !"DISCARDED".equals(room.challengeStatus()))
				.toList();
		int ongoingCount = (int) rooms.stream().filter(room -> statusOf(room) == RoomStatus.ONGOING).count();
		int endedCount = rooms.size() - ongoingCount;

		String needle = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
		// shortcut: 방마다 마지막 메시지·안 읽은 수를 따로 조회한다. 한 사람의 채팅방은 많아야 수십 개라 묶어 읽지 않는다.
		List<Room> result = rooms.stream()
				.filter(room -> statusOf(room) == status)
				.filter(room -> needle.isEmpty() || room.title().toLowerCase(Locale.ROOT).contains(needle))
				.map(room -> toRoom(userId, room))
				.sorted(Comparator
						.comparing((Room room) -> room.lastMessage() == null ? null : room.lastMessage().createdAt(),
								Comparator.nullsLast(Comparator.reverseOrder()))
						.thenComparing(Room::startDate, Comparator.reverseOrder())
						.thenComparing(Room::challengeId, Comparator.reverseOrder()))
				.toList();
		return new ChatRoomListResult(ongoingCount, endedCount, result);
	}

	/**
	 * 읽음 위치를 올린다. {@code lastReadMessageId}가 없으면 지금 마지막 메시지까지 읽은 것으로 본다. 마지막 메시지보다 큰 값은 마지막
	 * 메시지로 맞추고, 이미 더 뒤까지 읽었으면 그대로 둔다. 메시지가 없는 방이면 아무것도 하지 않는다.
	 */
	@Transactional
	public void markRead(long challengeId, long userId, Long lastReadMessageId) {
		participantReader.findReadableParticipant(challengeId, userId)
				.orElseThrow(() -> new BusinessException(ChatErrorCode.NOT_PARTICIPANT));
		if (lastReadMessageId != null && lastReadMessageId < 1) {
			throw new BusinessException(ChatErrorCode.INVALID_CURSOR);
		}
		messageRepository.findLatest(challengeId, 1).stream().findFirst().ifPresent(latest -> {
			long target = lastReadMessageId == null ? latest.getId() : Math.min(lastReadMessageId, latest.getId());
			roomStore.advanceReadCursor(challengeId, userId, target, clock.instant());
		});
	}

	private Room toRoom(long userId, ChatRoomInfo room) {
		RoomStatus status = statusOf(room);
		boolean ongoing = status == RoomStatus.ONGOING;
		// 퇴장한 사람은 퇴장 시각까지의 마지막 메시지만 본다(위키 §4.7).
		var until = "EXPELLED".equals(room.myStatus()) ? room.endedAt() : null;
		LastMessage lastMessage = roomStore.findLastMessage(room.challengeId(), until)
				.map(message -> new LastMessage(message.id(), message.type(), message.content(), message.createdAt()))
				.orElse(null);
		int unread = ongoing
				? roomStore.countUnread(room.challengeId(), userId, room.participationId(), room.joinedAt())
				: 0;
		int durationDays = (int) ChronoUnit.DAYS.between(room.startDate(), room.endDate()) + 1;
		return new Room(room.challengeId(), room.title(), room.coverImageUrl(), room.visibility(), durationDays,
				room.startDate(), room.endDate(), room.memberCount(), status, isWritable(room), unread, lastMessage);
	}

	private static RoomStatus statusOf(ChatRoomInfo room) {
		return ENDED_MY_STATUSES.contains(room.myStatus()) ? RoomStatus.ENDED : RoomStatus.ONGOING;
	}

	/** 메시지 전송 규칙과 같다: 참여 중(ACTIVE)이고 종료일 다음 날 00:00(KST) 전(ChatMessageService.send). */
	private boolean isWritable(ChatRoomInfo room) {
		return "ACTIVE".equals(room.myStatus())
				&& clock.instant().isBefore(room.endDate().plusDays(1).atStartOfDay(KST).toInstant());
	}
}
