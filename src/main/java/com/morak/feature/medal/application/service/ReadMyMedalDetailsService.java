package com.morak.feature.medal.application.service;

import com.morak.feature.medal.application.dto.MyMedalDetailsResult;
import com.morak.feature.medal.application.port.out.MedalIconUrls;
import com.morak.feature.medal.application.port.out.UserMedalStore;
import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.repository.MedalRepository;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 메달 상세 화면: 전체 메달 25개와 내가 받았는지(위키 §4.1 "전체 메달 화면은 25개를 레벨별로 모두 보여 준다").
 * 받지 못한 메달은 화면에서 잠금으로 가린다.
 */
@Service
public class ReadMyMedalDetailsService {

	private static final Comparator<Medal> DISPLAY_ORDER = Comparator.comparing(Medal::getCategory)
			.thenComparingInt(Medal::getLevel);

	private final MedalRepository medals;
	private final UserMedalStore userMedals;
	private final MedalIconUrls iconUrls;

	public ReadMyMedalDetailsService(MedalRepository medals, UserMedalStore userMedals, MedalIconUrls iconUrls) {
		this.medals = medals;
		this.userMedals = userMedals;
		this.iconUrls = iconUrls;
	}

	@Transactional(readOnly = true)
	public MyMedalDetailsResult read(long userId) {
		Map<Long, Instant> earnedAt = userMedals.findEarnedAt(userId);
		List<MyMedalDetailsResult.Item> items = medals.findAll().stream()
				.sorted(DISPLAY_ORDER)
				.map(medal -> toItem(medal, earnedAt.get(medal.getId())))
				.toList();
		int earnedCount = (int) items.stream().filter(MyMedalDetailsResult.Item::earned).count();
		return new MyMedalDetailsResult(earnedCount, items);
	}

	private MyMedalDetailsResult.Item toItem(Medal medal, Instant earnedAt) {
		return new MyMedalDetailsResult.Item(medal.getCode(), medal.getCategory(), medal.getLevel(),
				medal.getThreshold(), medal.getName(), medal.getDescription(), iconUrls.urlOf(medal.getIconKey()),
				earnedAt != null, earnedAt);
	}
}
