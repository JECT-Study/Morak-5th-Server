package com.morak.feature.certification.presentation.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.morak.common.config.SecurityConfig;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.auth.application.service.AuthenticateUserService;
import com.morak.feature.auth.domain.vo.AuthUserId;
import com.morak.feature.auth.infrastructure.security.LoginUserJwtConverter;
import com.morak.feature.certification.application.service.CertificationReviewService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 위키 §4.10: {@code /admin/**} 검수 API는 온보딩을 마친 운영진만 호출한다. */
@WebMvcTest(
		controllers = AdminCertificationReviewController.class,
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class AdminCertificationReviewControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private CertificationReviewService service;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded, boolean admin) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded, admin), null, List.of()));
	}

	@ParameterizedTest
	@CsvSource({
		"GET, /admin/certification-reviews",
		"GET, /admin/certification-reviews/challenges",
		"GET, /admin/certification-reviews/5",
		"POST, /admin/certification-reviews/5/approve",
		"POST, /admin/certification-reviews/5/reject"
	})
	void onlyOnboardedAdminsPass(String method, String path) throws Exception {
		var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path);
		mvc.perform(request).andExpect(status().isUnauthorized());
		mvc.perform(request.with(loggedIn(true, false))).andExpect(status().isForbidden());
		mvc.perform(request.with(loggedIn(false, true))).andExpect(status().isForbidden());

		verifyNoInteractions(service);
	}

	@Test
	void adminApproves() throws Exception {
		mvc.perform(post("/admin/certification-reviews/5/approve").with(loggedIn(true, true)))
				.andExpect(status().isOk());

		verify(service).approve(1L, 5L);
	}

	@Test
	void rejectWithoutBodyAndUnknownStatusAreBadRequests() throws Exception {
		mvc.perform(post("/admin/certification-reviews/5/reject")
						.contentType(MediaType.APPLICATION_JSON)
						.with(loggedIn(true, true)))
				.andExpect(status().isBadRequest());
		mvc.perform(get("/admin/certification-reviews").param("status", "UNKNOWN").with(loggedIn(true, true)))
				.andExpect(status().isBadRequest());

		verifyNoInteractions(service);
	}
}
