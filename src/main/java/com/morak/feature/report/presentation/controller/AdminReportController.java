package com.morak.feature.report.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.report.application.dto.result.ReportView.Detail;
import com.morak.feature.report.application.dto.result.ReportView.Page;
import com.morak.feature.report.application.service.ReadReportService;
import com.morak.feature.report.domain.vo.ReportTargetType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 운영진 신고 확인(위키 §4.12). {@code /admin/**}은 SecurityConfig에서 ADMIN만 허용한다. */
@RestController
@Tag(name = "운영진 신고", description = "운영진 전용 신고 목록·상세 API")
@RequestMapping("/admin/reports")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AdminReportController {

	private final ReadReportService service;

	public AdminReportController(ReadReportService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "신고 목록",
			description = "최신 순 최대 100건입니다. totalCount는 조건에 맞는 전체 건수이고, 다음 묶음은 마지막 reportId를 before로 보냅니다.")
	public ResponseEntity<ApiResponse<Page>> list(
			@Parameter(description = "CERTIFICATION / CHAT_MESSAGE / PROFILE. 없으면 전체")
					@RequestParam(required = false) ReportTargetType targetType,
			@Parameter(description = "이 reportId보다 오래된 신고만") @RequestParam(required = false) Long before) {
		return noStore(service.list(targetType, before));
	}

	@GetMapping("/{reportId}")
	@Operation(summary = "신고 상세", description = "대상 정보는 신고 시점의 것입니다. 없으면 404(REPORT_NOT_FOUND)입니다.")
	public ResponseEntity<ApiResponse<Detail>> detail(@PathVariable long reportId) {
		return noStore(service.detail(reportId));
	}

	private static <T> ResponseEntity<ApiResponse<T>> noStore(T data) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(data));
	}
}
