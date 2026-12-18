package com.morak.feature.certification.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.exception.CommonErrorCode;
import com.morak.common.image.UploadedImages;
import com.morak.common.storage.DirectUploads;
import com.morak.common.storage.UploadTicket;
import com.morak.common.storage.UploadTicketLimiter;
import com.morak.feature.certification.application.dto.result.SubmittedCertification;
import com.morak.feature.certification.application.port.out.CertificationImageStorage;
import com.morak.feature.certification.application.port.out.CertificationImageUrls;
import com.morak.feature.certification.application.port.out.CertificationSubmitStore;
import com.morak.feature.certification.application.port.out.CertificationSubmitTargets;
import com.morak.feature.certification.application.port.out.CertificationSubmitTargets.Challenge;
import com.morak.feature.certification.application.port.out.CertificationSubmitTargets.Participant;
import com.morak.feature.certification.domain.exception.CertificationErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 인증 제출(위키 §4.4). 하루 1회, 사진 한 장, 제출 후 수정·삭제·재제출 없음.
 *
 * <p>인증 날짜는 서버가 요청을 다 받은 시각의 KST 날짜다. 앱이 보낸 인증 날짜가 이와 다르면(23:59에 보내기 시작해 자정 뒤에 도착) 거절해,
 * 전날 사진이 다음 날 인증으로 저장되지 않게 한다. 날짜를 정하는 것은 서버 시각이라 앱 시계로 지난 날짜를 낼 수는 없다.
 * 퇴장한 사람(참가가 ACTIVE가 아님)과 조기 종료일(챌린지가 FINALIZING)은 상태 검사로 막힌다. 포인트가 오가지 않아 행을 잠그지 않고,
 * 하루 1회는 (participation_id, cert_date) 유니크가 보장한다.
 *
 * <p>TODO(D-34): 경로·응답 필드와 사진 1장 제한은 제안값이다. 면제일 제외는 O-23(면제일 정의)이 정해지면 넣는다.
 */
@Service
public class SubmitCertificationService {

	private static final Logger log = LoggerFactory.getLogger(SubmitCertificationService.class);
	private static final ZoneId KST = ZoneId.of("Asia/Seoul");
	private static final LocalTime JUDGE_DUE_TIME = LocalTime.NOON;
	public static final int MAX_IMAGE_BYTES = UploadedImages.MAX_IMAGE_BYTES;
	// TODO(D-62): 인증 글 500자(DB 컬럼 크기)·선택 입력은 제안값이다.
	static final int MAX_CONTENT_LENGTH = 500;

	private final CertificationSubmitTargets targets;
	private final CertificationSubmitStore store;
	private final Optional<CertificationImageStorage> storage;
	private final CertificationImageUrls imageUrls;
	private final Clock clock;
	private final UploadTicketLimiter uploadLimiter;

	public SubmitCertificationService(CertificationSubmitTargets targets, CertificationSubmitStore store,
			Optional<CertificationImageStorage> storage, CertificationImageUrls imageUrls, Clock clock,
			UploadTicketLimiter uploadLimiter) {
		this.targets = targets;
		this.store = store;
		this.storage = storage;
		this.imageUrls = imageUrls;
		this.clock = clock;
		this.uploadLimiter = uploadLimiter;
	}

	/**
	 * @param certDate 앱이 인증하려던 날짜. 서버의 오늘(KST)과 다르면 자정을 넘겨 도착한 요청으로 보고 거절한다(D-34 ②)
	 * @param content 인증 글(선택). 비었으면 저장하지 않는다
	 */
	public SubmittedCertification submit(long userId, long challengeId, LocalDate certDate, byte[] image, String content) {
		String text = content(content);
		Target target = target(userId, challengeId, certDate);
		String contentType = validateImage(image);
		CertificationImageStorage bucket = bucket();
		String key = "certifications/" + challengeId + "/" + UUID.randomUUID();
		bucket.upload(key, image, contentType);
		return save(target, bucket, key, text);
	}

	/** 직접 업로드(D-61). 오늘 제출할 수 있을 때만 URL을 내준다. 앱은 이 URL로 사진을 올린 뒤 {@link #submitUploaded}에 키를 보낸다. */
	public UploadTicket issueUpload(long userId, long challengeId) {
		target(userId, challengeId, LocalDate.ofInstant(clock.instant(), KST));
		uploadLimiter.acquire(userId);
		String key = DirectUploads.newKey(owner(userId, challengeId));
		return new UploadTicket(key, bucket().signUpload(key));
	}

	/** 앱이 직접 올린 사진으로 인증을 제출한다(D-61). 제출 조건을 먼저 확인한 뒤 사진을 확인한다. */
	public SubmittedCertification submitUploaded(long userId, long challengeId, LocalDate certDate, String imageKey,
			String content) {
		String text = content(content);
		String uuid = DirectUploads.uuidOf(imageKey, owner(userId, challengeId))
				.orElseThrow(() -> new BusinessException(CertificationErrorCode.INVALID_IMAGE));
		Target target = target(userId, challengeId, certDate);
		CertificationImageStorage bucket = bucket();
		String key = "certifications/" + challengeId + "/" + uuid;
		try {
			DirectUploads.accept(bucket, imageKey, key);
		} catch (DirectUploads.ImageTooLargeException exception) {
			throw new BusinessException(CertificationErrorCode.IMAGE_TOO_LARGE);
		} catch (UploadedImages.InvalidImageException exception) {
			throw new BusinessException(CertificationErrorCode.INVALID_IMAGE);
		} catch (IllegalStateException exception) {
			throw new BusinessException(CertificationErrorCode.IMAGE_STORAGE_UNAVAILABLE);
		}
		return save(target, bucket, key, text);
	}

	private Target target(long userId, long challengeId, LocalDate certDate) {
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, KST);
		if (!today.equals(certDate)) {
			throw new BusinessException(CertificationErrorCode.DATE_MISMATCH, "certDate=" + certDate + ", today=" + today);
		}
		Challenge challenge = targets.findChallenge(challengeId)
				.orElseThrow(() -> new BusinessException(CommonErrorCode.RESOURCE_NOT_FOUND));
		if (!challenge.inProgress() || today.isBefore(challenge.startDate()) || today.isAfter(challenge.endDate())) {
			throw new BusinessException(CertificationErrorCode.CHALLENGE_NOT_IN_PROGRESS);
		}
		Participant participant = targets.findParticipant(challengeId, userId)
				.filter(Participant::active)
				.orElseThrow(() -> new BusinessException(CertificationErrorCode.NOT_ACTIVE_PARTICIPANT));
		if (store.exists(participant.participationId(), today)) {
			throw new BusinessException(CertificationErrorCode.ALREADY_SUBMITTED);
		}
		return new Target(challengeId, today, now, challenge, participant);
	}

	private SubmittedCertification save(Target target, CertificationImageStorage bucket, String key, String content) {
		LocalDate today = target.today();
		Instant now = target.now();
		Optional<Long> saved;
		try {
			saved = store.save(target.challengeId(), target.participant().participationId(), today, now,
					judgeDueAt(today, target.challenge().pointAmount()), key, content);
		} catch (RuntimeException exception) {
			deleteQuietly(bucket, key);
			throw exception;
		}
		if (saved.isEmpty()) {
			// 같은 날 다른 요청이 먼저 저장했다.
			deleteQuietly(bucket, key);
			throw new BusinessException(CertificationErrorCode.ALREADY_SUBMITTED);
		}
		String url = imageUrls.resolve(List.of(key)).stream().findFirst().orElse(null);
		return new SubmittedCertification(saved.get(), today, "PENDING", now, url);
	}

	/** 포인트 챌린지는 운영진이 판정하고 자동 승인이 없어 null, 그 밖에는 인증 다음 날 12:00 KST(위키 §4.4). */
	static Instant judgeDueAt(LocalDate certDate, int pointAmount) {
		return pointAmount > 0 ? null : certDate.plusDays(1).atTime(JUDGE_DUE_TIME).atZone(KST).toInstant();
	}

	/**
	 * 앞뒤 공백을 지우고, 비었으면 null. 길이는 DB VARCHAR처럼 코드 포인트로 센다(이모지 1자). NUL(\u0000)은 Postgres가 저장하지
	 * 못해 INSERT가 실패하므로 지운다.
	 */
	static String content(String content) {
		if (content == null) {
			return null;
		}
		String text = content.replace("\u0000", "").strip();
		if (text.isEmpty()) {
			return null;
		}
		if (text.codePointCount(0, text.length()) > MAX_CONTENT_LENGTH) {
			throw new BusinessException(CertificationErrorCode.CONTENT_TOO_LONG);
		}
		return text;
	}

	private CertificationImageStorage bucket() {
		return storage.orElseThrow(() -> new BusinessException(CertificationErrorCode.IMAGE_STORAGE_UNAVAILABLE));
	}

	private static String owner(long userId, long challengeId) {
		return "certifications/" + challengeId + "/" + userId;
	}

	private record Target(long challengeId, LocalDate today, Instant now, Challenge challenge, Participant participant) {}

	private static String validateImage(byte[] image) {
		if (image.length > MAX_IMAGE_BYTES) {
			throw new BusinessException(CertificationErrorCode.IMAGE_TOO_LARGE);
		}
		try {
			return UploadedImages.validate(image);
		} catch (UploadedImages.InvalidImageException exception) {
			throw new BusinessException(CertificationErrorCode.INVALID_IMAGE);
		} catch (IllegalStateException exception) {
			throw new BusinessException(CertificationErrorCode.IMAGE_STORAGE_UNAVAILABLE);
		}
	}

	private static void deleteQuietly(CertificationImageStorage bucket, String key) {
		try {
			bucket.delete(key);
		} catch (RuntimeException cleanupFailure) {
			log.warn("Could not remove unused certification image key={}", key);
		}
	}
}
