package com.monsterlog;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/**
 * Draws the new-entry banner in the style of the in-game collection log
 * popup: a stone frame with corner plates, a title bar reading "Monster log",
 * and a body with "New Entry:" in orange above the monster's name in white.
 * Kept free of RuneLite classes so it can be test-rendered on its own.
 */
final class BannerPainter
{
	static final String TITLE = "Monster log";
	static final String SUBTITLE = "New Entry:";

	private static final Color ORANGE = new Color(255, 152, 31);
	private static final Color WHITE = Color.WHITE;

	private static final Color FRAME = new Color(88, 83, 70);
	private static final Color FRAME_LIGHT = new Color(120, 114, 98);
	private static final Color FRAME_DARK = new Color(50, 46, 38);
	private static final Color OUTLINE = new Color(28, 25, 20);
	private static final Color PANEL = new Color(63, 54, 42);
	private static final Color PANEL_EDGE = new Color(30, 24, 18);
	private static final Color PLATE = new Color(124, 118, 104);

	private static final int MIN_WIDTH = 190;
	private static final int HEIGHT = 112;
	private static final int INSET = 7;
	private static final int TITLE_HEIGHT = 30;
	private static final int GAP = 4;
	private static final int PLATE_SIZE = 13;

	private BannerPainter()
	{
	}

	/** Paints with its top-left corner at (0, 0) and returns the size used. */
	static Dimension paint(Graphics2D g, String name, Font titleFont, Font bodyFont, float alpha)
	{
		return paint(g, name, titleFont, bodyFont, alpha, null, SUBTITLE);
	}

	/**
	 * Same banner with a picture on the left of the body and a different first line.
	 * The new-rank banner uses this with the rank's trophy and "New Rank:".
	 */
	static Dimension paint(Graphics2D g, String name, Font titleFont, Font bodyFont, float alpha,
		BufferedImage icon, String subtitle)
	{
		FontMetrics titleMetrics = g.getFontMetrics(titleFont);
		FontMetrics bodyMetrics = g.getFontMetrics(bodyFont);

		int iconSpace = icon == null ? 0 : icon.getWidth() + 8;
		int textWidth = Math.max(bodyMetrics.stringWidth(name), bodyMetrics.stringWidth(subtitle));
		int width = Math.max(MIN_WIDTH, textWidth + iconSpace + 56);
		int height = HEIGHT;

		Composite original = g.getComposite();
		g.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, Math.max(0f, alpha))));

		drawFrame(g, width, height);

		int boxX = INSET;
		int boxW = width - INSET * 2;
		int titleY = INSET;
		int bodyY = INSET + TITLE_HEIGHT + GAP;
		int bodyH = height - bodyY - INSET;

		drawPanel(g, boxX, titleY, boxW, TITLE_HEIGHT);
		drawPanel(g, boxX, bodyY, boxW, bodyH);

		drawPlates(g, width, height);

		drawCentered(g, titleFont, titleMetrics, TITLE, width / 2, titleY + TITLE_HEIGHT / 2, ORANGE);
		// With a picture, the words are centered in the space to its right.
		int textCenter = width / 2;

		if (icon != null)
		{
			int iconX = boxX + 10;
			g.drawImage(icon, iconX, bodyY + (bodyH - icon.getHeight()) / 2, null);
			int textLeft = iconX + icon.getWidth() + 4;
			textCenter = textLeft + (boxX + boxW - textLeft) / 2;
		}

		drawCentered(g, bodyFont, bodyMetrics, subtitle, textCenter, bodyY + (int) (bodyH * 0.30), ORANGE);
		drawCentered(g, bodyFont, bodyMetrics, name, textCenter, bodyY + (int) (bodyH * 0.72), WHITE);

		g.setComposite(original);

		return new Dimension(width, height);
	}

	private static void drawFrame(Graphics2D g, int w, int h)
	{
		g.setColor(FRAME);
		g.fillRect(0, 0, w, h);

		// Light speckles for a stone look. Fixed seed so it doesn't shimmer.
		Random random = new Random(7);
		for (int i = 0; i < w * h / 40; i++)
		{
			int x = random.nextInt(w);
			int y = random.nextInt(h);
			g.setColor(random.nextBoolean()
				? new Color(255, 255, 255, 22)
				: new Color(0, 0, 0, 34));
			g.fillRect(x, y, 2, 1);
		}

		// Bevel: light on the top and left, dark on the bottom and right.
		g.setColor(FRAME_LIGHT);
		g.fillRect(1, 1, w - 2, 2);
		g.fillRect(1, 1, 2, h - 2);
		g.setColor(FRAME_DARK);
		g.fillRect(1, h - 3, w - 2, 2);
		g.fillRect(w - 3, 1, 2, h - 2);

		g.setColor(OUTLINE);
		g.drawRect(0, 0, w - 1, h - 1);
	}

	private static void drawPanel(Graphics2D g, int x, int y, int w, int h)
	{
		g.setColor(PANEL);
		g.fillRect(x, y, w, h);

		// Dark inset edge on top/left, lighter lip on bottom/right.
		g.setColor(PANEL_EDGE);
		g.fillRect(x, y, w, 2);
		g.fillRect(x, y, 2, h);
		g.setColor(FRAME_LIGHT);
		g.fillRect(x, y + h - 1, w, 1);
		g.fillRect(x + w - 1, y, 1, h);
		g.setColor(OUTLINE);
		g.drawRect(x - 1, y - 1, w + 1, h + 1);
	}

	private static void drawPlates(Graphics2D g, int w, int h)
	{
		int s = PLATE_SIZE;
		drawPlate(g, 0, 0, s, false, false);
		drawPlate(g, w - s, 0, s, true, false);
		drawPlate(g, 0, h - s, s, false, true);
		drawPlate(g, w - s, h - s, s, true, true);
	}

	private static void drawPlate(Graphics2D g, int x, int y, int s, boolean right, boolean bottom)
	{
		g.setColor(PLATE);
		g.fillRect(x, y, s, s);
		g.setColor(FRAME_LIGHT);
		g.fillRect(x + 1, y + 1, s - 2, 1);
		g.fillRect(x + 1, y + 1, 1, s - 2);
		g.setColor(FRAME_DARK);
		g.fillRect(x + 1, y + s - 2, s - 2, 1);
		g.fillRect(x + s - 2, y + 1, 1, s - 2);
		g.setColor(OUTLINE);
		g.drawRect(x, y, s - 1, s - 1);

		// Diagonal notch pointing at the corner.
		int x1 = right ? x + s - 3 : x + 2;
		int x2 = right ? x + 2 : x + s - 3;
		int y1 = bottom ? y + s - 3 : y + 2;
		int y2 = bottom ? y + 2 : y + s - 3;
		g.setColor(FRAME_DARK);
		g.drawLine(x1, y1, x2, y2);
	}

	private static void drawCentered(Graphics2D g, Font font, FontMetrics metrics, String text,
		int centerX, int centerY, Color color)
	{
		int x = centerX - metrics.stringWidth(text) / 2;
		int y = centerY + (metrics.getAscent() - metrics.getDescent()) / 2;

		g.setFont(font);
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(color);
		g.drawString(text, x, y);
	}
}
