package com.morak.feature.user.application.query;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** 다른 모듈(채팅 등)에 공개하는 사용자 조회 API. */
public interface UserQuery {

	/** userId -> 표시용 프로필. 존재하지 않는 id는 결과에 없다. */
	Map<Long, UserProfile> findProfilesByIds(Collection<Long> userIds);

	/** 프로필을 보여 줄 수 있는 사용자인지(있고, 탈퇴하지 않았고, 온보딩을 마침). 타인 프로필(D-32 ③)과 같은 기준이다. */
	boolean isProfileVisible(long userId);

	/** 한 줄 소개. 없거나 적지 않았으면 empty. */
	Optional<String> findBio(long userId);

	record UserProfile(Long userId, String nickname, String profileImageUrl) {}
}
