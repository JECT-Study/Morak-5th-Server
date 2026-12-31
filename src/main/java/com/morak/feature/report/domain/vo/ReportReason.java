package com.morak.feature.report.domain.vo;

/** 신고 사유(화면정의서의 5개). TODO(D-72): 사유명은 초안이라 PM 확인 전 제안값이다. */
public enum ReportReason {
	/** 욕설·괴롭힘 */
	ABUSE,
	/** 음란·폭력적인 내용 */
	OBSCENE_VIOLENT,
	/** 광고·스팸 */
	SPAM,
	/** 개인정보 침해 */
	PRIVACY,
	/** 기타 */
	ETC
}
