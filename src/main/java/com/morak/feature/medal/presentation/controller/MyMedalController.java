package com.morak.feature.medal.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.medal.application.dto.result.MyMedalsView;
import com.morak.feature.medal.application.service.ReadMyMedalsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 획득 메달 상세. */
@RestController
@RequestMapping("/users/me/medals")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MyMedalController {

	private final ReadMyMedalsService service;

	public MyMedalController(ReadMyMedalsService service) {
		this.service = service;
	}

	// TODO(D-51): 응답 필드명과 메달 이름·설명은 프론트와 확정 전 제안값이다.
	@GetMapping
	@Operation(summary = "내 메달(획득 메달 상세)",
			description = "메달 7종 전부를 완주 횟수 순으로 돌려줍니다. 받지 못한 메달은 earned=false이고 화면에서 잠금으로 가립니다. "
					+ "획득 조건은 requiredCompletedCount(누적 완주 횟수)입니다. 이미지는 프론트가 code로 맞춥니다.")
	public ResponseEntity<ApiResponse<MyMedalsView>> read(@AuthenticationPrincipal LoginUser user) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(service.read(user.userId().value())));
	}
}
