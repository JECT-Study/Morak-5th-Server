package com.morak.feature.medal.presentation.dto.response;

import com.morak.feature.medal.application.query.MedalQuery.MedalInfo;
import com.morak.feature.medal.domain.entity.MedalCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record UserMedalsResponse(
		@Schema(description = "받은 메달 (종류별 가장 높은 레벨 하나씩, 받은 순서). 없으면 빈 배열")
		List<EarnedMedalResponse> medals) {

	public static UserMedalsResponse from(List<MedalInfo> medals) {
		return new UserMedalsResponse(medals.stream().map(EarnedMedalResponse::from).toList());
	}

	public record EarnedMedalResponse(
			@Schema(description = "메달 코드", example = "COMPLETION_2")
			String code,
			@Schema(description = "COMPLETION: 완주 누적, CERTIFICATION: 개인 인증 누적, "
					+ "GROUP_COMPLETION: 5인 이상 챌린지 완주, HOST: 방장 누적, PERFECT_COMPLETION: 100% 완주 누적")
			MedalCategory category,
			@Schema(description = "레벨 (1~5)", example = "2")
			int level,
			@Schema(description = "메달 이름", example = "완주의 불꽃")
			String name,
			@Schema(description = "아이콘 URL. 아직 등록되지 않았으면 null", nullable = true)
			String iconUrl) {

		static EarnedMedalResponse from(MedalInfo medal) {
			return new EarnedMedalResponse(medal.code(), MedalCategory.valueOf(medal.category()), medal.level(),
					medal.name(), medal.iconUrl());
		}
	}
}
