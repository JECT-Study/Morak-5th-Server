package com.morak.feature.medal.presentation.dto.response;

import com.morak.feature.medal.application.dto.MyMedalDetailsResult;
import com.morak.feature.medal.domain.entity.MedalCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

public record MyMedalDetailsResponse(
		@Schema(description = "받은 메달 수", example = "3")
		int earnedCount,
		@Schema(description = "전체 메달. 종류는 화면 표시 순서, 같은 종류는 레벨 오름차순")
		List<MedalResponse> medals) {

	public static MyMedalDetailsResponse from(MyMedalDetailsResult result) {
		return new MyMedalDetailsResponse(result.earnedCount(),
				result.medals().stream().map(MedalResponse::from).toList());
	}

	public record MedalResponse(
			@Schema(description = "메달 코드", example = "COMPLETION_2")
			String code,
			@Schema(description = "COMPLETION: 완주 누적, CERTIFICATION: 개인 인증 누적, "
					+ "GROUP_COMPLETION: 5인 이상 챌린지 완주, HOST: 방장 누적, PERFECT_COMPLETION: 100% 완주 누적")
			MedalCategory category,
			@Schema(description = "레벨 (1~5)", example = "2")
			int level,
			@Schema(description = "이 레벨을 받는 누적 횟수", example = "3")
			int threshold,
			@Schema(description = "메달 이름 (레벨과 관계없이 같다)", example = "완주의 불꽃")
			String name,
			@Schema(description = "획득 조건", example = "챌린지 3회 완주")
			String description,
			@Schema(description = "아이콘 URL. 아직 등록되지 않았으면 null", nullable = true)
			String iconUrl,
			@Schema(description = "받았으면 true. 아니면 화면에서 잠금으로 가린다")
			boolean earned,
			@Schema(description = "받은 시각(UTC). 받지 않았으면 null", nullable = true)
			Instant earnedAt) {

		static MedalResponse from(MyMedalDetailsResult.Item item) {
			return new MedalResponse(item.code(), item.category(), item.level(), item.threshold(), item.name(),
					item.description(), item.iconUrl(), item.earned(), item.earnedAt());
		}
	}
}
