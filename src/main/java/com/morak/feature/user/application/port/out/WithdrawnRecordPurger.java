package com.morak.feature.user.application.port.out;

/** 보관 기간이 끝난 탈퇴 사용자의 기록 삭제. 각 도메인이 자기 데이터를 지우는 구현을 둔다. */
public interface WithdrawnRecordPurger {

	/** DB 밖의 파일을 지운다. 트랜잭션 밖에서 부르며, 실패하면 예외를 던져 DB 삭제를 미룬다. */
	default void deleteFiles(long userId) {
	}

	/** DB 기록을 지운다. 모든 도메인이 한 트랜잭션에 묶인다. */
	void deleteRecords(long userId);
}
