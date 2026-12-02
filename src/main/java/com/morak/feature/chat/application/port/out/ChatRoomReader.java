package com.morak.feature.chat.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 채팅방 목록에 필요한 참가·챌린지 정보를 다른 도메인에서 읽어오는 포트. */
public interface ChatRoomReader {

	/**
	 * 내가 채팅 기록을 읽을 수 있는 채팅방(참여 중·완주·퇴장·조기 종료). 승인 대기·거절·시작 전 폐기된 챌린지는 없다.
	 * 순서는 보장하지 않는다.
	 */
	List<ChatRoomInfo> findRooms(long userId);

	/**
	 * @param myStatus 내 참가 상태(participation.status)
	 * @param challengeStatus challenge.status
	 * @param visibility PUBLIC 또는 PRIVATE
	 * @param memberCount 현재 참여 인원
	 * @param coverImageUrl 대표 사진 서명 URL. 없거나 저장소가 꺼져 있으면 null
	 * @param joinedAt 합류 시각. 이전 메시지는 안 읽은 수에서 뺀다
	 * @param endedAt 내 참가가 끝난 시각(퇴장·종료). 참여 중이면 null
	 */
	record ChatRoomInfo(
			long challengeId,
			long participationId,
			String myStatus,
			String title,
			String visibility,
			String challengeStatus,
			LocalDate startDate,
			LocalDate endDate,
			int memberCount,
			String coverImageUrl,
			Instant joinedAt,
			Instant endedAt) {}
}
