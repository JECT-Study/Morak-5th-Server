package com.morak.feature.medal.application.query;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 다른 모듈(참가 등)에 공개하는 메달 조회 API. */
public interface MedalQuery {

	/**
	 * userId -> 획득한 메달(획득 순). 종류마다 가장 높은 레벨 하나만 담는다 (예: 완주 Lv.1·Lv.2를 받았으면 COMPLETION_2만).
	 * 메달이 없는 사용자는 결과에 없다. iconUrl은 아이콘이 등록되지 않았으면 null이다.
	 */
	Map<Long, List<MedalInfo>> findEarnedByUserIds(Collection<Long> userIds);

	/** category는 MedalCategory 이름(예: COMPLETION), level은 1~5. */
	record MedalInfo(String code, String category, int level, String name, String iconUrl) {}
}
