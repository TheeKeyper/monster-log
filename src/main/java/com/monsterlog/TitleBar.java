package com.monsterlog;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.UIManager;

/**
 * The top of a window: its name in big orange letters, a line carved into the stone, and the tagline or a smaller
 * second name beside it.
 */
final class TitleBar extends JComponent
{
	// Red for what is left, green for what is logged. The red is brighter than the list's, so it stands out on the stone.
	private static final String TAGLINE_RED = "Death keeps count, ";
	private static final String TAGLINE_GREEN = "so should you";
	private static final Color RED = new Color(255, 95, 85);
	private static final Color GREEN = new Color(120, 220, 120);

	private static final Color LINE_DARK = new Color(16, 13, 9);
	private static final Color LINE_LIGHT = new Color(104, 93, 73);
	// The room on each side of the carved line, and how wide the line is.
	private static final int GAP = 13;
	private static final int LINE = 4;

	private final String name;
	private final String second;
	private final int lineHeight;

	/** Second is the smaller name beside the line, or null for the tagline. */
	TitleBar(String name, float size, String second, int lineHeight)
	{
		this.name = name;
		this.second = second;
		this.lineHeight = lineHeight;
		setFont(UIManager.getFont("Label.font").deriveFont(Font.BOLD, size));
	}

	static Font taglineFont()
	{
		return UIManager.getFont("Label.font").deriveFont(Font.PLAIN, 16f);
	}

	static int taglineWidth(FontMetrics metrics)
	{
		return metrics.stringWidth(TAGLINE_RED + TAGLINE_GREEN);
	}

	/** Draws the tagline with a dark shadow. The font has to be set already; y is the line the letters stand on. */
	static void paintTagline(Graphics2D g, int x, int y)
	{
		int green = x + g.getFontMetrics().stringWidth(TAGLINE_RED);
		shadowed(g, TAGLINE_RED, x, y, RED);
		shadowed(g, TAGLINE_GREEN, green, y, GREEN);
	}

	private static void shadowed(Graphics2D g, String text, int x, int y, Color color)
	{
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(color);
		g.drawString(text, x, y);
	}

	/** Draws text the same way the labels around it are drawn. */
	static void useLabelText(Graphics2D g)
	{
		Object hints = Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");

		if (hints instanceof Map)
		{
			g.addRenderingHints((Map<?, ?>) hints);
		}
		else
		{
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		}
	}

	/** Where letters in the current font have to stand for their capitals to be centered on this height. */
	static int centered(Graphics2D g, int middle)
	{
		Rectangle2D capital = g.getFont().createGlyphVector(g.getFontRenderContext(), "D").getVisualBounds();
		return (int) Math.round(middle - capital.getCenterY());
	}

	@Override
	public Dimension getPreferredSize()
	{
		int beside = second == null ? taglineWidth(getFontMetrics(taglineFont()))
			: getFontMetrics(taglineFont().deriveFont(Font.BOLD)).stringWidth(second);
		// One dot more for the shadow.
		return new Dimension(getFontMetrics(getFont()).stringWidth(name) + GAP + LINE + GAP + beside + 1, lineHeight);
	}

	@Override
	protected void paintComponent(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		useLabelText(g);
		int middle = getHeight() / 2;

		g.setFont(getFont());
		g.setColor(OsrsStyle.ORANGE);
		g.drawString(name, 0, centered(g, middle));

		// Cut into the stone: a dark edge with a light one beside it.
		int x = g.getFontMetrics().stringWidth(name) + GAP;
		int top = middle - lineHeight / 2;
		g.setColor(LINE_DARK);
		g.fillRect(x, top, LINE / 2, lineHeight);
		g.setColor(LINE_LIGHT);
		g.fillRect(x + LINE / 2, top, LINE / 2, lineHeight);
		x += LINE + GAP;

		if (second == null)
		{
			g.setFont(taglineFont());
			paintTagline(g, x, centered(g, middle));
		}
		else
		{
			g.setFont(taglineFont().deriveFont(Font.BOLD));
			shadowed(g, second, x, centered(g, middle), OsrsStyle.ORANGE);
		}

		g.dispose();
	}
}
