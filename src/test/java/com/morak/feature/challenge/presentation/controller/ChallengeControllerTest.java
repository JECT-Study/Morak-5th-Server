package com.morak.feature.challenge.presentation.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.morak.common.config.SecurityConfig;
import com.morak.common.exception.BusinessException;
import com.morak.common.image.UploadedImages;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.auth.application.service.AuthenticateUserService;
import com.morak.feature.auth.domain.vo.AuthUserId;
import com.morak.feature.auth.infrastructure.security.LoginUserJwtConverter;
import com.morak.feature.challenge.application.dto.result.ChallengeView;
import com.morak.feature.challenge.application.port.out.ChallengeMemberReader.ChallengeMember;
import com.morak.feature.challenge.application.service.ChallengeCoverImages;
import com.morak.feature.challenge.application.service.CreateChallengeService;
import com.morak.feature.challenge.application.service.DiscardChallengeService;
import com.morak.feature.challenge.application.service.ReadChallengeService;
import com.morak.feature.challenge.application.service.RescheduleChallengeService;
import com.morak.feature.challenge.domain.enums.ChallengeCategory;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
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

/** 챌린지 API의 권한과 요청 검증. 업무 규칙은 서비스·도메인 테스트가 본다. */
@WebMvcTest(
		controllers = ChallengeController.class,
		properties = "morak.auth.jwt.secret=01234567890123456789012345678901")
@Import({SecurityConfig.class, LoginUserJwtConverter.class})
class ChallengeControllerTest {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private CreateChallengeService createService;

	@MockitoBean
	private ReadChallengeService readService;

	@MockitoBean
	private ChallengeCoverImages coverImages;

	@MockitoBean
	private RescheduleChallengeService rescheduleService;

	@MockitoBean
	private DiscardChallengeService discardService;

	@MockitoBean
	private AuthenticateUserService authenticateUserService;

	@MockitoBean
	private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

	private static RequestPostProcessor loggedIn(boolean onboarded) {
		return authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), onboarded), null, List.of()));
	}

	@ParameterizedTest
	@CsvSource({
		"GET, /challenges/by-code/ABC123",
		"POST, /challenges",
		"POST, /challenges/10/reschedule",
		"POST, /challenges/10/discard"
	})
	void requiresLoginAndOnboarding(String method, String path) throws Exception {
		var request = MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path);
		mvc.perform(request).andExpect(status().isUnauthorized());
		mvc.perform(request.with(loggedIn(false))).andExpect(status().isForbidden());

		verifyNoInteractions(createService, readService, coverImages, rescheduleService, discardService);
	}

	@Test
	void anonymousCanBrowseListCategoriesAndDetail() throws Exception {
		mvc.perform(get("/challenges")).andExpect(status().isOk());
		mvc.perform(get("/challenges/categories")).andExpect(status().isOk());
		mvc.perform(get("/challenges/10")).andExpect(status().isOk());

		// 비로그인은 사용자 없이(null) 조회한다. 비공개 챌린지는 서비스가 403으로 막는다.
		verify(readService).get(10L, null);
	}

	@Test
	void anonymousDetailOfAPrivateChallengeIsForbidden() throws Exception {
		when(readService.get(10L, null)).thenThrow(new BusinessException(ChallengeErrorCode.PRIVATE_CHALLENGE_FORBIDDEN));

		mvc.perform(get("/challenges/10")).andExpect(status().isForbidden());
	}

	@Test
	void notOnboardedUserBrowsesWithTheirIdAndOtherApisStillNeedLogin() throws Exception {
		mvc.perform(get("/challenges/10").with(loggedIn(false))).andExpect(status().isOk());
		verify(readService).get(10L, 1L);

		mvc.perform(get("/challenges/abc")).andExpect(status().isUnauthorized());
	}

	@Test
	void adminIsNotBlockedFromCreating() throws Exception {
		var admin = authentication(new UsernamePasswordAuthenticationToken(
				new LoginUser(new AuthUserId(1L), true, true), null, List.of()));

		// 403이 아니라 입력 검증(400)까지 도달해야 한다.
		mvc.perform(post("/challenges").contentType(MediaType.APPLICATION_JSON).content("{}").with(admin))
				.andExpect(status().isBadRequest());

		verifyNoInteractions(createService);
	}

	@Test
	void createAndRescheduleRejectMissingFields() throws Exception {
		mvc.perform(post("/challenges").contentType(MediaType.APPLICATION_JSON).content("{}").with(loggedIn(true)))
				.andExpect(status().isBadRequest());
		mvc.perform(post("/challenges/10/reschedule")
						.contentType(MediaType.APPLICATION_JSON).content("{}").with(loggedIn(true)))
				.andExpect(status().isBadRequest());

		verifyNoInteractions(createService, rescheduleService);
	}

	@Test
	void createRejectsTooLargeCoverImage() throws Exception {
		var challenge = new MockMultipartFile("challenge", "", MediaType.APPLICATION_JSON_VALUE, """
				{"title":"아침 독서","visibility":"PRIVATE","category":"READING","description":"함께 읽어요",
				"commonMission":"10쪽 읽기","verificationRules":"사진","startDate":"2027-01-04",
				"endDate":"2027-01-10","capacity":2}
				""".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		var cover = new MockMultipartFile("coverImage", "a.jpg", "image/jpeg",
				new byte[UploadedImages.MAX_IMAGE_BYTES + 1]);

		mvc.perform(multipart("/challenges").file(challenge).file(cover).with(loggedIn(true)))
				.andExpect(status().is(413))
				.andExpect(jsonPath("$.error.code").value("CHALLENGE_COVER_IMAGE_TOO_LARGE"));

		verifyNoInteractions(coverImages);
	}

	@Test
	void detailSerializesParticipants() throws Exception {
		when(readService.get(10L, 1L)).thenReturn(new ChallengeView(10L, "독서", "함께 읽어요", "PUBLIC",
				ChallengeCategory.READING, null, "매일 독서", "사진", null, "RECRUITING", LocalDate.of(2027, 1, 4),
				LocalDate.of(2027, 1, 10), 3, 2, 0, null, false, null, List.of(
						new ChallengeMember(20L, "방장", "https://img.test/20", "HOST"),
						new ChallengeMember(31L, "부방장", null, "DEPUTY")), "AB12CZ"));

		mvc.perform(get("/challenges/10").with(loggedIn(true)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.inviteCode").value("AB12CZ"))
				.andExpect(jsonPath("$.data.participants.length()").value(2))
				.andExpect(jsonPath("$.data.participants[0].userId").value(20))
				.andExpect(jsonPath("$.data.participants[0].nickname").value("방장"))
				.andExpect(jsonPath("$.data.participants[0].profileImageUrl").value("https://img.test/20"))
				.andExpect(jsonPath("$.data.participants[0].role").value("HOST"))
				.andExpect(jsonPath("$.data.participants[1].role").value("DEPUTY"));
	}

	@Test
	void nonNumericChallengeIdIsBadRequest() throws Exception {
		mvc.perform(get("/challenges/abc").with(loggedIn(true)))
				.andExpect(status().isBadRequest());

		verifyNoInteractions(readService);
	}
}
