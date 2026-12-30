package com.morak.feature.shop.presentation.controller;

import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.shop.application.dto.PurchaseResult;
import com.morak.feature.shop.application.dto.ShopView;
import com.morak.feature.shop.application.service.ShopService;
import com.morak.feature.shop.domain.entity.ShopSlot;
import com.morak.feature.shop.presentation.dto.EquipRequest;
import com.morak.feature.shop.presentation.dto.PurchaseRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** TODO(D-67): 경로와 응답 모양은 PM 확인 전 제안이다. */
@RestController
@Tag(name = "장작 상점", description = "모락이 옷·캠핑장 상품 API")
@RequestMapping("/shop")
public class ShopController {

	private final ShopService service;

	public ShopController(ShopService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "상점 불러오기", description = "보유 장작, 모락이 단계, 상품, 보유, 꾸미기를 돌려줍니다.")
	public ResponseEntity<ApiResponse<ShopView>> read(@AuthenticationPrincipal LoginUser loginUser) {
		return ResponseEntity.ok(ApiResponse.success(service.read(loginUser.userId().value())));
	}

	@PostMapping("/purchases")
	@Operation(summary = "데려오기",
			description = "장작으로 상품을 사고 바로 꾸밉니다. 같은 requestId를 다시 보내면 장작을 쓰지 않고 지금 상태를 돌려줍니다.")
	public ResponseEntity<ApiResponse<PurchaseResult>> purchase(
			@AuthenticationPrincipal LoginUser loginUser, @Valid @RequestBody PurchaseRequest request) {
		return ResponseEntity.ok(ApiResponse.success(service.purchase(
				loginUser.userId().value(), request.itemCode(), request.price(), request.requestId())));
	}

	@PutMapping("/equips")
	@Operation(summary = "꾸미기·빼기", description = "산 상품을 자리에 놓습니다. itemCode가 null이면 뺍니다.")
	public ResponseEntity<ApiResponse<Map<ShopSlot, String>>> changeEquip(
			@AuthenticationPrincipal LoginUser loginUser, @Valid @RequestBody EquipRequest request) {
		return ResponseEntity.ok(ApiResponse.success(
				service.changeEquip(loginUser.userId().value(), request.slot(), request.itemCode())));
	}
}
