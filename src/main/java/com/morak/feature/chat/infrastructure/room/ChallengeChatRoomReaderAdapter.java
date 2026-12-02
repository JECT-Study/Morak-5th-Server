package com.morak.feature.chat.infrastructure.room;

import com.morak.feature.challenge.application.query.ChallengeReadQuery;
import com.morak.feature.challenge.application.query.ChallengeReadQuery.ChallengeDetail;
import com.morak.feature.challenge.application.service.ChallengeCoverImages;
import com.morak.feature.chat.application.port.out.ChatRoomReader;
import com.morak.feature.participation.application.query.ParticipationQuery;
import com.morak.feature.participation.application.query.ParticipationQuery.MyParticipation;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 채팅방 목록 포트를 참가·챌린지 모듈의 공개 조회 API로 연결한다. */
@Component
public class ChallengeChatRoomReaderAdapter implements ChatRoomReader {

	/**
	 * 채팅 기록을 읽을 수 있는 내 참가 상태. 승인 대기(PENDING)·거절·무효·시작 전 폐기는 채팅방이 없다(위키 §4.7).
	 * 시작 보류(START_HELD) 챌린지의 참여자(ACTIVE)는 시작 전부터 채팅할 수 있으므로 방에 포함한다.
	 */
	private static final Set<String> ROOM_STATUSES =
			Set.of("ACTIVE", "EXPEL_NOTICED", "COMPLETED", "EXPELLED", "EARLY_ENDED");

	private final ParticipationQuery participationQuery;
	private final ChallengeReadQuery challengeQuery;
	private final ChallengeCoverImages coverImages;

	public ChallengeChatRoomReaderAdapter(
			ParticipationQuery participationQuery, ChallengeReadQuery challengeQuery, ChallengeCoverImages coverImages) {
		this.participationQuery = participationQuery;
		this.challengeQuery = challengeQuery;
		this.coverImages = coverImages;
	}

	@Override
	public List<ChatRoomInfo> findRooms(long userId) {
		List<MyParticipation> mine = participationQuery.findMyParticipations(userId, ROOM_STATUSES);
		if (mine.isEmpty()) {
			return List.of();
		}
		Map<Long, ChallengeDetail> challenges = challengeQuery
				.findByIds(mine.stream().map(MyParticipation::challengeId).distinct().toList()).stream()
				.collect(Collectors.toMap(ChallengeDetail::id, Function.identity()));
		Map<String, String> urls = coverImages.urls(challenges.values().stream()
				.map(ChallengeDetail::coverImageKey)
				.filter(Objects::nonNull)
				.distinct()
				.toList());
		return mine.stream()
				.filter(participation -> challenges.containsKey(participation.challengeId()))
				.map(participation -> toInfo(participation, challenges.get(participation.challengeId()), urls))
				.toList();
	}

	private static ChatRoomInfo toInfo(MyParticipation mine, ChallengeDetail challenge, Map<String, String> urls) {
		String key = challenge.coverImageKey();
		return new ChatRoomInfo(
				challenge.id(),
				mine.participationId(),
				mine.status(),
				challenge.title(),
				challenge.visibility().name(),
				challenge.status().name(),
				challenge.startDate(),
				challenge.endDate(),
				challenge.currentCount(),
				key == null ? null : urls.get(key),
				mine.joinedAt(),
				mine.endedAt());
	}
}
