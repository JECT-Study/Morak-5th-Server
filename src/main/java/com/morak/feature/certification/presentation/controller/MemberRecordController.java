package com.morak.feature.certification.presentation.controller;

import com.morak.common.config.OpenApiConfig;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.certification.application.dto.result.MemberRecord;
import com.morak.feature.certification.application.dto.result.MemberRecordSummary;
import com.morak.feature.certification.application.dto.result.MyCertificationRecord;
import com.morak.feature.certification.application.service.ReadMemberRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 팀원 기록 패널과 내 인증 기록. TODO(D-51, D-58): 경로·응답 필드는 프론트와 확정 전 제안값이다. */
@RestController
@Tag(name = "챌린지 인증", description = "챌린지 인증 제출·피드·좋아요 API")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MemberRecordController {

	private final ReadMemberRecordService service;

	public MemberRecordController(ReadMemberRecordService service) {
		this.service = service;
	}

	@GetMapping("/challenges/{challengeId}/members/records")
	@Operation(summary = "팀원 현황 목록",
			description = "이 챌린지 참여 확정자 전원(본인 포함)의 인증률, 인증 완료 수(승인 ÷ 판정이 끝난 의무 일수), 연속 인증 일수, 마지막 승인 "
					+ "인증 날짜를 합류 순서로 돌려줍니다. 조회자도 참여 확정자여야 하고, 아니면 403(CERTIFICATION_FEED_NOT_MEMBER), "
					+ "챌린지가 없으면 404입니다. 판정이 끝난 의무일이 없으면 certificationRate는 null, 승인된 인증이 없으면 "
					+ "lastCertifiedDate는 null입니다.")
	public ResponseEntity<ApiResponse<List<MemberRecordSummary>>> readAll(@AuthenticationPrincipal LoginUser user,
			@PathVariable long challengeId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(service.readAll(user.userId().value(), challengeId)));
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

	@GetMapping("/challenges/{challengeId}/certifications/me")
	@Operation(summary = "내 인증 기록",
			description = "이 챌린지의 내 인증을 시작일부터 오늘(끝난 챌린지는 마지막 의무일)까지 하루 1칸으로, 최신 날짜부터 돌려줍니다. 칸마다 상태·사진·제출 "
					+ "시각이 있고, 오늘 아직 제출하지 않았으면 NOT_SUBMITTED, 지난 미제출은 FAILED입니다. 내 인증률, 누적 실패 수(거절·미제출)와 "
					+ "퇴장 기준 실패 수도 함께 옵니다. 조회 권한은 피드와 같습니다. imageUrl은 300초 동안 유효한 서명 주소입니다.")
	public ResponseEntity<ApiResponse<MyCertificationRecord>> readMine(@AuthenticationPrincipal LoginUser user,
			@PathVariable long challengeId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(service.readMine(user.userId().value(), challengeId)));
	}
}
