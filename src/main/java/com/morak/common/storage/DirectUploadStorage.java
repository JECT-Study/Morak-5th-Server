package com.morak.common.storage;

import java.time.Instant;
import java.util.Optional;

/** 앱이 서명 URL로 Supabase에 바로 올리는 사진을 다루는 저장소 기능. 도메인 저장소 포트가 이어받는다(D-61). */
public interface DirectUploadStorage {

	/** @return 앱이 사진을 PUT할 서명 업로드 URL. 유효 시간은 Supabase가 정한다(2시간) */
	String signUpload(String key);

	/** @return 올라온 객체의 내용(최대 {@link DirectUploads#READ_LIMIT}바이트)과 전체 크기. 객체가 없으면 비어 있다 */
	Optional<StoredObject> read(String key);

	/** @return 옮긴 객체가 없어 옮기지 못하면 false */
	boolean move(String from, String to);

	void delete(String key);

	/** @return tmp/ 아래에서 cutoff 전에 올라와 지운 객체 수 */
	int deleteTemporaryBefore(Instant cutoff);

	/** @param contentType 앱이 올릴 때 적은 MIME 타입 */
	record StoredObject(byte[] bytes, long size, String contentType) {}
}
