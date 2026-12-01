package com.morak.feature.medal.infrastructure.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class SupabaseMedalIconUrlsTest {

	@Test
	void buildsPublicUrlFromProjectBucketAndKey() {
		SupabaseMedalIconUrls urls = new SupabaseMedalIconUrls("https://abc.supabase.co/", "medals", "");

		assertEquals("https://abc.supabase.co/storage/v1/object/public/medals/completion-1.png",
				urls.urlOf("completion-1.png"));
	}

	@Test
	void putsFolderBetweenBucketAndKey() {
		SupabaseMedalIconUrls urls = new SupabaseMedalIconUrls("https://abc.supabase.co", "public-assets", "/medals/");

		assertEquals("https://abc.supabase.co/storage/v1/object/public/public-assets/medals/completion-1.png",
				urls.urlOf("completion-1.png"));
	}

	@Test
	void returnsNullWithoutKeyOrStorageSettings() {
		assertNull(new SupabaseMedalIconUrls("https://abc.supabase.co", "medals", "").urlOf(null));
		assertNull(new SupabaseMedalIconUrls("https://abc.supabase.co", "medals", "").urlOf(" "));
		assertNull(new SupabaseMedalIconUrls("https://abc.supabase.co", "", "medals").urlOf("completion-1.png"));
		assertNull(new SupabaseMedalIconUrls("", "medals", "medals").urlOf("completion-1.png"));
	}
}
