package com.morak.feature.shop.infrastructure.participation;

import com.morak.feature.participation.application.service.ReadMyRecordService;
import com.morak.feature.shop.application.port.out.ShopStageReader;
import org.springframework.stereotype.Component;

/** 단계 계산은 내 기록과 같은 ReadMyRecordService를 쓴다. */
@Component
class ShopStageReaderAdapter implements ShopStageReader {

	private final ReadMyRecordService records;

	ShopStageReaderAdapter(ReadMyRecordService records) {
		this.records = records;
	}

	@Override
	public Integer morakiStage(long userId) {
		return records.read(userId).morakiStage();
	}
}
