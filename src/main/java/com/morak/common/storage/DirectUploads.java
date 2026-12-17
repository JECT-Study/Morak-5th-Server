package com.morak.common.storage;

import com.morak.common.image.UploadedImages;
import com.morak.common.storage.DirectUploadStorage.StoredObject;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 직접 업로드한 사진 확인(D-61). 앱은 서버가 내준 임시 키(tmp/{owner}/{uuid})로 올리고, 저장 API가 사진을 받아
 * multipart와 같은 검증({@link UploadedImages#validate})을 한 뒤 최종 키로 옮긴다.
 *
 * <p>확인되지 않은 tmp/ 객체는 {@link TemporaryUploadCleanupScheduler}가 하루 뒤에 지운다.
 */
public final class DirectUploads {

	/** 한도보다 1바이트 더 읽어 5MB 초과를 알아챈다. */
	public static final int READ_LIMIT = UploadedImages.MAX_IMAGE_BYTES + 1;
	public static final String TMP_FOLDER = "tmp";
	private static final String TMP = TMP_FOLDER + "/";
	private static final Logger log = LoggerFactory.getLogger(DirectUploads.class);

	private DirectUploads() {}

	public static String newKey(String owner) {
		return TMP + owner + "/" + UUID.randomUUID();
	}

	/** @return owner에게 내준 임시 키면 그 UUID. 다른 사람 키나 경로를 바꾼 키는 비어 있다 */
	public static Optional<String> uuidOf(String key, String owner) {
		String prefix = TMP + owner + "/";
		if (key == null || !key.startsWith(prefix)) {
			return Optional.empty();
		}
		String uuid = key.substring(prefix.length());
		try {
			return UUID.fromString(uuid).toString().equals(uuid) ? Optional.of(uuid) : Optional.empty();
		} catch (IllegalArgumentException exception) {
			return Optional.empty();
		}
	}

	/**
	 * 크기·형식·픽셀 수와 깨진 사진인지 확인하고 최종 키로 옮긴다. 확인에 실패하면 임시 객체를 지운다.
	 *
	 * @return 사진의 MIME 타입
	 * @throws ImageTooLargeException 5MB 초과
	 * @throws UploadedImages.InvalidImageException 객체가 없거나, 깨졌거나 사진이 아니거나, 올릴 때 적은 형식과 다름
	 * @throws IllegalStateException 서버에 해당 형식의 디코더가 없음
	 */
	public static String accept(DirectUploadStorage storage, String tmpKey, String finalKey) {
		StoredObject upload = storage.read(tmpKey).orElseThrow(UploadedImages.InvalidImageException::new);
		String contentType;
		try {
			if (upload.size() > UploadedImages.MAX_IMAGE_BYTES || upload.bytes().length > UploadedImages.MAX_IMAGE_BYTES) {
				throw new ImageTooLargeException();
			}
			contentType = UploadedImages.validate(upload.bytes());
			// 공개 버킷은 저장된 Content-Type으로 내려 주므로 실제 형식과 같아야 한다.
			if (!contentType.equals(upload.contentType())) {
				throw new UploadedImages.InvalidImageException();
			}
		} catch (RuntimeException exception) {
			deleteQuietly(storage, tmpKey);
			throw exception;
		}
		if (!storage.move(tmpKey, finalKey)) {
			throw new UploadedImages.InvalidImageException();
		}
		return contentType;
	}

	private static void deleteQuietly(DirectUploadStorage storage, String key) {
		try {
			storage.delete(key);
		} catch (RuntimeException exception) {
			log.warn("Could not remove rejected upload key={}", key);
		}
	}

	public static class ImageTooLargeException extends RuntimeException {
		public ImageTooLargeException() {
			super(null, null, false, false);
		}
	}
}
