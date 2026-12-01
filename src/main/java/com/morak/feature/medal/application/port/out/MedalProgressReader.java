package com.morak.feature.medal.application.port.out;

import com.morak.feature.medal.domain.entity.MedalCategory;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** 메달 누적 횟수(위키 §4.1 집계 기준)를 참가·인증 모듈에서 읽는다. 승인·결과 확정이 커밋된 뒤에 읽으므로 그 변경이 들어간다. */
public interface MedalProgressReader {

	/** userId -> 요청한 종류별 누적 횟수. 0회인 종류와 기록이 없는 사용자는 빠질 수 있다. */
	Map<Long, Map<MedalCategory, Integer>> count(Collection<Long> userIds, Set<MedalCategory> categories);
}
