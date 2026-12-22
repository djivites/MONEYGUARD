package com.moneyguard.friends;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Divides a bill. All the arithmetic of sharing happens here, in exact paise, never in the AI.
 * People with a stated part get exactly that; the rest of the bill is shared equally by everyone
 * else. A paisa that does not divide evenly goes to the first of them (the user, when included).
 */
public final class SplitMath {

	private static final BigDecimal PAISA = new BigDecimal("0.01");

	private SplitMath() {
	}

	/** A friend's part of the bill: {@code exact} when stated, otherwise null for an equal part. */
	public record Part(String friend, BigDecimal exact) {
	}

	/**
	 * @param mine        the user's part, zero when they only paid for others
	 * @param friends     each named friend's part, in the order given
	 * @param unnamed     how many more people shared it without being named ("split 4 ways")
	 * @param unnamedEach the part of each of those
	 */
	public record Shares(BigDecimal mine, Map<String, BigDecimal> friends, int unnamed, BigDecimal unnamedEach) {
	}

	/** Thrown when the parts cannot add up to the bill; the message is shown to the user. */
	public static class DoesNotAddUp extends RuntimeException {

		DoesNotAddUp(String message) {
			super(message);
		}
	}

	/**
	 * @param headcount everyone who shared it, the user included, when a number was said; 0 otherwise
	 */
	public static Shares divide(BigDecimal total, boolean meIncluded, BigDecimal myExact, List<Part> friends,
			int headcount) {
		if (total == null || total.signum() <= 0) {
			throw new DoesNotAddUp("I need the amount of the bill.");
		}
		boolean me = meIncluded || myExact != null;
		int named = friends.size() + (me ? 1 : 0);
		int unnamed = Math.max(0, headcount - named);

		BigDecimal fixed = myExact == null ? BigDecimal.ZERO : myExact;
		int equal = unnamed + (me && myExact == null ? 1 : 0);
		for (Part p : friends) {
			if (p.exact() == null) {
				equal++;
			}
			else {
				fixed = fixed.add(p.exact());
			}
		}
		BigDecimal rest = total.subtract(fixed);
		if (rest.signum() < 0) {
			throw new DoesNotAddUp("The parts add up to more than the bill.");
		}
		if (equal == 0 && rest.signum() != 0) {
			throw new DoesNotAddUp("The parts don't add up to the whole bill.");
		}
		if (equal > 0 && rest.signum() == 0) {
			throw new DoesNotAddUp("The parts already add up to the whole bill, so someone would pay nothing.");
		}

		long restPaise = rest.movePointRight(2).longValueExact();
		long each = equal == 0 ? 0 : restPaise / equal;
		long left = equal == 0 ? 0 : restPaise % equal; // a few paise, given out one by one

		List<Long> extra = new ArrayList<>();
		for (int i = 0; i < equal; i++) {
			extra.add(i < left ? 1L : 0L);
		}
		int next = 0;
		BigDecimal mine = BigDecimal.ZERO;
		if (me) {
			mine = myExact != null ? myExact : paise(each + extra.get(next++));
		}
		Map<String, BigDecimal> parts = new LinkedHashMap<>();
		for (Part p : friends) {
			parts.merge(p.friend(), p.exact() != null ? p.exact() : paise(each + extra.get(next++)), BigDecimal::add);
		}
		return new Shares(mine.setScale(2, RoundingMode.UNNECESSARY), parts, unnamed, paise(each));
	}

	private static BigDecimal paise(long paise) {
		return BigDecimal.valueOf(paise).multiply(PAISA).setScale(2, RoundingMode.UNNECESSARY);
	}
}
