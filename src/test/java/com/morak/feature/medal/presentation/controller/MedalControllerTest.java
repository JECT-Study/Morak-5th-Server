package com.morak.feature.medal.presentation.controller;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.morak.common.config.SecurityConfig;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.auth.application.service.AuthenticateUserService;
import com.morak.feature.auth.domain.vo.AuthUserId;
import com.morak.feature.auth.infrastructure.security.LoginUserJwtConverter;
import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.feature.medal.application.dto.MedalCatalogResult;
import com.morak.feature.medal.application.dto.MyMedalDetailsResult;
import com.morak.feature.medal.application.query.MedalQuery.MedalInfo;
import com.morak.feature.medal.application.service.ReadMedalCatalogService;
import com.morak.feature.medal.application.service.ReadMyMedalDetailsService;
import com.morak.feature.medal.application.service.ReadUserMedalsService;
import com.morak.feature.medal.domain.entity.MedalCategory;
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
		controllers = MedalController.class,
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class MedalControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private ReadMedalCatalogService service;

	@MockitoBean
	private ReadUserMedalsService userMedalsService;

	@MockitoBean
	private ReadMyMedalDetailsService myMedalDetailsService;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded), null, List.of()));
	}

	@Test
	void returnsMedalsGroupedByCategory() throws Exception {
		when(service.read()).thenReturn(new MedalCatalogResult(List.of(new MedalCatalogResult.Category(
				MedalCategory.COMPLETION, "완주의 불꽃", List.of(
						new MedalCatalogResult.Item("COMPLETION_1", 1, 1, "챌린지 1회 완주", null),
						new MedalCatalogResult.Item("COMPLETION_2", 2, 3, "챌린지 3회 완주",
								"https://abc.supabase.co/storage/v1/object/public/medals/completion-2.png"))))));

		mvc.perform(get("/medals").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.categories[0].category").value("COMPLETION"))
				.andExpect(jsonPath("$.data.categories[0].name").value("완주의 불꽃"))
				.andExpect(jsonPath("$.data.categories[0].medals[0].iconUrl").isEmpty())
				.andExpect(jsonPath("$.data.categories[0].medals[1].code").value("COMPLETION_2"))
				.andExpect(jsonPath("$.data.categories[0].medals[1].level").value(2))
				.andExpect(jsonPath("$.data.categories[0].medals[1].threshold").value(3))
				.andExpect(jsonPath("$.data.categories[0].medals[1].description").value("챌린지 3회 완주"));
	}

	@Test
	void returnsHighestMedalPerCategoryOfAnyUser() throws Exception {
		when(userMedalsService.read(7L)).thenReturn(List.of(
				new MedalInfo("HOST_1", "HOST", 1, "리더의 불꽃", null),
				new MedalInfo("COMPLETION_2", "COMPLETION", 2, "완주의 불꽃",
						"https://abc.supabase.co/storage/v1/object/public/medals/completion-2.png")));

		mvc.perform(get("/users/7/medals").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.medals.length()").value(2))
				.andExpect(jsonPath("$.data.medals[0].code").value("HOST_1"))
				.andExpect(jsonPath("$.data.medals[0].iconUrl").isEmpty())
				.andExpect(jsonPath("$.data.medals[1].category").value("COMPLETION"))
				.andExpect(jsonPath("$.data.medals[1].level").value(2))
				.andExpect(jsonPath("$.data.medals[1].name").value("완주의 불꽃"));
	}

	@Test
	void noMedalsIsEmptyList() throws Exception {
		when(userMedalsService.read(1L)).thenReturn(List.of());

		mvc.perform(get("/users/1/medals").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.medals").isEmpty());
	}

	@Test
	void callerMustBeLoggedInAndOnboarded() throws Exception {
		mvc.perform(get("/medals")).andExpect(status().isUnauthorized());
		mvc.perform(get("/medals").with(loggedIn(false))).andExpect(status().isForbidden());
		mvc.perform(get("/users/7/medals")).andExpect(status().isUnauthorized());
		mvc.perform(get("/users/7/medals").with(loggedIn(false))).andExpect(status().isForbidden());
		mvc.perform(get("/users/me/medals")).andExpect(status().isUnauthorized());
		mvc.perform(get("/users/me/medals").with(loggedIn(false))).andExpect(status().isForbidden());
	}

	@Test
	void hiddenUserMedalsAreNotFound() throws Exception {
		when(userMedalsService.read(9L)).thenThrow(new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));

		mvc.perform(get("/users/9/medals").with(loggedIn(true))).andExpect(status().isNotFound());
	}

	@Test
	void myMedalDetailsListEveryMedalWithEarnedFlag() throws Exception {
		when(myMedalDetailsService.read(1L)).thenReturn(new MyMedalDetailsResult(1, List.of(
				new MyMedalDetailsResult.Item("COMPLETION_1", MedalCategory.COMPLETION, 1, 1, "완주의 불꽃",
						"챌린지 1회 완주", null, true, Instant.parse("2026-12-03T03:05:00Z")),
				new MyMedalDetailsResult.Item("COMPLETION_2", MedalCategory.COMPLETION, 2, 3, "완주의 불꽃",
						"챌린지 3회 완주", null, false, null))));

		mvc.perform(get("/users/me/medals").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.earnedCount").value(1))
				.andExpect(jsonPath("$.data.medals.length()").value(2))
				.andExpect(jsonPath("$.data.medals[0].code").value("COMPLETION_1"))
				.andExpect(jsonPath("$.data.medals[0].category").value("COMPLETION"))
				.andExpect(jsonPath("$.data.medals[0].threshold").value(1))
				.andExpect(jsonPath("$.data.medals[0].earned").value(true))
				.andExpect(jsonPath("$.data.medals[0].earnedAt").value("2026-12-03T03:05:00Z"))
				.andExpect(jsonPath("$.data.medals[1].earned").value(false))
				.andExpect(jsonPath("$.data.medals[1].earnedAt").isEmpty());
	}
}
