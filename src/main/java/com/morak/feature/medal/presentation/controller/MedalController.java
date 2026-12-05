package com.morak.feature.medal.presentation.controller;

import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.medal.application.service.ReadMedalCatalogService;
import com.morak.feature.medal.application.service.ReadMyMedalDetailsService;
import com.morak.feature.medal.application.service.ReadUserMedalsService;
import com.morak.feature.medal.presentation.dto.response.MedalCatalogResponse;
import com.morak.feature.medal.presentation.dto.response.MyMedalDetailsResponse;
import com.morak.feature.medal.presentation.dto.response.UserMedalsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "메달", description = "메달 API")
public class MedalController {

	private final ReadMedalCatalogService catalogService;
	private final ReadUserMedalsService userMedalsService;
	private final ReadMyMedalDetailsService myMedalDetailsService;

	public MedalController(ReadMedalCatalogService catalogService, ReadUserMedalsService userMedalsService,
			ReadMyMedalDetailsService myMedalDetailsService) {
		this.catalogService = catalogService;
		this.userMedalsService = userMedalsService;
		this.myMedalDetailsService = myMedalDetailsService;
	}

	// TODO(D-53): 전체 목록 조회용. 내가 받았는지까지 필요하면 GET /users/me/medals를 쓴다.
	@GetMapping("/medals")
	@Operation(summary = "전체 메달 조회",
			description = "어떤 메달이 있는지 종류별로 반환합니다. 종류는 화면 표시 순서, 메달은 레벨 오름차순입니다. "
					+ "사용자가 받았는지는 포함하지 않습니다.")
	public ResponseEntity<ApiResponse<MedalCatalogResponse>> getMedals() {
		return ResponseEntity.ok(ApiResponse.success(MedalCatalogResponse.from(catalogService.read())));
	}

	// TODO(D-53): 내 프로필·타인 프로필 공용. 내 프로필은 내 userId로 부른다.
	@GetMapping("/users/{userId}/medals")
	@Operation(summary = "프로필 메달 조회",
			description = "사용자가 받은 메달을 종류마다 가장 높은 레벨 하나씩, 받은 순서로 반환합니다. 내 프로필도 내 userId로 호출합니다. "
					+ "없거나 탈퇴했거나 온보딩 전인 사용자는 404입니다.")
	public ResponseEntity<ApiResponse<UserMedalsResponse>> getUserMedals(@PathVariable long userId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(UserMedalsResponse.from(userMedalsService.read(userId))));
	}

	// TODO(D-53): 메달 상세 화면용. 응답 필드명은 프론트와 확정 전 제안값이다.
	@GetMapping("/users/me/medals")
	@Operation(summary = "내 메달 상세",
			description = "전체 메달 25개를 종류(화면 표시 순서)·레벨 오름차순으로, 내가 받았는지(earned)와 받은 시각과 함께 반환합니다. "
					+ "받지 못한 메달은 화면에서 잠금으로 가립니다.")
	public ResponseEntity<ApiResponse<MyMedalDetailsResponse>> getMyMedalDetails(
			@AuthenticationPrincipal LoginUser loginUser) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(
				MyMedalDetailsResponse.from(myMedalDetailsService.read(loginUser.userId().value()))));
	}
}
