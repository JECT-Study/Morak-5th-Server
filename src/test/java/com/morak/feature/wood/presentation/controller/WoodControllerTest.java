package com.morak.feature.wood.presentation.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.morak.common.config.SecurityConfig;
import com.morak.common.exception.BusinessException;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.auth.application.service.AuthenticateUserService;
import com.morak.feature.auth.domain.vo.AuthUserId;
import com.morak.feature.auth.infrastructure.security.LoginUserJwtConverter;
import com.morak.feature.wood.application.dto.WoodLedgerResult;
import com.morak.feature.wood.application.service.WoodService;
import com.morak.feature.wood.domain.entity.WoodTransactionType;
import com.morak.feature.wood.domain.exception.WoodErrorCode;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(
		controllers = WoodController.class,
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class WoodControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private WoodService woodService;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded), null, List.of()));
	}

	@Test
	void returnsMyBalance() throws Exception {
		when(woodService.getBalance(1L)).thenReturn(1_750L);

		mvc.perform(get("/woods/me/balance").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.balance").value(1_750));
	}

	@Test
	void returnsMyLedgerLikeThePointLedger() throws Exception {
		when(woodService.getLedger(1L, 10L, 2)).thenReturn(new WoodLedgerResult(2_500, List.of(
				new WoodLedgerResult.Entry(9L, WoodTransactionType.SETTLE, "매일 아침 러닝", 1_750, 2_500,
						Instant.parse("2026-12-06T15:10:00Z")),
				new WoodLedgerResult.Entry(8L, WoodTransactionType.SETTLE, "주 3회 독서", 750, 750,
						Instant.parse("2026-12-01T15:10:00Z"))), 8L));

		mvc.perform(get("/woods/me/transactions").param("before", "10").param("limit", "2").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.balance").value(2_500))
				.andExpect(jsonPath("$.data.nextCursor").value(8))
				.andExpect(jsonPath("$.data.transactions[0].id").value(9))
				.andExpect(jsonPath("$.data.transactions[0].type").value("SETTLE"))
				.andExpect(jsonPath("$.data.transactions[0].challengeTitle").value("매일 아침 러닝"))
				.andExpect(jsonPath("$.data.transactions[0].amount").value(1_750))
				.andExpect(jsonPath("$.data.transactions[0].balanceAfter").value(2_500))
				.andExpect(jsonPath("$.data.transactions[0].createdAt").value("2026-12-06T15:10:00Z"))
				.andExpect(jsonPath("$.data.transactions[0].reason").doesNotExist())
				.andExpect(jsonPath("$.data.transactions[1].id").value(8));
	}

	@Test
	void emptyLedgerHasNoNextCursor() throws Exception {
		when(woodService.getLedger(1L, null, null)).thenReturn(WoodLedgerResult.empty());

		mvc.perform(get("/woods/me/transactions").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.balance").value(0))
				.andExpect(jsonPath("$.data.transactions").isEmpty())
				.andExpect(jsonPath("$.data.nextCursor").isEmpty());
	}

	@Test
	void invalidCursorIsBadRequest() throws Exception {
		when(woodService.getLedger(1L, 0L, null))
				.thenThrow(new BusinessException(WoodErrorCode.INVALID_CURSOR, "userId=1 before=0"));

		mvc.perform(get("/woods/me/transactions").param("before", "0").with(loggedIn(true)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("WOOD_005"));
	}

	@Test
	void callerMustBeLoggedInAndOnboarded() throws Exception {
		mvc.perform(get("/woods/me/balance")).andExpect(status().isUnauthorized());
		mvc.perform(get("/woods/me/balance").with(loggedIn(false))).andExpect(status().isForbidden());
		mvc.perform(get("/woods/me/transactions")).andExpect(status().isUnauthorized());
		mvc.perform(get("/woods/me/transactions").with(loggedIn(false))).andExpect(status().isForbidden());
	}
}
