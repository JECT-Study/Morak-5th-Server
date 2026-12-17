package com.morak.common.storage;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.morak.common.storage.DirectUploadStorage.StoredObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public final class SupabaseStorageRequests {

	private static final int PAGE = 100;

	private SupabaseStorageRequests() {}

	public static RestClient createClient(String storageUrl, String apiKey) {
		var requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(3)).build());
		requestFactory.setReadTimeout(Duration.ofSeconds(10));
		var builder = RestClient.builder()
				.baseUrl(storageUrl)
				.defaultHeader("apikey", apiKey)
				.requestFactory(requestFactory);
		if (apiKey.startsWith("eyJ")) {
			builder.defaultHeaders(headers -> headers.setBearerAuth(apiKey));
		}
		return builder.build();
	}

	public static void upload(RestClient client, String bucket, String key, byte[] content, String contentType) {
		client.post().uri(builder -> builder.pathSegment("object", bucket).pathSegment(key.split("/")).build())
				.contentType(MediaType.parseMediaType(contentType))
				.header("x-upsert", "false")
				.body(content).retrieve().toBodilessEntity();
	}

	public static void delete(RestClient client, String bucket, String key) {
		deleteAll(client, bucket, List.of(key));
	}

	public static void deleteAll(RestClient client, String bucket, List<String> keys) {
		for (int from = 0; from < keys.size(); from += PAGE) {
			client.method(HttpMethod.DELETE)
					.uri("/object/{bucket}", bucket).contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("prefixes", keys.subList(from, Math.min(keys.size(), from + PAGE))))
					.retrieve().toBodilessEntity();
		}
	}

	/** folder 아래(하위 폴더 포함)에서 cutoff 전에 만든 객체 키. 목록에서 폴더는 id가 없다. */
	public static List<String> listCreatedBefore(RestClient client, String bucket, String folder, Instant cutoff) {
		List<String> keys = new ArrayList<>();
		for (int offset = 0; ; offset += PAGE) {
			ListedObject[] page = client.post().uri("/object/list/{bucket}", bucket)
					.contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("prefix", folder, "limit", PAGE, "offset", offset))
					.retrieve().body(ListedObject[].class);
			if (page == null) {
				return keys;
			}
			for (ListedObject object : page) {
				String path = folder + "/" + object.name();
				if (object.id() == null) {
					keys.addAll(listCreatedBefore(client, bucket, path, cutoff));
				} else if (object.createdAt() != null && Instant.parse(object.createdAt()).isBefore(cutoff)) {
					keys.add(path);
				}
			}
			if (page.length < PAGE) {
				return keys;
			}
		}
	}

	/** 비공개 버킷 키들의 300초 서명 주소. 서명하지 못한 키는 결과에 없다. */
	public static Map<String, String> sign(RestClient client, String storageUrl, String bucket, List<String> keys) {
		SignedObject[] objects = client.post().uri("/object/sign/{bucket}", bucket)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("paths", keys, "expiresIn", 300)).retrieve().body(SignedObject[].class);
		Map<String, String> urls = new HashMap<>();
		if (objects != null) {
			for (SignedObject object : objects) {
				if (object.signedURL() != null && object.signedURL().startsWith("/object/sign/")) {
					urls.put(object.path(), storageUrl + object.signedURL());
				}
			}
		}
		return urls;
	}

	/** 앱이 이 키로 한 번 PUT할 수 있는 서명 업로드 URL. 이미 있는 키에는 덮어쓰지 못한다. */
	public static String signUpload(RestClient client, String storageUrl, String bucket, String key) {
		SignedUpload signed = client.post()
				.uri(builder -> builder.pathSegment("object", "upload", "sign", bucket).pathSegment(key.split("/")).build())
				.contentType(MediaType.APPLICATION_JSON).body(Map.of()).retrieve().body(SignedUpload.class);
		if (signed == null || signed.url() == null || !signed.url().startsWith("/object/upload/sign/")) {
			throw new RestClientException("Supabase returned no signed upload URL");
		}
		return storageUrl + signed.url();
	}

	/** 객체 앞 length바이트와 전체 크기. Range를 무시하는 응답이 와도 length바이트까지만 읽는다. 4xx(객체 없음)면 비어 있다. */
	public static Optional<StoredObject> read(RestClient client, String bucket, String key, int length) {
		return client.get()
				.uri(builder -> builder.pathSegment("object", "authenticated", bucket).pathSegment(key.split("/")).build())
				.header(HttpHeaders.RANGE, "bytes=0-" + (length - 1))
				.exchange((request, response) -> {
					if (response.getStatusCode().is4xxClientError()) {
						return Optional.empty();
					}
					if (!response.getStatusCode().is2xxSuccessful()) {
						throw new RestClientException("Supabase head read failed: " + response.getStatusCode());
					}
					byte[] bytes = response.getBody().readNBytes(length);
					MediaType type = response.getHeaders().getContentType();
					return Optional.of(new StoredObject(bytes, totalSize(response.getHeaders()),
							type == null ? null : type.getType() + "/" + type.getSubtype()));
				});
	}

	/** @return 옮길 객체가 없으면 false */
	public static boolean move(RestClient client, String bucket, String from, String to) {
		return client.post().uri("/object/move").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("bucketId", bucket, "sourceKey", from, "destinationKey", to))
				.exchange((request, response) -> {
					if (response.getStatusCode().is4xxClientError()) {
						return false;
					}
					if (!response.getStatusCode().is2xxSuccessful()) {
						throw new RestClientException("Supabase move failed: " + response.getStatusCode());
					}
					return true;
				});
	}

	/** 206은 Content-Range의 전체 크기, 200은 Content-Length. 알 수 없으면 크기 초과로 거절되도록 최댓값을 돌려준다. */
	private static long totalSize(HttpHeaders headers) {
		String range = headers.getFirst(HttpHeaders.CONTENT_RANGE);
		try {
			if (range != null) {
				return Long.parseLong(range.substring(range.lastIndexOf('/') + 1).trim());
			}
		} catch (NumberFormatException exception) {
			return Long.MAX_VALUE;
		}
		long length = headers.getContentLength();
		return length >= 0 ? length : Long.MAX_VALUE;
	}

	private record SignedObject(String path, String signedURL) {}

	private record SignedUpload(String url) {}

	private record ListedObject(String name, String id, @JsonProperty("created_at") String createdAt) {}
}
