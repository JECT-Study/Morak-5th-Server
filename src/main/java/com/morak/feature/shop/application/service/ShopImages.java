package com.morak.feature.shop.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 상품 그림은 Supabase 공개 버킷에 {@code {code}.webp}로 올려 둔다(D-68). 같은 이름으로 다시 올리면 배포 없이 바뀐다. */
@Component
public class ShopImages {

	private final String baseUrl;

	public ShopImages(@Value("${morak.shop.image-base-url}") String baseUrl) {
		this.baseUrl = baseUrl;
	}

	public String url(String itemCode) {
		return baseUrl + "/" + itemCode + ".webp";
	}
}
