package com.morak.feature.participation.application.port.out;

/** 프로필에 보여 줄 입은 옷(위키 §4.11). 캠핑장 물건은 프로필에 보내지 않는다. */
public interface EquippedOutfitReader {

	/** 입고 있는 옷의 상품 code. 없으면 null. */
	String outfitImageUrlOf(long userId);
}
