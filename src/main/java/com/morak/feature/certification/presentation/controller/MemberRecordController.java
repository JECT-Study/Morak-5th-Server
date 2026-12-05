package com.morak.feature.certification.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.certification.application.dto.result.MemberRecord;
import com.morak.feature.certification.application.service.ReadMemberRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 팀원 기록 패널. TODO(D-51): 경로·응답 필드는 프론트와 확정 전 제안값이다. */
@RestController
@Tag(name = "챌린지 인증", description = "챌린지 인증 제출·피드·좋아요 API")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MemberRecordController {

	private final ReadMemberRecordService service;

	public MemberRecordController(ReadMemberRecordService service) {
		this.service = service;
	}

	@GetMapping("/challenges/{challengeId}/members/{userId}/record")
	@Operation(summary = "팀원 기록(채팅 팀원 기록 패널)",
			description = "이 챌린지 안에서 그 팀원의 개인 인증률, 인증 완료 수(승인 ÷ 판정이 끝난 의무 일수), 연속 인증 일수, 이번 주(월~일) "
					+ "인증 수, 최근 승인된 인증 사진 최대 5장을 돌려줍니다. 조회자와 대상 모두 그 챌린지의 참여 확정자여야 합니다. "
					+ "조회자가 아니면 403(CERTIFICATION_FEED_NOT_MEMBER), 챌린지나 대상 팀원이 없으면 404입니다.")
	public ResponseEntity<ApiResponse<MemberRecord>> read(@AuthenticationPrincipal LoginUser user,
			@PathVariable long challengeId, @PathVariable long userId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(service.read(user.userId().value(), challengeId, userId)));
	}
}
