package com.morak.feature.medal.application.service;

import com.morak.feature.medal.application.dto.result.MyMedalsView;
import com.morak.feature.medal.application.dto.result.MyMedalsView.Item;
import com.morak.feature.medal.application.port.out.MedalStore;
import com.morak.feature.medal.application.port.out.MedalStore.MedalRow;
import com.morak.feature.medal.domain.policy.CompletionMedal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 획득 메달 상세. 메달 7종 전부와 내 획득 여부를 돌려준다. */
@Service
public class ReadMyMedalsService {

	private final MedalStore store;

	public ReadMyMedalsService(MedalStore store) {
		this.store = store;
	}

	@Transactional(readOnly = true)
	public MyMedalsView read(long userId) {
		List<Item> items = store.findAllWithEarned(userId).stream()
				.map(ReadMyMedalsService::toItem)
				.flatMap(Optional::stream)
				.sorted(Comparator.comparingInt(Item::requiredCompletedCount))
				.toList();
		int earnedCount = (int) items.stream().filter(Item::earned).count();
		return new MyMedalsView(earnedCount, items);
	}

	/** 코드 정의(CompletionMedal)에 없는 메달 행은 조건을 알 수 없어 뺀다. */
	private static Optional<Item> toItem(MedalRow row) {
		try {
			CompletionMedal medal = CompletionMedal.valueOf(row.code());
			return Optional.of(new Item(row.code(), row.name(), row.description(), row.iconUrl(),
					medal.requiredCompletedCount(), row.earnedAt() != null, row.earnedAt()));
		} catch (IllegalArgumentException unknownCode) {
			return Optional.empty();
		}
	}
}
