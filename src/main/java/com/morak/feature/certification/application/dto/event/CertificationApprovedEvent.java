package com.morak.feature.certification.application.dto.event;

import java.time.Instant;
import java.util.List;

/**
 * 인증이 승인(방장·부방장 승인, 정오 자동 승인, 운영진 승인)됐다. 승인한 트랜잭션이 커밋된 뒤 메달 모듈이 제출자에게 개인 인증 메달을
 * 준다(위키 §4.1, D-50). 롤백되면 이벤트가 사라진다.
 *
 * @param participationIds 승인된 인증의 제출자(참가 ID). 중복이 없다
 */
public record CertificationApprovedEvent(long challengeId, List<Long> participationIds, Instant approvedAt) {}
