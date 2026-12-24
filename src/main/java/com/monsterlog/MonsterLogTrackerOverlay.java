package com.monsterlog;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * One line of words that stays on the game screen with your progress, kills, loot and deaths. It sits right on top of the
 * chat box, on the left, and follows it when the window changes size or the chat is closed. Hold Alt and drag to move it,
 * or Alt and right-click to put it back.
 */
class MonsterLogTrackerOverlay extends Overlay
{
	private static final Color DONE = new Color(110, 220, 110);

	// The chat box's width, the longest the line can be. Used when the line has been moved away from the chat box.
	private static final int WIDTH = 519;
	private static final int HEIGHT = 18;
	private static final int EDGE = 8;
	// Between a name and its number, and between one pair and the next.
	private static final int NAME_GAP = 6;
	private static final int PAIR_GAP = 14;

	private final Client client;
	private final MonsterLogConfig config;

	// Replaced as a whole by the plugin, read while drawing. Null when there is no account to show.
	private volatile Stats stats;

	// The finished line, only drawn again when something on it changes. Client thread only.
	private BufferedImage image;
	private Stats imageStats;
	private boolean imageDeaths;
	private int imageRoom;

	@Inject
	MonsterLogTrackerOverlay(Client client, MonsterLogConfig config)
	{
		this.client = client;
		this.config = config;
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.UNDER_WIDGETS);
	}

	/** The numbers to show, or null to show nothing. */
	void setStats(Stats stats)
	{
		this.stats = stats;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Stats now = stats;

		if (now == null || !config.showTracker())
		{
			return null;
		}

		boolean resized = client.isResized();
		int width = resized ? WIDTH : client.getViewportWidth();

		// Unless the player has moved it, it goes on top of the chat box.
		if (getPreferredLocation() == null)
		{
			Rectangle spot = aboveChatBox(resized);

			if (spot == null)
			{
				return null;
			}

			Rectangle bounds = getBounds();
			g.translate(spot.x - bounds.x, spot.y - bounds.y);
			bounds.setLocation(spot.x, spot.y);
			width = spot.width;
		}

		boolean showDeaths = config.showDeaths();

		if (image == null || imageStats != now || imageDeaths != showDeaths || imageRoom != width)
		{
			image = paint(now, width, showDeaths);
			imageStats = now;
			imageDeaths = showDeaths;
			imageRoom = width;
		}

		g.drawImage(image, 0, 0, null);
		return new Dimension(image.getWidth(), HEIGHT);
	}

	/** Where the line goes to sit on top of the chat box, or null while there is no chat box on screen. */
	private Rectangle aboveChatBox(boolean resized)
	{
		int id = !resized ? InterfaceID.Toplevel.CHAT_CONTAINER
			: client.getTopLevelInterfaceId() == InterfaceID.TOPLEVEL_PRE_EOC ? InterfaceID.ToplevelPreEoc.CHAT_CONTAINER
			: InterfaceID.ToplevelOsrsStretch.CHAT_CONTAINER;
		Widget container = client.getWidget(id);

		if (container == null || container.isHidden())
		{
			return null;
		}

		Rectangle chat = container.getBounds();

		if (chat == null || chat.width <= 0)
		{
			return null;
		}

		int top = chat.y;
		Widget messages = client.getWidget(InterfaceID.Chatbox.CHATAREA);

		// With the chat closed only its row of buttons is left, so the line drops down onto them.
		if (messages != null && messages.isSelfHidden())
		{
			top += messages.getBounds().height;
		}

		int x = chat.x;
		int width = chat.width;

		// In the fixed layout only the game view can be drawn on, and it is a little narrower than the chat box.
		if (!resized)
		{
			x = client.getViewportXOffset();
			width = client.getViewportWidth();
			top = Math.min(top, client.getViewportYOffset() + client.getViewportHeight());
		}

		return new Rectangle(x, Math.max(0, top - HEIGHT), width, HEIGHT);
	}

	/** Draws the whole line, on nothing, so the game shows behind the words. It is only as wide as its words. */
	static BufferedImage paint(Stats stats, int room, boolean showDeaths)
	{
		Font nameFont = FontManager.getRunescapeFont();
		Font valueFont = FontManager.getRunescapeBoldFont();
		Graphics2D measure = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		FontMetrics nameMetrics = measure.getFontMetrics(nameFont);
		FontMetrics valueMetrics = measure.getFontMetrics(valueFont);
		measure.dispose();
		NumberFormat format = NumberFormat.getIntegerInstance();

		String[] names = {"Log", "Kills", "Loot", "Deaths"};
		String[] values = {
			format.format(stats.done) + " / " + format.format(stats.total)
				+ " (" + MonsterLogPanel.ProgressBar.percent(stats.done, stats.total) + ")",
			format.format(stats.kills),
			MonsterLogPanel.gp(stats.loot),
			format.format(stats.deaths)
		};
		Color[] colors = {DONE, OsrsStyle.WHITE, OsrsStyle.ORANGE, OsrsStyle.RED};
		int count = showDeaths ? 4 : 3;
		int width = lineWidth(nameMetrics, valueMetrics, names, values, count);

		// A very big loot total is written short (10.5M gp) when the full one would make the line longer than the chat box.
		if (width > room)
		{
			values[2] = MonsterLogWindow.shortGp(stats.loot);
			width = Math.min(room, lineWidth(nameMetrics, valueMetrics, names, values, count));
		}

		BufferedImage image = new BufferedImage(width, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		int x = EDGE;
		int y = HEIGHT - 4;

		for (int i = 0; i < count; i++)
		{
			text(g, nameFont, OsrsStyle.TEXT, names[i], x, y);
			x += nameMetrics.stringWidth(names[i]) + NAME_GAP;
			text(g, valueFont, colors[i], values[i], x, y);
			x += valueMetrics.stringWidth(values[i]) + PAIR_GAP;
		}

		g.dispose();
		return image;
	}

	/** How wide the whole line is, with the space at both ends. */
	private static int lineWidth(FontMetrics nameMetrics, FontMetrics valueMetrics, String[] names, String[] values, int count)
	{
		int width = 2 * EDGE + PAIR_GAP * (count - 1);

		for (int i = 0; i < count; i++)
		{
			width += nameMetrics.stringWidth(names[i]) + NAME_GAP + valueMetrics.stringWidth(values[i]);
		}

		return width;
	}

	private static void text(Graphics2D g, Font font, Color color, String text, int x, int y)
	{
		g.setFont(font);
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(color);
		g.drawString(text, x, y);
	}

	/** The numbers on the line. */
	static final class Stats
	{
		private final int done;
		private final int total;
		private final long kills;
		private final long loot;
		private final long deaths;

		Stats(int done, int total, long kills, long loot, long deaths)
		{
			this.done = done;
			this.total = total;
			this.kills = kills;
			this.loot = loot;
			this.deaths = deaths;
		}
	}
}
