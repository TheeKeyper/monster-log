package com.monsterlog;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.inject.Inject;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

/**
 * Shows the new-entry banner (see BannerPainter) at the top of the game
 * screen when a new monster is logged. Banners show one at a time; if
 * several monsters are logged quickly they queue up. Hold Alt and drag to
 * move it.
 */
public class MonsterLogOverlay extends Overlay
{
	private static final int MAX_QUEUED = 5;
	private static final long FADE_IN_MILLIS = 250;
	private static final long FADE_OUT_MILLIS = 600;

	private final MonsterLogConfig config;
	private final Queue<Banner> queue = new ConcurrentLinkedQueue<>();

	// Only touched while rendering.
	private Banner current;
	private long currentStart;

	@Inject
	public MonsterLogOverlay(MonsterLogConfig config)
	{
		this.config = config;
		setPosition(OverlayPosition.TOP_CENTER);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPriority(OverlayPriority.HIGH);
	}

	void show(String name)
	{
		if (queue.size() < MAX_QUEUED)
		{
			queue.add(new Banner(name, -1, null));
		}
	}

	/** Queues a new-rank banner. "onShow" runs when it appears on screen (used to play the sound). */
	void showRank(int rank, Runnable onShow)
	{
		if (queue.size() < MAX_QUEUED)
		{
			queue.add(new Banner(Rank.NAMES[Rank.clamp(rank)], Rank.clamp(rank), onShow));
		}
	}

	void clear()
	{
		queue.clear();
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long now = System.currentTimeMillis();
		long duration = config.bannerSeconds() * 1000L;

		if (current != null && now - currentStart >= duration)
		{
			current = null;
		}

		if (current == null)
		{
			current = queue.poll();
			currentStart = now;

			if (current == null)
			{
				return null;
			}

			if (current.onShow != null)
			{
				current.onShow.run();
			}
		}

		long elapsed = now - currentStart;
		long remaining = duration - elapsed;

		float alpha = 1f;
		if (elapsed < FADE_IN_MILLIS)
		{
			alpha = elapsed / (float) FADE_IN_MILLIS;
		}
		else if (remaining < FADE_OUT_MILLIS)
		{
			alpha = Math.max(0f, remaining / (float) FADE_OUT_MILLIS);
		}

		if (current.rank >= 0)
		{
			return BannerPainter.paint(g, current.name,
				FontManager.getRunescapeBoldFont(), FontManager.getRunescapeFont(), alpha,
				Rank.image(current.rank, false), "New Rank:");
		}

		return BannerPainter.paint(g, current.name,
			FontManager.getRunescapeBoldFont(), FontManager.getRunescapeFont(), alpha);
	}

	/** One banner waiting to be shown: a new monster (rank is -1) or a new rank. */
	private static final class Banner
	{
		final String name;
		final int rank;
		final Runnable onShow;

		Banner(String name, int rank, Runnable onShow)
		{
			this.name = name;
			this.rank = rank;
			this.onShow = onShow;
		}
	}
}
