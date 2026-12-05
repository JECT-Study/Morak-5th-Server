package com.morak.feature.medal.infrastructure.user;

import com.morak.feature.medal.application.port.out.MedalOwners;
import com.morak.feature.user.application.query.UserQuery;
import org.springframework.stereotype.Component;

/** 메달 주인 확인 포트를 사용자 모듈의 공개 조회 API로 연결한다. */
@Component
class UserQueryMedalOwners implements MedalOwners {

	private final UserQuery userQuery;

	UserQueryMedalOwners(UserQuery userQuery) {
		this.userQuery = userQuery;
	}

	@Override
	public boolean isProfileVisible(long userId) {
		return userQuery.isProfileVisible(userId);
	}
}
