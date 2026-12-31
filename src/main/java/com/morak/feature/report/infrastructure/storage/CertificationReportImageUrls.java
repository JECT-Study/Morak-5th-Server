package com.morak.feature.report.infrastructure.storage;

import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.report.application.port.out.ReportImageUrls;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 인증 모듈의 사진 서명을 그대로 쓴다. */
@Component
class CertificationReportImageUrls implements ReportImageUrls {

	private final CertificationImageUrls urls;

	CertificationReportImageUrls(CertificationImageUrls urls) {
		this.urls = urls;
	}

	@Override
	public Optional<String> resolve(String imageKey) {
		return urls.resolve(List.of(imageKey)).stream().findFirst();
	}
}
