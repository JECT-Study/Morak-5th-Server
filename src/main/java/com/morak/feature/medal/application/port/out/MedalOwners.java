package com.morak.feature.medal.application.port.out;

/** 메달 주인(사용자)을 확인한다. 사용자 도메인은 이 포트로만 조회한다. */
public interface MedalOwners {

	/** 프로필을 보여 줄 수 있는 사용자인지. 없거나 탈퇴했거나 온보딩 전이면 false(타인 프로필과 같은 기준). */
	boolean isProfileVisible(long userId);
}
