package com.morak.feature.medal.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 메달 종류 (기준 데이터). 행은 Flyway 마이그레이션으로만 넣고 애플리케이션은 읽기만 한다. */
@Entity
@Table(name = "medal")
public class Medal {

	@Id
	private Long id;

	/** 코드에서 참조하는 값. {종류}_{레벨} 형식 (예: COMPLETION_1). */
	@Column(nullable = false, unique = true)
	private String code;

	/** 같은 종류는 레벨과 관계없이 같은 이름이다 (예: 완주의 불꽃). */
	@Column(nullable = false)
	private String name;

	/** 획득 조건 설명 (예: 챌린지 3회 완주). */
	private String description;

	/** 메달 버킷 안의 아이콘 파일 경로. 공개 URL은 MedalIconUrls가 만든다. */
	@Column(name = "icon_key")
	private String iconKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private MedalCategory category;

	/** 1~5. (category, level)이 유니크다. */
	@Column(nullable = false)
	private int level;

	/** 이 레벨을 받는 누적 횟수. */
	@Column(nullable = false)
	private int threshold;

	protected Medal() {}

	public Medal(Long id, String code, String name, String description, String iconKey,
			MedalCategory category, int level, int threshold) {
		this.id = id;
		this.code = code;
		this.name = name;
		this.description = description;
		this.iconKey = iconKey;
		this.category = category;
		this.level = level;
		this.threshold = threshold;
	}

	/** 누적 횟수가 이 레벨의 기준에 닿았는지. */
	public boolean isReachedBy(int count) {
		return count >= threshold;
	}

	public Long getId() { return id; }
	public String getCode() { return code; }
	public String getName() { return name; }
	public String getDescription() { return description; }
	public String getIconKey() { return iconKey; }
	public MedalCategory getCategory() { return category; }
	public int getLevel() { return level; }
	public int getThreshold() { return threshold; }
}
