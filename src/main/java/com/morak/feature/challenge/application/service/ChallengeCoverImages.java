package com.morak.feature.challenge.application.service;

import com.morak.common.exception.BusinessException;
import com.morak.common.image.UploadedImages;
import com.morak.common.storage.DirectUploads;
import com.morak.common.storage.UploadTicket;
import com.morak.common.storage.UploadTicketLimiter;
import com.morak.feature.challenge.application.dto.command.CreateChallengeCommand;
import com.morak.feature.challenge.application.dto.result.CreatedChallenge;
import com.morak.feature.challenge.application.port.out.ChallengeCoverStorage;
import com.morak.feature.challenge.domain.exception.ChallengeErrorCode;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ChallengeCoverImages {

	private static final Logger log = LoggerFactory.getLogger(ChallengeCoverImages.class);

	private final Optional<ChallengeCoverStorage> storage;
	private final CreateChallengeService challenges;
	private final Clock clock;
	private final UploadTicketLimiter uploadLimiter;

	public ChallengeCoverImages(Optional<ChallengeCoverStorage> storage, CreateChallengeService challenges, Clock clock,
			UploadTicketLimiter uploadLimiter) {
		this.storage = storage;
		this.challenges = challenges;
		this.clock = clock;
		this.uploadLimiter = uploadLimiter;
	}

	public CreatedChallenge create(long ownerId, CreateChallengeCommand command, byte[] content) {
		if (content.length > UploadedImages.MAX_IMAGE_BYTES) {
			throw new BusinessException(ChallengeErrorCode.COVER_IMAGE_TOO_LARGE);
		}
		String contentType = validateImage(content);
		command.validateStartDate(clock.instant());
		ChallengeCoverStorage bucket = bucket();
		String key = "challenges/" + UUID.randomUUID();
		try {
			bucket.upload(key, content, contentType);
			return challenges.create(ownerId, command, key);
		} catch (RuntimeException exception) {
			deleteQuietly(bucket, key);
			throw exception;
		}
	}

	/** 직접 업로드(D-61). 앱은 이 URL로 사진을 올린 뒤 개설 요청에 coverImageKey로 키를 보낸다. */
	public UploadTicket issueUpload(long ownerId) {
		uploadLimiter.acquire(ownerId);
		String key = DirectUploads.newKey(owner(ownerId));
		return new UploadTicket(key, bucket().signUpload(key));
	}

	/** 앱이 직접 올린 대표 사진을 확인해 챌린지를 개설한다(D-61). */
	public CreatedChallenge createUploaded(long ownerId, CreateChallengeCommand command, String imageKey) {
		String uuid = DirectUploads.uuidOf(imageKey, owner(ownerId))
				.orElseThrow(() -> new BusinessException(ChallengeErrorCode.INVALID_COVER_IMAGE));
		command.validateStartDate(clock.instant());
		ChallengeCoverStorage bucket = bucket();
		String key = "challenges/" + uuid;
		try {
			DirectUploads.accept(bucket, imageKey, key);
		} catch (DirectUploads.ImageTooLargeException exception) {
			throw new BusinessException(ChallengeErrorCode.COVER_IMAGE_TOO_LARGE);
		} catch (UploadedImages.InvalidImageException exception) {
			throw new BusinessException(ChallengeErrorCode.INVALID_COVER_IMAGE);
		} catch (IllegalStateException exception) {
			throw new BusinessException(ChallengeErrorCode.COVER_STORAGE_UNAVAILABLE);
		}
		try {
			return challenges.create(ownerId, command, key);
		} catch (RuntimeException exception) {
			deleteQuietly(bucket, key);
			throw exception;
		}
	}

	public Map<String, String> urls(List<String> keys) {
		if (keys.isEmpty() || storage.isEmpty()) {
			return Map.of();
		}
		try {
			return storage.get().signDownloads(keys);
		} catch (BusinessException exception) {
			log.warn("Could not sign challenge cover URLs");
			return Map.of();
		}
	}

	private ChallengeCoverStorage bucket() {
		return storage.orElseThrow(() -> new BusinessException(ChallengeErrorCode.COVER_STORAGE_UNAVAILABLE));
	}

	private static String owner(long ownerId) {
		return "challenges/" + ownerId;
	}

	private static void deleteQuietly(ChallengeCoverStorage bucket, String key) {
		try {
			bucket.delete(key);
		} catch (RuntimeException cleanupFailure) {
			log.warn("Could not remove unused challenge cover key={}", key);
		}
	}

	private static String validateImage(byte[] content) {
		try {
			return UploadedImages.validate(content);
		} catch (UploadedImages.InvalidImageException exception) {
			throw new BusinessException(ChallengeErrorCode.INVALID_COVER_IMAGE);
		} catch (IllegalStateException exception) {
			throw new BusinessException(ChallengeErrorCode.COVER_STORAGE_UNAVAILABLE);
		}
	}
}
