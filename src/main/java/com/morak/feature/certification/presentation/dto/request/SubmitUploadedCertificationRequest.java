package com.morak.feature.certification.presentation.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record SubmitUploadedCertificationRequest(
		@NotNull @Schema(description = "인증하려는 날짜(KST). 인증하기를 누른 날짜", example = "2026-12-03") LocalDate certDate,
		@NotBlank @Schema(description = "upload-url이 내준 imageKey") String imageKey,
		@Schema(description = "인증 글(선택, 500자 이하)", example = "오늘도 일찍 일어났어요") String content) {}
