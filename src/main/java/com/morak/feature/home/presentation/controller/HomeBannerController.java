package com.morak.feature.home.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.home.application.dto.HomeBanner;
import com.morak.feature.home.application.service.ReadHomeBannerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users/me")
@Tag(name = "홈", description = "홈 화면 API")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class HomeBannerController {

	private final ReadHomeBannerService service;

	public HomeBannerController(ReadHomeBannerService service) {
		this.service = service;
	}

	@GetMapping("/home-banner")
	@Operation(summary = "홈 알림 칸",
			description = "지금 가장 중요한 것 하나를 돌려줍니다. 해당하는 것이 없으면 type=BROWSE입니다. notificationId가 있으면 눌렀을 때"
					+ " PATCH /notifications/{notificationId}/read로 읽음 처리해야 다음부터 보이지 않습니다.")
	public ResponseEntity<ApiResponse<HomeBanner>> read(@AuthenticationPrincipal LoginUser user) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(service.read(user.userId().value())));
	}
}
