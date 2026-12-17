package com.morak.feature.challenge.infrastructure.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.morak.common.storage.DirectUploads;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.LinkedBlockingQueue;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class SupabaseChallengeCoverStorageTest {

	@Test
	void uploadsSignsAndDeletesThroughStorageHttpApi() throws Exception {
		String key = "challenges/test-cover";
		byte[] image = {1, 2, 3};
		var requests = new LinkedBlockingQueue<StorageRequest>();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/storage/v1/", exchange -> {
			try (exchange) {
				var headers = exchange.getRequestHeaders();
				String path = exchange.getRequestURI().getPath();
				requests.add(new StorageRequest(exchange.getRequestMethod(), path, headers.getFirst("apikey"),
						headers.getFirst("Content-Type"), headers.getFirst("x-upsert"), exchange.getRequestBody().readAllBytes()));
				if (path.equals("/storage/v1/object/sign/covers")) {
					byte[] result = """
							[{"path":"challenges/test-cover","signedURL":"/object/sign/covers/challenges/test-cover?token=test"}]
							""".getBytes(StandardCharsets.UTF_8);
					exchange.getResponseHeaders().set("Content-Type", "application/json");
					exchange.sendResponseHeaders(200, result.length);
					exchange.getResponseBody().write(result);
				} else {
					exchange.sendResponseHeaders(200, -1);
				}
			}
		});
		server.start();

		try {
			String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
			var storage = new SupabaseChallengeCoverStorage(baseUrl, "sb_secret_test", "covers");
			storage.upload(key, image, "image/png");
			assertEquals(Map.of(key, baseUrl + "/storage/v1/object/sign/covers/" + key + "?token=test"),
					storage.signDownloads(List.of(key)));
			storage.delete(key);

			var upload = requests.remove();
			assertEquals("POST", upload.method());
			assertEquals("/storage/v1/object/covers/" + key, upload.path());
			assertEquals("sb_secret_test", upload.apiKey());
			assertEquals("image/png", upload.contentType());
			assertEquals("false", upload.upsert());
			assertArrayEquals(image, upload.body());

			var mapper = new ObjectMapper();
			var sign = requests.remove();
			assertEquals("POST", sign.method());
			assertEquals("/storage/v1/object/sign/covers", sign.path());
			assertEquals(key, mapper.readTree(sign.body()).path("paths").get(0).asString());

			var delete = requests.remove();
			assertEquals("DELETE", delete.method());
			assertEquals("/storage/v1/object/covers", delete.path());
			assertEquals(key, mapper.readTree(delete.body()).path("prefixes").get(0).asString());
		} finally {
			server.stop(0);
		}
	}

	@Test
	void signsReadsHeadAndMovesDirectUploads() throws Exception {
		var requests = new LinkedBlockingQueue<StorageRequest>();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/storage/v1/", exchange -> {
			try (exchange) {
				var headers = exchange.getRequestHeaders();
				String path = exchange.getRequestURI().getPath();
				requests.add(new StorageRequest(exchange.getRequestMethod(), path, headers.getFirst("apikey"),
						headers.getFirst("Range"), null, exchange.getRequestBody().readAllBytes()));
				switch (path) {
					case "/storage/v1/object/upload/sign/covers/tmp/challenges/1/u" -> {
						byte[] result = """
								{"url":"/object/upload/sign/covers/tmp/challenges/1/u?token=t"}
								""".getBytes(StandardCharsets.UTF_8);
						exchange.getResponseHeaders().set("Content-Type", "application/json");
						exchange.sendResponseHeaders(200, result.length);
						exchange.getResponseBody().write(result);
					}
					case "/storage/v1/object/authenticated/covers/tmp/challenges/1/u" -> {
						exchange.getResponseHeaders().set("Content-Type", "image/png");
						exchange.getResponseHeaders().set("Content-Range", "bytes 0-2/9000");
						exchange.sendResponseHeaders(206, 3);
						exchange.getResponseBody().write(new byte[] {1, 2, 3});
					}
					case "/storage/v1/object/move" -> exchange.sendResponseHeaders(200, -1);
					default -> exchange.sendResponseHeaders(400, -1);
				}
			}
		});
		server.start();

		try {
			String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
			var storage = new SupabaseChallengeCoverStorage(baseUrl, "sb_secret_test", "covers");

			assertEquals(baseUrl + "/storage/v1/object/upload/sign/covers/tmp/challenges/1/u?token=t",
					storage.signUpload("tmp/challenges/1/u"));
			var head = storage.read("tmp/challenges/1/u").orElseThrow();
			assertArrayEquals(new byte[] {1, 2, 3}, head.bytes());
			assertEquals(9000, head.size());
			assertEquals("image/png", head.contentType());
			assertEquals(Optional.empty(), storage.read("tmp/challenges/1/missing"));
			assertTrue(storage.move("tmp/challenges/1/u", "challenges/u"));

			assertEquals("POST", requests.remove().method());
			var read = requests.remove();
			assertEquals("GET", read.method());
			assertEquals("sb_secret_test", read.apiKey());
			assertEquals("bytes=0-" + (DirectUploads.READ_LIMIT - 1), read.contentType());
			requests.remove();
			var move = new ObjectMapper().readTree(requests.remove().body());
			assertEquals("covers", move.path("bucketId").asString());
			assertEquals("tmp/challenges/1/u", move.path("sourceKey").asString());
			assertEquals("challenges/u", move.path("destinationKey").asString());
		} finally {
			server.stop(0);
		}
	}

	@Test
	void deletesTemporaryUploadsOlderThanTheCutoffInNestedFolders() throws Exception {
		var deleted = new LinkedBlockingQueue<byte[]>();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/storage/v1/", exchange -> {
			try (exchange) {
				byte[] body = exchange.getRequestBody().readAllBytes();
				String result = "[]";
				if (exchange.getRequestMethod().equals("DELETE")) {
					deleted.add(body);
				} else {
					String prefix = new ObjectMapper().readTree(body).path("prefix").asString();
					result = switch (prefix) {
						case "tmp" -> "[{\"name\":\"challenges\",\"id\":null}]";
						case "tmp/challenges" -> "[{\"name\":\"7\",\"id\":null}]";
						case "tmp/challenges/7" -> """
								[{"name":"old","id":"1","created_at":"2026-12-15T00:00:00.000Z"},
								{"name":"new","id":"2","created_at":"2026-12-17T00:00:00.000Z"}]
								""";
						default -> "[]";
					};
				}
				byte[] bytes = result.getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, bytes.length);
				exchange.getResponseBody().write(bytes);
			}
		});
		server.start();

		try {
			var storage = new SupabaseChallengeCoverStorage(
					"http://127.0.0.1:" + server.getAddress().getPort(), "sb_secret_test", "covers");

			assertEquals(1, storage.deleteTemporaryBefore(java.time.Instant.parse("2026-12-16T00:00:00Z")));

			var prefixes = new ObjectMapper().readTree(deleted.remove()).path("prefixes");
			assertEquals(1, prefixes.size());
			assertEquals("tmp/challenges/7/old", prefixes.get(0).asString());
		} finally {
			server.stop(0);
		}
	}

	private record StorageRequest(String method, String path, String apiKey, String contentType, String upsert, byte[] body) {}
}
