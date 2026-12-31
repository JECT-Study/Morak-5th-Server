package com.morak.feature.report.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.feature.report.application.dto.result.ReportView.Detail;
import com.morak.feature.report.application.dto.result.ReportView.Page;
import com.morak.feature.report.application.port.out.ReportImageUrls;
import com.morak.feature.report.application.port.out.ReportStore;
import com.morak.feature.report.application.port.out.ReportStore.Stored;
import com.morak.feature.report.application.port.out.ReportTargetReader.Target;
import com.morak.feature.report.domain.exception.ReportErrorCode;
import com.morak.feature.report.domain.vo.ReportTargetType;
import org.springframework.stereotype.Service;

/** 운영진 신고 목록·상세(위키 §4.12). 처리 상태·제재는 정책이 정해지지 않아 조회만 한다(O-26). */
@Service
public class ReadReportService {

	private final ReportStore store;
	private final ReportImageUrls imageUrls;

	public ReadReportService(ReportStore store, ReportImageUrls imageUrls) {
		this.store = store;
		this.imageUrls = imageUrls;
	}

	public Page list(ReportTargetType type, Long beforeId) {
		return new Page(store.find(type, beforeId, Page.LIMIT), store.count(type));
	}

	public Detail detail(long reportId) {
		Stored report = store.findById(reportId)
				.orElseThrow(() -> new BusinessException(ReportErrorCode.NOT_FOUND, "reportId=" + reportId));
		Target target = report.target();
		// 프로필 사진은 저장해 둔 값이 이미 주소다.
		String imageUrl = target.imageRef() == null || report.targetType() == ReportTargetType.PROFILE
				? target.imageRef()
				: imageUrls.resolve(target.imageRef()).orElse(null);
		return new Detail(report.reportId(), report.targetType(), report.targetId(), report.reason(), report.detail(),
				report.reporterUserId(), report.reporterNickname(), target.userId(), target.nickname(),
				target.challengeId(), target.challengeTitle(), target.content(), imageUrl, target.targetAt(),
				target.certDate(), target.certificationId(), report.createdAt());
	}
}
