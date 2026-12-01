package com.morak.feature.medal.application.port.out;

/** 메달 아이콘 파일 경로를 화면에서 바로 쓸 수 있는 URL로 바꾼다. */
public interface MedalIconUrls {

	/** 경로가 없거나 저장소 설정이 비어 있으면 null. 화면은 기본 이미지를 보여 준다. */
	String urlOf(String iconKey);
}
