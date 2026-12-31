package com.morak.feature.report.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.report.application.service.SubmitReportService;
import com.morak.feature.report.presentation.dto.request.SubmitReportRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "신고", description = "인증 사진·채팅 메시지·프로필 신고 API")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class ReportController {

	private final SubmitReportService service;

	public ReportController(SubmitReportService service) {
		this.service = service;
	}

	@PostMapping("/reports")
	@Operation(summary = "신고 접수",
			description = "작성자·챌린지·시각은 서버가 대상에서 찾습니다. 없거나 볼 수 없는 대상은 404(REPORT_TARGET_NOT_FOUND), "
					+ "본인은 400(REPORT_SELF_REPORT)입니다.")
	public ApiResponse<Submitted> submit(
			@AuthenticationPrincipal LoginUser user, @RequestBody SubmitReportRequest request) {
		return ApiResponse.success(new Submitted(service.submit(user.userId().value(), request.requestId(),
				request.targetType(), request.targetId(), request.reason(), request.detail())));
	}

	public record Submitted(long reportId) {}
}
