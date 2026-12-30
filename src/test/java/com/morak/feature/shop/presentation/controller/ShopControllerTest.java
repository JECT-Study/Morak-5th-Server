package com.morak.feature.shop.presentation.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.morak.common.config.SecurityConfig;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.auth.application.service.AuthenticateUserService;
import com.morak.feature.auth.domain.vo.AuthUserId;
import com.morak.feature.auth.infrastructure.security.LoginUserJwtConverter;
import com.morak.feature.shop.application.dto.PurchaseResult;
import com.morak.feature.shop.application.service.ShopService;
import com.morak.feature.shop.domain.entity.ShopSlot;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(
		controllers = ShopController.class,
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class ShopControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private ShopService shopService;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded), null, List.of()));
	}

	@Test
	void purchaseReturnsTheNewState() throws Exception {
		when(shopService.purchase(1L, "LANTERN", 150, "r1")).thenReturn(
				new PurchaseResult(600, List.of("LANTERN"), Map.of(ShopSlot.LANTERN, "LANTERN")));

		mvc.perform(post("/shop/purchases").with(loggedIn(true)).contentType(MediaType.APPLICATION_JSON)
						.content("{\"itemCode\":\"LANTERN\",\"price\":150,\"requestId\":\"r1\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.woodBalance").value(600))
				.andExpect(jsonPath("$.data.ownedItemCodes[0]").value("LANTERN"))
				.andExpect(jsonPath("$.data.equipped.LANTERN").value("LANTERN"));
	}

	@Test
	void missingValuesAreBadRequest() throws Exception {
		mvc.perform(post("/shop/purchases").with(loggedIn(true)).contentType(MediaType.APPLICATION_JSON)
						.content("{\"itemCode\":\"LANTERN\"}"))
				.andExpect(status().isBadRequest());
		mvc.perform(put("/shop/equips").with(loggedIn(true)).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void callerMustBeLoggedInAndOnboarded() throws Exception {
		mvc.perform(get("/shop")).andExpect(status().isUnauthorized());
		mvc.perform(get("/shop").with(loggedIn(false))).andExpect(status().isForbidden());
	}
}
