package com.morak.feature.report.application.port.out;

import java.util.Optional;

/** 저장해 둔 인증 사진 키를 열람 주소로 바꾼다. 저장소가 없거나 서명에 실패하면 empty다. */
public interface ReportImageUrls {

	Optional<String> resolve(String imageKey);
}
