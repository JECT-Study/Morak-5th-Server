package com.morak.feature.challenge.application.dto.result;

/** @param ended 결과 확정·정산까지 끝났는지. false면 정기 배치가 다시 시도한다 */
public record FinishedChallenge(long challengeId, boolean ended) {}
