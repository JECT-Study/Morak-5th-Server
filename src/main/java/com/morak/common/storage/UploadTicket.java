package com.morak.common.storage;

import io.swagger.v3.oas.annotations.media.Schema;

/** 직접 업로드 안내. 앱은 uploadUrl로 사진을 PUT한 뒤 imageKey를 저장 API에 보낸다(D-61). */
public record UploadTicket(
		@Schema(description = "저장 API에 보낼 객체 키") String imageKey,
		@Schema(description = "사진을 PUT할 서명 업로드 URL. Content-Type에 사진 형식(image/jpeg·png·webp)을 적는다. 2시간 유효")
				String uploadUrl) {}
