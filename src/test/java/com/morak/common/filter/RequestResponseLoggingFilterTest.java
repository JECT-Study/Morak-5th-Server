package com.morak.common.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(OutputCaptureExtension.class)
class RequestResponseLoggingFilterTest {

	@Test
	void masksInviteCodeInLogButNotInResponse(CapturedOutput output) throws Exception {
		String body = "{\"data\":{\"id\":10,\"inviteCode\":\"AB12CZ\"}}";
		var response = new MockHttpServletResponse();

		new RequestResponseLoggingFilter(new ObjectMapper()).doFilter(new MockHttpServletRequest("GET", "/challenges/10"),
				response, (request, wrapped) -> {
					wrapped.setContentType("application/json");
					wrapped.getOutputStream().write(body.getBytes());
				});

		assertEquals(body, response.getContentAsString());
		assertTrue(output.getOut().contains("\"inviteCode\":\"[MASKED]\""));
		assertFalse(output.getOut().contains("AB12CZ"));
	}
}
