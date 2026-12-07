package com.morak.feature.wood.presentation.controller;

import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.wood.application.service.WoodService;
import com.morak.feature.wood.presentation.dto.response.WoodBalanceResponse;
import com.morak.feature.wood.presentation.dto.response.WoodLedgerResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 장작 잔액·거래 내역 조회(위키 §4.6 장작: 1차 MVP는 적립·잔액 조회까지). 경로와 응답 모양은 사용자 결정(2026-12-07)이고, 내역은
 * 포인트 원장 조회({@code GET /points/me})와 같다.
 */
@RestController
@Tag(name = "장작", description = "장작 잔액·거래 내역 API")
public class WoodController {

	private final WoodService woodService;

	public WoodController(WoodService woodService) {
		this.woodService = woodService;
	}

	@GetMapping("/woods/me/balance")
	@Operation(summary = "내 장작 잔액 조회", description = "현재 장작 잔액을 반환합니다. 적립받은 적이 없으면 0입니다.")
	public ResponseEntity<ApiResponse<WoodBalanceResponse>> getMyBalance(@AuthenticationPrincipal LoginUser loginUser) {
		return ResponseEntity.ok(ApiResponse.success(
				new WoodBalanceResponse(woodService.getBalance(loginUser.userId().value()))));
	}

	@GetMapping("/woods/me/transactions")
	@Operation(summary = "내 장작 내역 조회",
			description = "현재 잔액과 거래 내역을 최신순으로 반환합니다. 다음 페이지는 응답의 nextCursor를 before로 넘겨 조회합니다. "
					+ "잔액과 내역은 같은 시점 기준입니다.")
	public ResponseEntity<ApiResponse<WoodLedgerResponse>> getMyLedger(
			@AuthenticationPrincipal LoginUser loginUser,
			@Parameter(description = "이 id보다 오래된 거래") @RequestParam(required = false) Long before,
			@Parameter(description = "조회 개수 (기본 20, 최대 100)") @RequestParam(required = false) Integer limit) {
		return ResponseEntity.ok(ApiResponse.success(
				WoodLedgerResponse.from(woodService.getLedger(loginUser.userId().value(), before, limit))));
	}
}
