package com.morak.feature.report.presentation.controller;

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
import com.morak.feature.report.application.service.ReadReportService;
import com.morak.feature.report.application.service.SubmitReportService;
import com.morak.feature.report.domain.vo.ReportReason;
import com.morak.feature.report.domain.vo.ReportTargetType;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebMvcTest(
		controllers = {ReportController.class, AdminReportController.class},
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class ReportControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private SubmitReportService submit;

	@MockitoBean
	private ReadReportService read;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded, boolean admin) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded, admin), null, List.of()));
	}

	@ParameterizedTest
	@ValueSource(strings = {"/admin/reports", "/admin/reports/5"})
	void onlyOnboardedAdminsReadReports(String path) throws Exception {
		mvc.perform(get(path)).andExpect(status().isUnauthorized());
		mvc.perform(get(path).with(loggedIn(true, false))).andExpect(status().isForbidden());
		mvc.perform(get(path).with(loggedIn(false, true))).andExpect(status().isForbidden());

		verifyNoInteractions(read);
	}

	@Test
	void adminFiltersByTargetType() throws Exception {
		mvc.perform(get("/admin/reports?targetType=PROFILE&before=9").with(loggedIn(true, true)))
				.andExpect(status().isOk());

		verify(read).list(ReportTargetType.PROFILE, 9L);
	}

	@Test
	void memberSubmitsReport() throws Exception {
		mvc.perform(post("/reports").with(loggedIn(true, false)).contentType(MediaType.APPLICATION_JSON).content("""
				{"requestId":"00000000-0000-0000-0000-000000000001","targetType":"CHAT_MESSAGE","targetId":3,
				"reason":"SPAM"}
				""")).andExpect(status().isOk());

		verify(submit).submit(1L, UUID.fromString("00000000-0000-0000-0000-000000000001"),
				ReportTargetType.CHAT_MESSAGE, 3L, ReportReason.SPAM, null);
	}

	@Test
	void unknownReasonIsBadRequest() throws Exception {
		mvc.perform(post("/reports").with(loggedIn(true, false)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"NOPE\"}")).andExpect(status().isBadRequest());

		verifyNoInteractions(submit);
	}
}
