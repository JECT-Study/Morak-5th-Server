package com.morak.feature.certification.application.dto.event;

import java.time.Instant;
import java.util.List;

/**
 * 챌린지 결과가 확정됐다(위키 §4.5). 확정한 트랜잭션이 커밋된 뒤 메달 모듈이 완주자에게 완주·5인 이상 완주·방장·100% 완주 메달을
 * 준다(위키 §4.1, D-50). 롤백되면 이벤트가 사라진다. 포인트 챌린지 정산(결과 확정)도 같은 이벤트를 발행한다.
 *
 * @param completedParticipationIds 이번 확정으로 COMPLETED가 된 참가. 조기 종료된 챌린지면 비어 있다
 */
public record ChallengeFinalizedEvent(long challengeId, List<Long> completedParticipationIds, Instant finalizedAt) {}
