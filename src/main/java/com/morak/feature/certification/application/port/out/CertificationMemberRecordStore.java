package com.morak.feature.certification.application.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** 팀원 기록 패널의 인증 기록 조회. */
public interface CertificationMemberRecordStore {

	/** 한 참가자의 인증 행(제출한 것과 미제출 FAILED 모두). 인증 날짜 내림차순. */
	List<Row> findByParticipation(long participationId);

	/**
	 * @param imageKey 사진이 없으면 null(미제출 FAILED)
	 * @param status certification.status
	 * @param submittedAt 미제출 FAILED는 null
	 */
	record Row(long certificationId, LocalDate certDate, String status, String imageKey, Instant submittedAt) {}
}
