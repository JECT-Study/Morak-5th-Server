package com.morak.feature.medal.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.medal.application.port.out.MedalOwners;
import com.morak.feature.medal.application.query.MedalQuery;
import com.morak.feature.medal.application.query.MedalQuery.MedalInfo;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 프로필의 획득 메달. 내 프로필과 타인 프로필이 같은 API로, 종류별 최고 레벨 하나씩을 받은 순서로 보여 준다(위키 §4.1).
 * 없거나 탈퇴했거나 온보딩 전인 사용자는 타인 프로필(D-32 ③)과 같이 404다.
 */
@Service
public class ReadUserMedalsService {

	private final MedalQuery medals;
	private final MedalOwners owners;

	public ReadUserMedalsService(MedalQuery medals, MedalOwners owners) {
		this.medals = medals;
		this.owners = owners;
	}

	@Transactional(readOnly = true)
	public List<MedalInfo> read(long userId) {
		if (!owners.isProfileVisible(userId)) {
			throw new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND, "userId=" + userId);
		}
		return medals.findEarnedByUserIds(Set.of(userId)).getOrDefault(userId, List.of());
	}
}
