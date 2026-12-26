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
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * One line of words that stays on the game screen with your progress, kills, loot and deaths. It sits right on top of the
 * chat box, on the left, and follows it when the window changes size or the chat is closed. Hold Alt and drag to move it,
 * or Alt and right-click to put it back.
 *
 * <p>With split private chat on, the game shows private messages in that same spot, so while the line is there they are
 * moved up to sit above it.
 */
class MonsterLogTrackerOverlay extends Overlay
{
	private static final Color DONE = new Color(110, 220, 110);

	// The chat box's width, the longest the line can be. Used when the line has been moved away from the chat box.
	private static final int WIDTH = 519;
	private static final int HEIGHT = 18;
	private static final int EDGE = 8;
	// The game shows up to 5 private messages, 13 pixels each, starting 4 pixels above the chat box.
	private static final int MESSAGES_HEIGHT = 5 * 13 + 4;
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

	// The game's private message area while it is moved up, where it was, and where it was put. Client thread only.
	private Widget messages;
	private int messagesFrom;
	private int messagesTo;
	private int messagesUp;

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
			putMessagesBack();
			return null;
		}

		boolean resized = client.isResized();
		int width = resized ? WIDTH : client.getViewportWidth();
		Rectangle spot = aboveChatBox(resized);
		Rectangle bounds = getBounds();

		// Unless the player has moved it, it goes on top of the chat box.
		if (getPreferredLocation() == null)
		{
			if (spot == null)
			{
				putMessagesBack();
				return null;
			}

			g.translate(spot.x - bounds.x, spot.y - bounds.y);
			bounds.setLocation(spot.x, spot.y);
			width = spot.width;
		}

		// Wherever the line is, private messages go above it if they would run through it.
		int up = spot == null ? 0 : spot.y + HEIGHT - bounds.y;

		if (up > 0 && up < MESSAGES_HEIGHT + HEIGHT && bounds.x < spot.x + spot.width && bounds.x + bounds.width >= spot.x)
		{
			moveMessagesUp(resized, up);
		}
		else
		{
			putMessagesBack();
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

	/**
	 * Moves the game's private messages up by this many pixels. Called every frame, because the game makes a new
	 * message area, or puts it back, when the layout changes.
	 */
	private void moveMessagesUp(boolean resized, int up)
	{
		int id = !resized ? InterfaceID.Toplevel.PM_CONTAINER
			: client.getTopLevelInterfaceId() == InterfaceID.TOPLEVEL_PRE_EOC ? InterfaceID.ToplevelPreEoc.PM_CONTAINER
			: InterfaceID.ToplevelOsrsStretch.PM_CONTAINER;
		Widget area = client.getWidget(id);

		// Already there, unless the line has been dragged to a new spot since.
		if (area != null && area == messages && up == messagesUp && area.getOriginalY() == messagesTo)
		{
			return;
		}

		putMessagesBack();

		if (area == null)
		{
			return;
		}

		int mode = area.getYPositionMode();

		// Measured from the bottom, up is more. Otherwise up is less.
		if (mode != WidgetPositionMode.ABSOLUTE_BOTTOM && mode != WidgetPositionMode.ABSOLUTE_TOP
			&& mode != WidgetPositionMode.ABSOLUTE_CENTER)
		{
			return;
		}

		messages = area;
		messagesFrom = area.getOriginalY();
		messagesTo = mode == WidgetPositionMode.ABSOLUTE_BOTTOM ? messagesFrom + up : messagesFrom - up;
		messagesUp = up;
		area.setOriginalY(messagesTo);
		area.revalidate();
	}

	/** Puts the game's private messages back where they were. Client thread only. */
	void putMessagesBack()
	{
		Widget area = messages;
		messages = null;

		// If the game has moved it since, it is already where the game wants it.
		if (area != null && area.getOriginalY() == messagesTo)
		{
			area.setOriginalY(messagesFrom);
			area.revalidate();
		}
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
		Widget lines = client.getWidget(InterfaceID.Chatbox.CHATAREA);

		// With the chat closed only its row of buttons is left, so the line drops down onto them.
		if (lines != null && lines.isSelfHidden())
		{
			top += lines.getBounds().height;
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
