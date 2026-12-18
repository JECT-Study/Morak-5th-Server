package com.morak.feature.certification.presentation.controller;

import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.morak.common.config.SecurityConfig;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.auth.application.service.AuthenticateUserService;
import com.morak.feature.auth.domain.vo.AuthUserId;
import com.morak.feature.auth.infrastructure.security.LoginUserJwtConverter;
import com.morak.feature.certification.application.service.JudgeCertificationService;
import com.morak.feature.certification.application.service.LikeCertificationService;
import com.morak.feature.certification.application.service.ReadCertificationFeedService;
import com.morak.feature.certification.application.service.ReadMemberRecordService;
import com.morak.feature.certification.application.service.SubmitCertificationService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 인증 제출·판정 API의 권한과 요청 검증. 업무 규칙은 서비스 테스트가 본다. */
@WebMvcTest(
		controllers = {CertificationController.class, CertificationJudgeController.class, MemberRecordController.class},
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class CertificationControllerTest {

	private static final String SUBMIT = "/challenges/10/certifications";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private SubmitCertificationService submitService;

	@MockitoBean
	private ReadCertificationFeedService feedService;

	@MockitoBean
	private LikeCertificationService likeService;

	@MockitoBean
	private JudgeCertificationService judgeService;

	@MockitoBean
	private ReadMemberRecordService memberRecordService;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded), null, List.of()));
	}

	private static MockMultipartFile image(int size) {
		return new MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[size]);
	}

	@ParameterizedTest
	@CsvSource({
		"GET, /challenges/10/certifications",
		"POST, /challenges/10/certifications",
		"PUT, /challenges/10/certifications/5/like",
		"DELETE, /challenges/10/certifications/5/like",
		"GET, /challenges/10/certifications/pending-judgments",
		"GET, /challenges/10/certifications/5",
		"GET, /challenges/10/certifications/me",
		"GET, /challenges/10/members/records",
		"GET, /challenges/10/members/2/record",
		"POST, /challenges/10/certifications/5/approve",
		"POST, /challenges/10/certifications/5/reject"
	})
	void requiresLoginAndOnboarding(String method, String path) throws Exception {
		var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path);
		mvc.perform(request).andExpect(status().isUnauthorized());
		mvc.perform(request.with(loggedIn(false))).andExpect(status().isForbidden());

		verifyNoInteractions(submitService, feedService, likeService, judgeService, memberRecordService);
	}

	@Test
	void numericIdGoesToDetailAndMeGoesToMyRecord() throws Exception {
		mvc.perform(get("/challenges/10/certifications/5").with(loggedIn(true))).andExpect(status().isOk());
		mvc.perform(get("/challenges/10/certifications/me").with(loggedIn(true))).andExpect(status().isOk());

		verify(feedService).readDetail(1L, 10L, 5L);
		verify(memberRecordService).readMine(1L, 10L);
	}

	@Test
	void memberRecordsGoesToTheListAndUserIdGoesToThePanel() throws Exception {
		mvc.perform(get("/challenges/10/members/records").with(loggedIn(true))).andExpect(status().isOk());
		mvc.perform(get("/challenges/10/members/2/record").with(loggedIn(true))).andExpect(status().isOk());

		verify(memberRecordService).readAll(1L, 10L);
		verify(memberRecordService).read(1L, 10L, 2L);
	}

	@Test
	void submitsDirectUploadAsJsonAndIssuesUploadUrls() throws Exception {
		mvc.perform(post(SUBMIT).contentType(MediaType.APPLICATION_JSON)
						.content("{\"certDate\":\"2026-12-03\",\"imageKey\":\"tmp/certifications/10/1/k\",\"content\":\"글\"}")
						.with(loggedIn(true)))
				.andExpect(status().isCreated());
		mvc.perform(post(SUBMIT + "/upload-url").with(loggedIn(true))).andExpect(status().isOk());
		mvc.perform(post(SUBMIT).contentType(MediaType.APPLICATION_JSON).content("{\"certDate\":\"2026-12-03\"}")
						.with(loggedIn(true)))
				.andExpect(status().isBadRequest());

		verify(submitService).submitUploaded(1L, 10L, LocalDate.of(2026, 12, 3), "tmp/certifications/10/1/k", "글");
		verify(submitService).issueUpload(1L, 10L);
	}

	@Test
	void submitPassesImageOfExactlyFiveMegabytes() throws Exception {
		byte[] bytes = new byte[SubmitCertificationService.MAX_IMAGE_BYTES];

		mvc.perform(multipart(SUBMIT).file(new MockMultipartFile("image", "a.jpg", "image/jpeg", bytes))
						.param("certDate", "2026-12-03").param("content", "글").with(loggedIn(true)))
				.andExpect(status().isCreated());

		verify(submitService).submit(eq(1L), eq(10L), eq(LocalDate.of(2026, 12, 3)), aryEq(bytes), eq("글"));
	}

	@Test
	void submitRejectsTooLargeImage() throws Exception {
		mvc.perform(multipart(SUBMIT).file(image(SubmitCertificationService.MAX_IMAGE_BYTES + 1))
						.param("certDate", "2026-12-03").with(loggedIn(true)))
				.andExpect(status().is(413))
				.andExpect(jsonPath("$.error.code").value("CERTIFICATION_IMAGE_TOO_LARGE"));

		verifyNoInteractions(submitService);
	}

	@Test
	void submitRejectsTwoImages() throws Exception {
		mvc.perform(multipart(SUBMIT).file(image(1)).file(image(1))
						.param("certDate", "2026-12-03").with(loggedIn(true)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("CERTIFICATION_INVALID_IMAGE"));

		verifyNoInteractions(submitService);
	}

	@Test
	void submitRejectsMissingImageOrBadDate() throws Exception {
		mvc.perform(multipart(SUBMIT).param("certDate", "2026-12-03").with(loggedIn(true)))
				.andExpect(status().isBadRequest());
		mvc.perform(multipart(SUBMIT).file(image(1)).param("certDate", "12/03").with(loggedIn(true)))
				.andExpect(status().isBadRequest());
		mvc.perform(multipart(SUBMIT).file(image(1)).with(loggedIn(true)))
				.andExpect(status().isBadRequest());

		verifyNoInteractions(submitService);
	}

	@Test
	void badFeedDateAndRejectWithoutBodyAreBadRequests() throws Exception {
		mvc.perform(get(SUBMIT).param("date", "어제").with(loggedIn(true)))
				.andExpect(status().isBadRequest());
		mvc.perform(post(SUBMIT + "/5/reject").contentType(MediaType.APPLICATION_JSON).with(loggedIn(true)))
				.andExpect(status().isBadRequest());

		verifyNoInteractions(feedService, judgeService);
	}
}
