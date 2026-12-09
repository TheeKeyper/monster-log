package com.monsterlog;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * The 20 trophy ranks. A rank is earned when the share of the list you have done reaches its
 * percent. A rank, once earned, is kept: the plugin saves the highest one reached.
 * "(t)" means gold trim.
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

	// All 20 trophy pictures side by side in one file, 64 x 46 each.
	private static final int IMAGE_WIDTH = 64;
	private static final int IMAGE_HEIGHT = 46;
	private static BufferedImage SHEET;
	private static boolean sheetTried = false;

	private static final BufferedImage[] EARNED = new BufferedImage[COUNT];
	private static final BufferedImage[] LOCKED = new BufferedImage[COUNT];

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

	/** How many monsters have to be done to earn this rank. */
	static int monstersNeeded(int rank, int total)
	{
		return (int) Math.ceil(PERCENTS[rank] * (double) total / 100.0);
	}

	/** Keeps a saved number inside the valid range (a damaged setting becomes the starting rank). */
	static int clamp(int rank)
	{
		return Math.max(0, Math.min(COUNT - 1, rank));
	}

	static boolean isThirdAge(int rank)
	{
		return rank == COUNT - 1;
	}

	/** The trophy and ribbon picture (64 x 46). Null if the picture is missing. */
	static BufferedImage image(int rank, boolean locked)
	{
		int index = clamp(rank);

		synchronized (EARNED)
		{
			if (SHEET == null && !sheetTried)
			{
				sheetTried = true;

				try (InputStream in = Rank.class.getResourceAsStream("monsterlog_ranks.png"))
				{
					if (in != null)
					{
						SHEET = ImageIO.read(in);
					}
				}
				catch (IOException e)
				{
					// Leave it null; callers just skip drawing the picture.
				}
			}

			if (SHEET == null)
			{
				return null;
			}

			if (EARNED[index] == null)
			{
				EARNED[index] = SHEET.getSubimage(index * IMAGE_WIDTH, 0, IMAGE_WIDTH, IMAGE_HEIGHT);
			}

			if (!locked)
			{
				return EARNED[index];
			}

			if (LOCKED[index] == null)
			{
				LOCKED[index] = greyOut(EARNED[index]);
			}

			return LOCKED[index];
		}
	}

	/** The dark grey "not earned yet" version of a picture. */
	private static BufferedImage greyOut(BufferedImage source)
	{
		BufferedImage out = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);

		for (int y = 0; y < source.getHeight(); y++)
		{
			for (int x = 0; x < source.getWidth(); x++)
			{
				int argb = source.getRGB(x, y);

				if ((argb >>> 24) == 0)
				{
					continue;
				}

				int r = (argb >> 16) & 0xFF;
				int g = (argb >> 8) & 0xFF;
				int b = argb & 0xFF;
				int light = (int) (0.3 * r + 0.59 * g + 0.11 * b);
				int v = (int) (light * 0.38) + 14;
				out.setRGB(x, y, 0xFF000000 | (v << 16) | (v << 8) | v);
			}
		}

		return out;
	}

	/** A soft pale glow behind the Third Age trophy. */
	static void paintGlow(Graphics2D g2, int centerX, int centerY, int radius)
	{
		Graphics2D g = (Graphics2D) g2.create();
		g.setPaint(new RadialGradientPaint(centerX, centerY, radius,
			new float[]{0f, 1f},
			new Color[]{new Color(235, 232, 255, 95), new Color(235, 232, 255, 0)}));
		g.fillRect(centerX - radius, centerY - radius, radius * 2, radius * 2);
		g.dispose();
	}
}
