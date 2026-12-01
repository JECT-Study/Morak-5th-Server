package com.morak.feature.medal.application.service;

import com.morak.feature.medal.application.port.out.MedalProgressReader;
import com.morak.feature.medal.application.port.out.UserMedalStore;
import com.morak.feature.medal.domain.entity.Medal;
import com.morak.feature.medal.domain.entity.MedalCategory;
import com.morak.feature.medal.domain.policy.MedalAward;
import com.morak.feature.medal.domain.repository.MedalRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 메달 지급(위키 §4.1 메달). 누적 횟수를 따로 저장하지 않고(§5 저장하지 않고 계산하는 값) 지급할 때마다 참가·결과·인증에서 다시 세어,
 * 기준에 닿았지만 아직 받지 않은 레벨을 모두 준다. 그래서 메달 기능 이전 실적도 누적에 들어가고, 배포 때 한꺼번에 주지 않고 다음 승인·완주
 * 때 닿은 레벨을 준다.
 *
 * <p>인증 승인·결과 확정이 커밋된 뒤 메달 리스너가 새 트랜잭션에서 부른다. 커밋 뒤에 세므로 같은 사용자의 승인이 동시에 커밋돼도 나중에
 * 커밋된 쪽의 지급은 앞 승인까지 모두 보고 레벨을 놓치지 않는다. 둘 다 같은 레벨을 넣으려 하면 (user_id, medal_id) 유니크가 하나만
 * 남겨 별도 잠금은 없다. 그래서 업무 트랜잭션 안에서 커밋 전에 부르면 안 된다. 동시에 승인된 다른 인증을 보지 못해 레벨을 놓칠 수 있다.
 * 사용자 번호 순, 메달 종류·레벨 순으로 저장해 같은 메달을 기다리는 트랜잭션끼리 교착이 생기지 않는다.
 *
 * <p>TODO(D-50): 커밋 뒤 따로 지급, 같은 메달은 사용자당 한 번((user_id, medal_id) 유니크), 메달을 받게 한 챌린지를 challenge_id로
 * 남기는 것은 제안이다.
 */
@Service
public class AwardMedalsService {

	private static final Logger log = LoggerFactory.getLogger(AwardMedalsService.class);

	/** 결과 확정(정상 종료) 때 주는 종류(위키 §4.1 지급 시점). */
	static final Set<MedalCategory> ON_COMPLETION = EnumSet.of(MedalCategory.COMPLETION,
			MedalCategory.GROUP_COMPLETION, MedalCategory.HOST, MedalCategory.PERFECT_COMPLETION);
	/** 인증 승인(정오 자동 승인 포함) 때 주는 종류. */
	static final Set<MedalCategory> ON_CERTIFICATION = EnumSet.of(MedalCategory.CERTIFICATION);

	private final MedalRepository medals;
	private final UserMedalStore userMedals;
	private final MedalProgressReader progress;

	public AwardMedalsService(MedalRepository medals, UserMedalStore userMedals, MedalProgressReader progress) {
		this.medals = medals;
		this.userMedals = userMedals;
		this.progress = progress;
	}

	/**
	 * 결과 확정(정상 종료)으로 완주한 사람에게 완주·5인 이상 완주·방장·100% 완주 메달을 준다. 완주 처리와 결과 저장이 커밋된 뒤에
	 * 부른다. 호출한 쪽의 트랜잭션에 참여한다.
	 *
	 * @param challengeId 확정한 챌린지. 새로 준 메달의 challenge_id로 남는다
	 * @return 새로 준 메달 수
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public int awardForCompletion(long challengeId, Collection<Long> userIds, Instant now) {
		return award(challengeId, userIds, ON_COMPLETION, now);
	}

	/**
	 * 인증이 승인된 제출자에게 개인 인증 메달을 준다. 승인이 커밋된 뒤에 부른다. 호출한 쪽의 트랜잭션에 참여한다.
	 *
	 * @param challengeId 승인한 인증의 챌린지. 새로 준 메달의 challenge_id로 남는다
	 * @return 새로 준 메달 수
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public int awardForCertification(long challengeId, Collection<Long> userIds, Instant now) {
		return award(challengeId, userIds, ON_CERTIFICATION, now);
	}

	private int award(long challengeId, Collection<Long> userIds, Set<MedalCategory> categories, Instant now) {
		if (userIds.isEmpty()) {
			return 0;
		}
		Set<Long> users = new TreeSet<>(userIds);
		Map<Long, Map<MedalCategory, Integer>> counts = progress.count(users, categories);
		Map<Long, Set<Long>> held = userMedals.findMedalIds(users);
		List<Medal> catalog = medals.findAll();
		int saved = 0;
		for (long userId : users) {
			Map<MedalCategory, Integer> userCounts = counts.getOrDefault(userId, Map.of());
			Map<MedalCategory, Integer> scoped = new EnumMap<>(MedalCategory.class);
			categories.forEach(category -> scoped.put(category, userCounts.getOrDefault(category, 0)));
			for (Medal medal : MedalAward.newlyEarned(catalog, scoped, held.getOrDefault(userId, Set.of()))) {
				if (userMedals.save(userId, medal.getId(), challengeId, now)) {
					saved++;
					log.info("메달 지급: userId={}, medal={}, challengeId={}", userId, medal.getCode(), challengeId);
				}
			}
		}
		return saved;
	}
}
