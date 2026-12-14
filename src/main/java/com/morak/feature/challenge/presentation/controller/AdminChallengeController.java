package com.morak.feature.challenge.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.challenge.application.dto.result.AdminChallengeItem;
import com.morak.feature.challenge.application.dto.result.MovedToLastDay;
import com.morak.feature.challenge.application.service.AdminChallengeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 운영진 챌린지 관리(D-60). {@code /admin/**}은 SecurityConfig에서 ADMIN만 허용한다. */
@RestController
@Tag(name = "운영진 챌린지 관리", description = "운영진 전용 챌린지 목록·마지막 날 되돌리기 API")
@RequestMapping("/admin/challenges")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class AdminChallengeController {

	private final AdminChallengeService service;

	public AdminChallengeController(AdminChallengeService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "진행 중 챌린지 목록",
			description = "진행 중(IN_PROGRESS)이거나 결과 확정 대기(FINALIZING)인 챌린지를 최근 개설 순으로 돌려줍니다. movable은 마지막 날로 "
					+ "되돌릴 수 있는지, missedDays는 되돌리면 새로 의무일이 되는 지난 날짜 수입니다.")
	public ResponseEntity<ApiResponse<List<AdminChallengeItem>>> list() {
		return noStore(service.list());
	}

	@PostMapping("/{challengeId}/last-day")
	@Operation(summary = "마지막 날로 되돌리기",
			description = "종료일을 오늘(KST)로 바꾸고 진행 중으로 둡니다. 시작일은 그대로입니다. 종료(ENDED)했거나 조기 종료한 챌린지 등은 "
					+ "409(CHALLENGE_NOT_MOVABLE_TO_LAST_DAY)입니다.")
	public ResponseEntity<ApiResponse<MovedToLastDay>> moveToLastDay(
			@AuthenticationPrincipal LoginUser user, @PathVariable long challengeId) {
		return noStore(service.moveToLastDay(user.userId().value(), challengeId));
	}

	private static <T> ResponseEntity<ApiResponse<T>> noStore(T data) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(data));
	}
}
