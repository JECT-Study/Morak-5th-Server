package com.morak.common.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.morak.common.image.UploadedImages;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class DirectUploadsTest {

	private static final String OWNER = "users/7";

	@Test
	void acceptsOnlyTheOwnersTemporaryKey() {
		String key = DirectUploads.newKey(OWNER);
		String uuid = key.substring(key.lastIndexOf('/') + 1);

		assertEquals(Optional.of(uuid), DirectUploads.uuidOf(key, OWNER));
		assertEquals(Optional.empty(), DirectUploads.uuidOf(key, "users/8"));
		assertEquals(Optional.empty(), DirectUploads.uuidOf(key, "users/70"));
		assertEquals(Optional.empty(), DirectUploads.uuidOf("tmp/users/7/../8/" + uuid, OWNER));
		assertEquals(Optional.empty(), DirectUploads.uuidOf("users/7/" + uuid, OWNER));
		assertEquals(Optional.empty(), DirectUploads.uuidOf(null, OWNER));
	}

	@Test
	void decodesALargePhotoAndStillRejectsACorruptOne() throws Exception {
		byte[] jpeg = image("jpg", 3000, 2000);
		assertEquals("image/jpeg", UploadedImages.validate(jpeg));
		// 끝이 잘린 사진은 줄여서 디코딩해도 끝까지 읽으므로 거절된다.
		assertThrows(UploadedImages.InvalidImageException.class,
				() -> UploadedImages.validate(Arrays.copyOf(jpeg, jpeg.length / 2)));
	}

	@Test
	void rejectsPhotoOverThePixelLimitBeforeDecoding() {
		assertThrows(UploadedImages.InvalidImageException.class, () -> UploadedImages.validate(pngHeader(10_000, 10_000)));
	}

	@Test
	void movesAValidUpload() throws Exception {
		var storage = new FakeStorage(image("png", 4, 4), "image/png");

		assertEquals("image/png", DirectUploads.accept(storage, "tmp/a", "a"));

		assertEquals(List.of("move tmp/a a"), storage.calls);
	}

	@Test
	void rejectsAndDeletesUploadsThatAreTooLargeOrNotWhatTheyClaim() throws Exception {
		var tooLarge = new FakeStorage(image("png", 4, 4), "image/png", UploadedImages.MAX_IMAGE_BYTES + 1L);
		assertThrows(DirectUploads.ImageTooLargeException.class, () -> DirectUploads.accept(tooLarge, "tmp/a", "a"));
		assertEquals(List.of("delete tmp/a"), tooLarge.calls);

		var html = new FakeStorage("<html><script>".getBytes(StandardCharsets.UTF_8), "image/png");
		assertThrows(UploadedImages.InvalidImageException.class, () -> DirectUploads.accept(html, "tmp/a", "a"));
		assertEquals(List.of("delete tmp/a"), html.calls);

		var mislabeled = new FakeStorage(image("png", 4, 4), "text/html");
		assertThrows(UploadedImages.InvalidImageException.class, () -> DirectUploads.accept(mislabeled, "tmp/a", "a"));
		assertEquals(List.of("delete tmp/a"), mislabeled.calls);
	}

	@Test
	void rejectsMissingOrAlreadyMovedUpload() throws Exception {
		var missing = new FakeStorage(null, null);
		assertThrows(UploadedImages.InvalidImageException.class, () -> DirectUploads.accept(missing, "tmp/a", "a"));

		var moved = new FakeStorage(image("png", 4, 4), "image/png");
		moved.moves = false;
		assertThrows(UploadedImages.InvalidImageException.class, () -> DirectUploads.accept(moved, "tmp/a", "a"));
	}

	private static byte[] image(String format, int width, int height) throws Exception {
		var output = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output);
		return output.toByteArray();
	}

	/** 시그니처와 IHDR만 있는 PNG 앞부분. */
	private static byte[] pngHeader(int width, int height) {
		ByteBuffer ihdr = ByteBuffer.allocate(17).put("IHDR".getBytes(StandardCharsets.US_ASCII))
				.putInt(width).putInt(height).put(new byte[] {8, 2, 0, 0, 0});
		var crc = new CRC32();
		crc.update(ihdr.array());
		return ByteBuffer.allocate(33).put(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})
				.putInt(13).put(ihdr.array()).putInt((int) crc.getValue()).array();
	}

	private static class FakeStorage implements DirectUploadStorage {
		private final StoredObject head;
		private final List<String> calls = new ArrayList<>();
		private boolean moves = true;

		FakeStorage(byte[] bytes, String contentType) {
			this(bytes, contentType, bytes == null ? 0 : bytes.length);
		}

		FakeStorage(byte[] bytes, String contentType, long size) {
			this.head = bytes == null ? null : new StoredObject(bytes, size, contentType);
		}

		@Override
		public String signUpload(String key) {
			return "https://storage/" + key;
		}

		@Override
		public Optional<StoredObject> read(String key) {
			return Optional.ofNullable(head);
		}

		@Override
		public boolean move(String from, String to) {
			calls.add("move " + from + " " + to);
			return moves;
		}

		@Override
		public void delete(String key) {
			calls.add("delete " + key);
		}

		@Override
		public int deleteTemporaryBefore(Instant cutoff) {
			return 0;
		}
	}

}
