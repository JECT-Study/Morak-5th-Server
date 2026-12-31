package com.morak.feature.report.application.port.out;

import com.morak.feature.report.application.port.out.ReportTargetReader.Target;
import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportStore {

	Optional<Long> findId(long reporterUserId, UUID requestId);

	/** 같은 (reporter, requestId)가 동시에 들어오면 한 건만 저장하고 그 ID를 돌려준다. */
	long save(NewReport report);

	/** 최신(id 내림차순) 순. beforeId보다 작은 id만 본다. type·beforeId는 null이면 조건 없음. */
	List<Summary> find(ReportTargetType type, Long beforeId, int limit);

	int count(ReportTargetType type);

	Optional<Stored> findById(long reportId);

	record NewReport(long reporterUserId, UUID requestId, ReportTargetType type, long targetId, ReportReason reason,
			String detail, Target target, Instant createdAt) {}

	record Summary(long reportId, ReportTargetType targetType, ReportReason reason, String reporterNickname,
			long targetUserId, String targetNickname, String challengeTitle, Instant createdAt) {}

	record Stored(long reportId, long reporterUserId, String reporterNickname, ReportTargetType targetType,
			long targetId, ReportReason reason, String detail, Target target, Instant createdAt) {}
}
