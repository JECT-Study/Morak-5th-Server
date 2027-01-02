package com.morak.feature.report.presentation.dto.request;

import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record SubmitReportRequest(
		@Schema(description = "신고창을 열 때 만든 UUID. 재시도에는 같은 값을 보내면 한 번만 접수됩니다") UUID requestId,
		@Schema(description = "CERTIFICATION / CHAT_MESSAGE / PROFILE") ReportTargetType targetType,
		@Schema(description = "certificationId / 채팅 메시지 id / userId") Long targetId,
		@Schema(description = "ABUSE(욕설·괴롭힘) / OBSCENE_VIOLENT(음란·폭력) / SPAM(광고·스팸) / PRIVACY(개인정보 침해) / ETC(기타)")
		ReportReason reason,
		@Schema(description = "추가 설명(선택, 최대 300자)", nullable = true) String detail) {}
