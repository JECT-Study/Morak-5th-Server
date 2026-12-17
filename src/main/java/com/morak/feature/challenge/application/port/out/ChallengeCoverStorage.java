package com.morak.feature.challenge.application.port.out;

import com.morak.common.storage.DirectUploadStorage;
import java.util.List;
import java.util.Map;

public interface ChallengeCoverStorage extends DirectUploadStorage {

	void upload(String key, byte[] content, String contentType);

	Map<String, String> signDownloads(List<String> keys);
}
