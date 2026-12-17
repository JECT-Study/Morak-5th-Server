package com.morak.feature.user.presentation.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record UploadedImageRequest(@NotBlank @Schema(description = "upload-url이 내준 imageKey") String imageKey) {}
