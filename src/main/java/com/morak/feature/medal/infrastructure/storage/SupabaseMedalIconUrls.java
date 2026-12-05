package com.morak.feature.medal.infrastructure.storage;

import com.morak.feature.medal.application.port.out.MedalIconUrls;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 메달 아이콘은 Supabase 공개 버킷의 폴더에 둔다. 업로드는 운영진이 직접 하고 서버는 공개 URL만 만든다.
 * 폴더 이름은 설정으로 받고, DB의 icon_key에는 폴더를 뺀 파일 이름만 둔다. 폴더가 비어 있으면 버킷 루트로 본다.
 * TODO(D-53): 버킷·폴더 이름과 파일 이름은 아직 정해지지 않아 마이그레이션의 icon_key 규칙(예: completion-1.png)으로 가정했다.
 */
@Component
class SupabaseMedalIconUrls implements MedalIconUrls {

	private final String publicUrlPrefix;

	SupabaseMedalIconUrls(@Value("${morak.medal.icon-storage.project-url:}") String projectUrl,
			@Value("${morak.medal.icon-storage.bucket:}") String bucket,
			@Value("${morak.medal.icon-storage.folder:}") String folder) {
		this.publicUrlPrefix = projectUrl.isBlank() || bucket.isBlank()
				? null
				: projectUrl.replaceFirst("/+$", "") + "/storage/v1/object/public/" + bucket + "/" + folderPath(folder);
	}

	@Override
	public String urlOf(String iconKey) {
		if (publicUrlPrefix == null || iconKey == null || iconKey.isBlank()) {
			return null;
		}
		return publicUrlPrefix + iconKey;
	}

	/** 앞뒤 슬래시를 정리해 "폴더/" 형태로 만든다. 비어 있으면 빈 문자열. */
	private static String folderPath(String folder) {
		String trimmed = folder.strip().replaceAll("^/+|/+$", "");
		return trimmed.isEmpty() ? "" : trimmed + "/";
	}
}
