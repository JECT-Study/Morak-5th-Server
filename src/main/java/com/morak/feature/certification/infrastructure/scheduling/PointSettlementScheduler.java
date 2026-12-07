package com.morak.feature.certification.infrastructure.scheduling;

import com.morak.feature.certification.application.service.FinalizeChallengesService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 00:10 KST 포인트 챌린지 결과 확정·정산 보정(위키 §4.9 ⑧ "스케줄러가 놓친 건을 줍는 보정"). 운영진 검수 직후 정산(⑦)이
 * 실패했거나, 마지막 검수가 종료일이 지나기 전에 끝나 그때는 대상이 아니던 챌린지를 확정·정산한다. 00:00 일일 배치(미제출 FAILED 생성
 * 등) 뒤에 돈다. cron 값이 '-'면 실행하지 않는다.
 *
 * <p>TODO: 실행 시각 00:10은 위키에 없어 2026-12-05 결정값으로 둔 임시값이다.
 */
@Component
public class PointSettlementScheduler {

	private static final Logger log = LoggerFactory.getLogger(PointSettlementScheduler.class);

	private final FinalizeChallengesService finalizeChallenges;

	public PointSettlementScheduler(FinalizeChallengesService finalizeChallenges) {
		this.finalizeChallenges = finalizeChallenges;
	}

	@Scheduled(cron = "${morak.certification.point-settlement.cron:0 10 0 * * *}", zone = "Asia/Seoul")
	public void run() {
		try {
			finalizeChallenges.runPointChallenges();
		} catch (RuntimeException exception) {
			log.error("포인트 챌린지 결과 확정·정산 보정 실패", exception);
		}
	}
}
