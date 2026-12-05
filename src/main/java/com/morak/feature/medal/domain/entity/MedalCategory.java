package com.morak.feature.medal.domain.entity;

/** 메달 종류. 선언 순서가 화면 표시 순서다 (메달 지급 조건표, 2026-11-26 확정). */
public enum MedalCategory {

	/** 완주 누적: 퇴장 없이 예정 기간까지 참여한 챌린지당 1회. 팀 달성률과 무관. */
	COMPLETION,
	/** 개인 인증 누적: 본인이 제출해 최종 승인된 인증 1건당 1회(APPROVED, AUTO_APPROVED). 여러 챌린지 합산. */
	CERTIFICATION,
	/** 5인 이상 챌린지 완주: 종료 시점에 남은 참여자(방장 포함)가 5명 이상으로 정상 종료된 챌린지를 본인도 완주하면 1회. */
	GROUP_COMPLETION,
	/** 방장 누적: 정상 종료된 챌린지의 종료 시점 방장이면 1회(이어받은 방장 포함). 시작 뒤 폐지·조기 종료는 제외. */
	HOST,
	/** 100% 완주 누적: 그 챌린지에서 본인 인증률 100%로 정상 완주하면 1회. */
	PERFECT_COMPLETION
}
