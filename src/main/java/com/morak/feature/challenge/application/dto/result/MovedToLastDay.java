package com.morak.feature.challenge.application.dto.result;

import java.time.LocalDate;

public record MovedToLastDay(long challengeId, String status, LocalDate startDate, LocalDate endDate) {}
