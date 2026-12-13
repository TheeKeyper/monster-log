package com.monsterlog;

/**
 * Hidden progress ranks. Trophies are no longer shown, but the highest rank reached is still saved
 * so existing save files stay valid. A rank is earned when the share of the list you have done
 * reaches its percent.
 */
final class Rank
{
	static final String[] NAMES = {
		"Cabbage", "Wood",
		"Bronze", "Bronze (t)",
		"Iron", "Iron (t)",
		"Steel", "Steel (t)",
		"Black", "Black (t)",
		"Mithril", "Mithril (t)",
		"Adamant", "Adamant (t)",
		"Rune", "Rune (t)",
		"Dragon", "Dragon (t)",
		"Gilded", "Third Age"
	};

	// Percent of the list that has to be done for each rank (same order as NAMES).
	static final int[] PERCENTS = {
		0, 1,
		2, 3,
		5, 8,
		11, 15,
		19, 24,
		30, 36,
		43, 50,
		58, 66,
		74, 82,
		90, 100
	};

	static final int COUNT = NAMES.length;

	// Ranks are only awarded once the list looks complete. A broken or empty list would
	// otherwise make a few kills look like 100% and hand out trophies that can't be taken back.
	static final int MIN_LIST_FOR_RANKS = 500;

	private Rank()
	{
	}

	/** The highest rank earned with this many monsters done out of the total. */
	static int forProgress(int done, int total)
	{
		if (total <= 0)
		{
			return 0;
		}

		int best = 0;

		for (int i = 0; i < COUNT; i++)
		{
			// done / total >= percent / 100, in whole numbers
			if ((long) done * 100 >= (long) PERCENTS[i] * total)
			{
				best = i;
			}
		}

		return best;
	}

	/** Keeps a saved number inside the valid range (a damaged setting becomes the starting rank). */
	static int clamp(int rank)
	{
		return Math.max(0, Math.min(COUNT - 1, rank));
	}
}
