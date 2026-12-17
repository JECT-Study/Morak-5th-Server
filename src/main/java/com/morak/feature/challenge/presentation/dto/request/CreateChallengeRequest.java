package com.morak.feature.challenge.presentation.dto.request;

import com.morak.common.exception.BusinessException;
import com.morak.feature.challenge.application.dto.command.CreateChallengeCommand;
import com.morak.feature.challenge.domain.enums.ChallengeCategory;
import com.morak.feature.challenge.domain.enums.ChallengeVisibility;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateChallengeRequest(
		@NotBlank @Size(max = 12) String title,
		@NotNull ChallengeVisibility visibility,
		@NotNull ChallengeCategory category,
		@NotBlank String description,
		String purpose,
		@NotBlank String commonMission,
		@NotBlank String verificationRules,
		@NotNull LocalDate startDate,
		@NotNull LocalDate endDate,
		@NotNull @Schema(type = "integer") BigDecimal capacity,
		@Schema(type = "integer", description = "미설정은 0P. 공개 챌린지는 1,000~5,000P를 500P 단위로 설정할 수 있습니다.",
				example = "1500") BigDecimal pointAmount,
		String expectations,
		// TODO(D-61): 직접 업로드 필드 이름은 제안값이다.
		@Schema(description = "POST /challenges/cover-image/upload-url로 올린 대표 사진의 imageKey. 없으면 대표 사진 없이 개설합니다. "
				+ "multipart 개설에서는 쓰지 않습니다.") String coverImageKey) {

	/** 생략된 참여 포인트는 0으로 처리하며 소수 값을 반올림하지 않는다. */
	public CreateChallengeCommand toCommand() {
		return new CreateChallengeCommand(title, visibility, category, description, purpose, commonMission, verificationRules,
				startDate, endDate, exactInteger(capacity, ChallengeErrorCode.INVALID_CAPACITY),
				pointAmount == null ? 0 : exactInteger(pointAmount, ChallengeErrorCode.INVALID_POINT_AMOUNT), expectations);
	}

	/** 소수 또는 int 범위를 넘는 값은 해당 필드의 요청 오류로 변환한다. */
	private static int exactInteger(BigDecimal number, ChallengeErrorCode errorCode) {
		try {
			return number.intValueExact();
		} catch (ArithmeticException exception) {
			throw new BusinessException(errorCode);
		}
	}
}
