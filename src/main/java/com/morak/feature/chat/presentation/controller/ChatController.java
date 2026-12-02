package com.morak.feature.chat.presentation.controller;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.common.response.ApiResponse;
import com.morak.feature.auth.application.dto.result.LoginUser;
import com.morak.feature.chat.application.dto.ChatRoomListResult;
import com.morak.feature.chat.application.dto.ChatRoomListResult.RoomStatus;
import com.morak.feature.chat.application.service.ChatMessageService;
import com.morak.feature.chat.application.service.ChatRoomService;
import com.morak.feature.chat.application.service.ChatTicketService;
import com.morak.feature.chat.presentation.dto.request.ChatReadRequest;
import com.morak.feature.chat.presentation.dto.response.ChatMessageResponse;
import com.morak.feature.chat.presentation.dto.response.ChatRoomListResponse;
import com.morak.feature.chat.presentation.dto.response.ChatTicketResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "채팅", description = "챌린지 채팅 API")
public class ChatController {

	private final ChatMessageService chatMessageService;
	private final ChatTicketService chatTicketService;
	private final ChatRoomService chatRoomService;

	public ChatController(
			ChatMessageService chatMessageService,
			ChatTicketService chatTicketService,
			ChatRoomService chatRoomService) {
		this.chatMessageService = chatMessageService;
		this.chatTicketService = chatTicketService;
		this.chatRoomService = chatRoomService;
	}

	@PostMapping("/chat/ws-ticket")
	@Operation(summary = "웹소켓 연결 티켓 발급",
			description = "BFF가 호출합니다. 30초 동안 1번만 쓸 수 있는 티켓을 반환하며, 브라우저는 /ws 연결 후 STOMP CONNECT 헤더 ticket으로 전달합니다.")
	public ResponseEntity<ApiResponse<ChatTicketResponse>> issueTicket(@AuthenticationPrincipal LoginUser loginUser) {
		return ResponseEntity.ok()
				.cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(ChatTicketResponse.from(chatTicketService.issue(userId(loginUser)))));
	}

	@GetMapping("/challenges/{challengeId}/chat/messages")
	@Operation(summary = "채팅 메시지 조회",
			description = "id 오름차순으로 반환합니다. before(이전 메시지), after(새 메시지) 커서 중 하나만 사용할 수 있고, 둘 다 없으면 최신 메시지부터 조회합니다. "
					+ "메시지 전송과 실시간 수신은 STOMP이며 docs/api/chat-api.md를 참고하세요.")
	public ResponseEntity<ApiResponse<List<ChatMessageResponse>>> list(
			@AuthenticationPrincipal LoginUser loginUser,
			@PathVariable Long challengeId,
			@Parameter(description = "이 id보다 오래된 메시지") @RequestParam(required = false) Long before,
			@Parameter(description = "이 id보다 새로운 메시지") @RequestParam(required = false) Long after,
			@Parameter(description = "조회 개수 (기본 30, 최대 100)") @RequestParam(required = false) Integer limit) {
		List<ChatMessageResponse> messages = chatMessageService
				.list(challengeId, userId(loginUser), before, after, limit).stream()
				.map(ChatMessageResponse::from)
				.toList();
		return ResponseEntity.ok(ApiResponse.success(messages));
	}

	@GetMapping("/chat/rooms")
	@Operation(summary = "내 채팅방 목록",
			description = "진행중/종료 탭별 채팅방과 마지막 메시지, 안 읽은 메시지 수를 돌려줍니다. 탭 숫자(ongoingCount, endedCount)는 "
					+ "검색어와 무관합니다. 종료 탭은 완주·퇴장·조기 종료로 읽기 전용이 된 채팅방입니다. "
					+ "TODO(D-51): 목록 구성·정렬·안 읽은 수는 Figma 기준 제안값입니다.")
	public ResponseEntity<ApiResponse<ChatRoomListResponse>> rooms(
			@AuthenticationPrincipal LoginUser loginUser,
			@Parameter(description = "ONGOING(기본) 또는 ENDED") @RequestParam(required = false) String status,
			@Parameter(description = "챌린지명 검색어") @RequestParam(required = false) String q) {
		ChatRoomListResult result = chatRoomService.list(userId(loginUser), parseStatus(status), q);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(ApiResponse.success(ChatRoomListResponse.from(result)));
	}

	@PutMapping("/challenges/{challengeId}/chat/read")
	@Operation(summary = "채팅방 읽음 위치 저장",
			description = "여기까지 읽었다고 표시해 채팅방 목록의 안 읽은 수를 줄입니다. lastReadMessageId가 없거나 본문이 비어 있으면 "
					+ "지금 마지막 메시지까지 읽은 것으로 봅니다. 읽음 위치는 앞으로만 움직입니다.")
	public ResponseEntity<ApiResponse<Map<String, Object>>> markRead(
			@AuthenticationPrincipal LoginUser loginUser,
			@PathVariable Long challengeId,
			@RequestBody(required = false) ChatReadRequest request) {
		chatRoomService.markRead(challengeId, userId(loginUser), request == null ? null : request.lastReadMessageId());
		return ResponseEntity.ok(ApiResponse.successEmpty());
	}

	private static RoomStatus parseStatus(String status) {
		if (status == null || status.isBlank()) {
			return RoomStatus.ONGOING;
		}
		try {
			return RoomStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException exception) {
			throw new BusinessException(CommonErrorCode.INVALID_REQUEST);
		}
	}

	private Long userId(LoginUser loginUser) {
		return loginUser.userId().value();
	}
}
