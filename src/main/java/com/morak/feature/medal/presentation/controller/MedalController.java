package com.morak.feature.medal.presentation.controller;

import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.medal.application.service.ReadMedalCatalogService;
import com.morak.feature.medal.application.service.ReadMyMedalsService;
import com.morak.feature.medal.presentation.dto.response.MedalCatalogResponse;
import com.morak.feature.medal.presentation.dto.response.MyMedalsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "메달", description = "메달 API")
public class MedalController {

	private final ReadMedalCatalogService catalogService;
	private final ReadMyMedalsService myMedalsService;

	public MedalController(ReadMedalCatalogService catalogService, ReadMyMedalsService myMedalsService) {
		this.catalogService = catalogService;
		this.myMedalsService = myMedalsService;
	}

	// TODO(D-49): 전체 목록 조회용. 받았는지는 GET /medals/me로 따로 조회한다.
	@GetMapping("/medals")
	@Operation(summary = "전체 메달 조회",
			description = "어떤 메달이 있는지 종류별로 반환합니다. 종류는 화면 표시 순서, 메달은 레벨 오름차순입니다. "
					+ "사용자가 받았는지는 포함하지 않습니다.")
	public ResponseEntity<ApiResponse<MedalCatalogResponse>> getMedals() {
		return ResponseEntity.ok(ApiResponse.success(MedalCatalogResponse.from(catalogService.read())));
	}

	// TODO(D-49): 내 프로필용. 타인 프로필(GET /users/{userId})의 medals와 같은 기준이다.
	@GetMapping("/medals/me")
	@Operation(summary = "내 메달 조회",
			description = "내가 받은 메달을 종류마다 가장 높은 레벨 하나씩, 받은 순서로 반환합니다. "
					+ "타인 프로필의 메달과 같은 기준입니다.")
	public ResponseEntity<ApiResponse<MyMedalsResponse>> getMyMedals(@AuthenticationPrincipal LoginUser loginUser) {
		return ResponseEntity.ok(ApiResponse.success(
				MyMedalsResponse.from(myMedalsService.read(loginUser.userId().value()))));
	}
}
