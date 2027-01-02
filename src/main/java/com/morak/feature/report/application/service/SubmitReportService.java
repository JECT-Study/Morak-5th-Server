package com.morak.feature.report.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.report.application.port.out.ReportStore;
import com.morak.feature.report.application.port.out.ReportStore.NewReport;
import com.morak.feature.report.application.port.out.ReportTargetReader;
import com.morak.feature.report.application.port.out.ReportTargetReader.Target;
import com.morak.feature.report.domain.exception.ReportErrorCode;
import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * 신고 접수. 접수만 하고 자동 차단·인증 실패·퇴장·포인트 차감은 하지 않는다(운영진 검토는 별도).
 *
 * <p>같은 requestId의 재요청은 새로 저장하지 않고 처음 접수한 ID를 돌려준다.
 * 같은 대상을 다시 신고하는 것은 정책이 정해지지 않아 막지 않는다(위키 O-26).
 */
@Service
public class SubmitReportService {

	public static final int MAX_DETAIL_LENGTH = 300;

	private final ReportStore store;
	private final ReportTargetReader targets;
	private final Clock clock;

	public SubmitReportService(ReportStore store, ReportTargetReader targets, Clock clock) {
		this.store = store;
		this.targets = targets;
		this.clock = clock;
	}

	public long submit(long reporterUserId, UUID requestId, ReportTargetType type, Long targetId, ReportReason reason,
			String detail) {
		if (requestId == null || type == null || targetId == null || reason == null) {
			throw new BusinessException(CommonErrorCode.INVALID_REQUEST);
		}
		if (detail != null && detail.length() > MAX_DETAIL_LENGTH) {
			throw new BusinessException(ReportErrorCode.DETAIL_TOO_LONG);
		}
		Optional<Long> submitted = store.findId(reporterUserId, requestId);
		if (submitted.isPresent()) {
			return submitted.get();
		}
		Target target = find(reporterUserId, type, targetId)
				.orElseThrow(() -> new BusinessException(ReportErrorCode.TARGET_NOT_FOUND,
						"type=" + type + ", targetId=" + targetId));
		if (target.userId() == reporterUserId) {
			throw new BusinessException(ReportErrorCode.SELF_REPORT);
		}
		return store.save(new NewReport(reporterUserId, requestId, type, targetId, reason,
				detail == null || detail.isBlank() ? null : detail, target, Instant.now(clock)));
	}

	private Optional<Target> find(long viewerUserId, ReportTargetType type, long targetId) {
		return switch (type) {
			case CERTIFICATION -> targets.certification(viewerUserId, targetId);
			case CHAT_MESSAGE -> targets.chatMessage(viewerUserId, targetId);
			case PROFILE -> targets.profile(targetId);
		};
	}
}
