package dev.spritestream.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Compares mod version strings the way Fabric's semantic versions do, without needing either loader:
 * {@code 1.12.3+mc26.4} is {@code 1.12.3} (build metadata after '+' is ignored), and a pre-release
 * ({@code 1.12.0-beta.1}) sorts before its release. {@code "1.12.0-"} is the lowest possible 1.12.0 pre-release,
 * so "at least 1.12.0-" also accepts 1.12.0 betas.
 */
public final class ModVersion implements Comparable<ModVersion> {
	private final int[] core;
	private final List<String> pre;
	private final boolean isPre;
	private final String text;

	private ModVersion(final int[] core, final List<String> pre, final boolean isPre, final String text) {
		this.core = core;
		this.pre = pre;
		this.isPre = isPre;
		this.text = text;
	}

	/** Parses leniently: anything that is not a number in the core counts as 0. */
	public static ModVersion parse(final String version) {
		String text = version.trim();
		String body = text;
		int plus = body.indexOf('+');
		if (plus >= 0) {
			body = body.substring(0, plus);
		}
		String preText = null;
		int dash = body.indexOf('-');
		if (dash >= 0) {
			preText = body.substring(dash + 1);
			body = body.substring(0, dash);
		}
		String[] parts = body.split("\\.");
		int[] core = new int[parts.length];
		for (int i = 0; i < parts.length; i++) {
			core[i] = leadingNumber(parts[i]);
		}
		List<String> pre = new ArrayList<>();
		if (preText != null && !preText.isEmpty()) {
			for (String part : preText.split("\\.")) {
				pre.add(part.toLowerCase(Locale.ROOT));
			}
		}
		return new ModVersion(core, pre, preText != null, text);
	}

	private static int leadingNumber(final String part) {
		int end = 0;
		while (end < part.length() && Character.isDigit(part.charAt(end))) {
			end++;
		}
		if (end == 0) {
			return 0;
		}
		try {
			return Integer.parseInt(part.substring(0, end));
		} catch (NumberFormatException e) {
			return Integer.MAX_VALUE;
		}
	}

	public boolean atLeast(final String minimum) {
		return this.compareTo(parse(minimum)) >= 0;
	}

	@Override
	public int compareTo(final ModVersion other) {
		int length = Math.max(this.core.length, other.core.length);
		for (int i = 0; i < length; i++) {
			int a = i < this.core.length ? this.core[i] : 0;
			int b = i < other.core.length ? other.core[i] : 0;
			if (a != b) {
				return Integer.compare(a, b);
			}
		}
		if (this.isPre != other.isPre) {
			return this.isPre ? -1 : 1;
		}
		int parts = Math.max(this.pre.size(), other.pre.size());
		for (int i = 0; i < parts; i++) {
			if (i >= this.pre.size()) {
				return -1;
			}
			if (i >= other.pre.size()) {
				return 1;
			}
			int c = comparePart(this.pre.get(i), other.pre.get(i));
			if (c != 0) {
				return c;
			}
		}
		return 0;
	}

	private static int comparePart(final String a, final String b) {
		boolean numA = !a.isEmpty() && a.chars().allMatch(Character::isDigit);
		boolean numB = !b.isEmpty() && b.chars().allMatch(Character::isDigit);
		if (numA && numB) {
			return Long.compare(Long.parseLong(a), Long.parseLong(b));
		}
		if (numA != numB) {
			return numA ? -1 : 1;
		}
		return a.compareTo(b);
	}

	@Override
	public String toString() {
		return this.text;
	}
}
