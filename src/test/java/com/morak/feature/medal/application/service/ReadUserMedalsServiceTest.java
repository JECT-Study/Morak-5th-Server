package com.morak.feature.medal.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.medal.application.query.MedalQuery;
import com.morak.feature.medal.application.query.MedalQuery.MedalInfo;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReadUserMedalsServiceTest {

	private static final MedalInfo COMPLETION_2 = new MedalInfo("COMPLETION_2", "COMPLETION", 2, "완주의 불꽃", null);
	private static final MedalQuery QUERY = userIds -> Map.of(7L, List.of(COMPLETION_2));

	@Test
	void returnsHighestMedalsOfVisibleUser() {
		ReadUserMedalsService service = new ReadUserMedalsService(QUERY, userId -> true);

		assertEquals(List.of(COMPLETION_2), service.read(7L));
	}

	@Test
	void visibleUserWithoutMedalsGetsEmptyList() {
		ReadUserMedalsService service = new ReadUserMedalsService(QUERY, userId -> true);

		assertTrue(service.read(8L).isEmpty());
	}

	@Test
	void missingWithdrawnOrNotOnboardedUserIsNotFound() {
		Set<Long> visible = Set.of(7L);
		ReadUserMedalsService service = new ReadUserMedalsService(QUERY, visible::contains);

		BusinessException exception = assertThrows(BusinessException.class, () -> service.read(9L));
		assertEquals(CommonErrorCode.RESOURCE_NOT_FOUND, exception.getErrorCode());
	}
}
