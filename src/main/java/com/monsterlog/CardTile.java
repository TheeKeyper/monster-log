package com.monsterlog;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;

/** One trading card, drawn at any size. The picture is a placeholder until the real one has loaded. */
final class CardTile extends JPanel
{
	static final int WIDTH = 164;
	static final int HEIGHT = 231;

	private static final Color GOLD = new Color(226, 180, 60);
	private static final Color BRIGHT_GOLD = new Color(255, 230, 120);
	private static final Color[] TINTS = {
		new Color(150, 90, 60), new Color(70, 120, 90), new Color(90, 100, 150), new Color(140, 80, 120),
		new Color(120, 120, 60), new Color(60, 120, 130), new Color(150, 110, 50), new Color(110, 70, 70)
	};

	private final String name;
	private final int kills;
	private final MonsterLogPlugin plugin;
	private boolean selected;
	private boolean greyedOut;

	CardTile(MonsterLogPlugin plugin, String name, int kills, int scale)
	{
		this.plugin = plugin;
		this.name = name;
		this.kills = kills;
		setOpaque(false);
		Dimension size = new Dimension(WIDTH * scale, HEIGHT * scale);
		setPreferredSize(size);
		setMinimumSize(size);
		setMaximumSize(size);
		setToolTipText(name);
	}

	/** Shows the card washed out in grey, for a preview of a card the player doesn't own yet. */
	void setGreyedOut(boolean greyedOut)
	{
		this.greyedOut = greyedOut;
		repaint();
	}

	/** Turns a picture to grey, keeping its see-through corners. */
	private static void toGrey(BufferedImage image)
	{
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				int argb = image.getRGB(x, y);
				int alpha = argb >>> 24;

				if (alpha == 0)
				{
					continue;
				}

				int grey = (int) (0.3 * ((argb >> 16) & 0xFF) + 0.59 * ((argb >> 8) & 0xFF) + 0.11 * (argb & 0xFF));
				int v = Math.min(255, (int) (grey * 0.62) + 28);
				image.setRGB(x, y, (alpha << 24) | (v << 16) | (v << 8) | v);
			}
		}
	}

	void setSelected(boolean selected)
	{
		this.selected = selected;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

		BufferedImage picture = plugin.cardPicture(name, this::repaint);
		// Keep the card's proportions whatever size the grid gives it, and center it.
		double scale = Math.min(getWidth() / (double) WIDTH, getHeight() / (double) HEIGHT);
		int cw = (int) Math.round(WIDTH * scale);
		int ch = (int) Math.round(HEIGHT * scale);
		g2.translate((getWidth() - cw) / 2, (getHeight() - ch) / 2);
		if (greyedOut)
		{
			BufferedImage grey = new BufferedImage(Math.max(1, cw), Math.max(1, ch), BufferedImage.TYPE_INT_ARGB);
			Graphics2D gg = grey.createGraphics();
			gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			gg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			paintCard(gg, cw, ch, name, kills, picture, plugin.cardInfo(name), false);
			gg.dispose();
			toGrey(grey);
			g2.drawImage(grey, 0, 0, null);
		}
		else
		{
			paintCard(g2, cw, ch, name, kills, picture, plugin.cardInfo(name), selected, plugin.cardGrade(name));
		}
		g2.dispose();
	}

	/** One color scheme per combat level band: brown, purple, red, gold. */
	private static final class Theme
	{
		final Color bodyTop, bodyBottom, edgeLight, edgeDark, line, bannerTop, bannerBottom, statTop, statBottom, label, bannerText;

		Theme(int[] bodyTop, int[] bodyBottom, int[] edgeLight, int[] edgeDark, int[] line, int[] bannerTop,
			int[] bannerBottom, int[] statTop, int[] statBottom, int[] label, int[] bannerText)
		{
			this.bodyTop = c(bodyTop);
			this.bodyBottom = c(bodyBottom);
			this.edgeLight = c(edgeLight);
			this.edgeDark = c(edgeDark);
			this.line = c(line);
			this.bannerTop = c(bannerTop);
			this.bannerBottom = c(bannerBottom);
			this.statTop = c(statTop);
			this.statBottom = c(statBottom);
			this.label = c(label);
			this.bannerText = c(bannerText);
		}

		private static Color c(int[] rgb)
		{
			return new Color(rgb[0], rgb[1], rgb[2]);
		}
	}

	private static final Theme BROWN = new Theme(new int[]{62, 52, 38}, new int[]{26, 22, 16}, new int[]{240, 200, 80},
		new int[]{170, 124, 36}, new int[]{226, 180, 60}, new int[]{122, 98, 52}, new int[]{74, 58, 30},
		new int[]{96, 78, 44}, new int[]{58, 46, 26}, new int[]{236, 200, 100}, new int[]{255, 255, 255});
	private static final Theme PURPLE = new Theme(new int[]{62, 38, 84}, new int[]{24, 14, 36}, new int[]{214, 168, 255},
		new int[]{128, 76, 184}, new int[]{196, 146, 240}, new int[]{132, 82, 176}, new int[]{78, 44, 108},
		new int[]{104, 64, 140}, new int[]{60, 34, 84}, new int[]{226, 190, 255}, new int[]{255, 255, 255});
	private static final Theme RED = new Theme(new int[]{90, 32, 32}, new int[]{34, 10, 10}, new int[]{255, 140, 116},
		new int[]{170, 44, 40}, new int[]{244, 124, 104}, new int[]{176, 62, 56}, new int[]{108, 30, 28},
		new int[]{146, 48, 44}, new int[]{84, 24, 22}, new int[]{255, 178, 156}, new int[]{255, 255, 255});
	private static final Theme GOLD_THEME = new Theme(new int[]{96, 78, 30}, new int[]{40, 30, 8}, new int[]{255, 244, 160},
		new int[]{214, 168, 40}, new int[]{255, 226, 110}, new int[]{236, 196, 72}, new int[]{166, 122, 24},
		new int[]{176, 134, 34}, new int[]{108, 78, 14}, new int[]{255, 246, 200}, new int[]{50, 32, 4});

	/** 0-49 brown, 50-99 purple, 100-199 red, 200+ gold. Unknown combat level counts as brown. */
	private static Theme themeFor(CardArt.Info info)
	{
		int level = info == null ? 0 : info.combat;
		return level >= 200 ? GOLD_THEME : level >= 100 ? RED : level >= 50 ? PURPLE : BROWN;
	}

	/** Combat levels above this get the holo foil card. */
	static final int HOLO_ABOVE = 350;

	private static boolean isHolo(CardArt.Info info)
	{
		return info != null && info.combat > HOLO_ABOVE;
	}

	private static final Color INK = new Color(48, 36, 22);
	private static final Color CREAM = new Color(240, 228, 196);
	private static final Color[] RAINBOW = {
		new Color(255, 90, 90), new Color(255, 190, 70), new Color(250, 240, 90), new Color(90, 220, 120),
		new Color(80, 190, 250), new Color(160, 110, 250), new Color(255, 100, 190)
	};
	private static final float[] RAINBOW_AT = {0f, 0.17f, 0.34f, 0.5f, 0.67f, 0.84f, 1f};

	/** Draws a whole card into the given size. Layout is designed at WIDTH x HEIGHT and scaled. */
	static void paintCard(Graphics2D g, int w, int h, String name, int kills, BufferedImage picture,
		CardArt.Info info, boolean selected)
	{
		paintCard(g, w, h, name, kills, picture, info, selected, null);
	}

	/** Same, but a graded card is drawn inside its protective case, with a grading label on top. */
	static void paintCard(Graphics2D g, int w, int h, String name, int kills, BufferedImage picture,
		CardArt.Info info, boolean selected, CardBook.Graded graded)
	{
		if (graded != null)
		{
			paintSlab(g, w, h, name, kills, picture, info, selected, graded);
			return;
		}

		if (isHolo(info))
		{
			paintHolo(g, w, h, name, kills, picture, info, selected);
		}
		else
		{
			paintFantasy(g, w, h, name, kills, picture, info, selected);
		}
	}

	private static final String[] VARIETY = {"BRONZE", "AMETHYST", "RUBY", "GOLD FOIL", "RAINBOW HOLO"};
	private static final Color[] LABEL_ACCENT = {new Color(150, 108, 56), new Color(110, 52, 160), new Color(178, 48, 48), new Color(214, 160, 40), new Color(92, 40, 140)};
	private static final Color[] LABEL_TEXT = {new Color(110, 76, 30), new Color(84, 36, 130), new Color(140, 30, 30), new Color(130, 88, 10), new Color(92, 40, 140)};

	private static void slabText(Graphics2D g, String text, double x, double y, double size, int style, Color color)
	{
		g.setFont(g.getFont().deriveFont(style, (float) size));
		g.setColor(color);
		g.drawString(text, (float) x, (float) y);
	}

	private static void slabTextRight(Graphics2D g, String text, double xRight, double y, double size, int style, Color color)
	{
		g.setFont(g.getFont().deriveFont(style, (float) size));
		g.setColor(color);
		g.drawString(text, (float) (xRight - g.getFontMetrics().stringWidth(text)), (float) y);
	}

	/**
	 * A graded card: a clear protective case with a label across the top (year, set, collector number, name,
	 * card color, barcode, certificate number, four subgrades and the grade), the card itself inside.
	 * Every graded card is a Gem Mint 10 with four 10 subgrades.
	 */
	private static void paintSlab(Graphics2D g2, int w, int h, String name, int kills, BufferedImage picture,
		CardArt.Info info, boolean selected, CardBook.Graded graded)
	{
		Graphics2D g = (Graphics2D) g2.create();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		double s = w / (double) WIDTH;
		int arc = (int) (10 * s);
		int tier = tier(info);
		Color ink = new Color(30, 24, 40);
		Color accent = LABEL_ACCENT[tier];
		Color accentText = LABEL_TEXT[tier];

		// The clear plastic case.
		g.setPaint(new GradientPaint(0, 0, new Color(238, 240, 244), w, h, new Color(160, 168, 180)));
		g.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
		g.setStroke(new java.awt.BasicStroke((float) Math.max(1, s)));
		g.setColor(selected ? BRIGHT_GOLD : new Color(110, 116, 128));
		g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
		g.setColor(new Color(255, 255, 255, 190));
		g.drawRoundRect((int) (2 * s), (int) (2 * s), w - 1 - (int) (4 * s), h - 1 - (int) (4 * s), arc - 2, arc - 2);

		// The label.
		double lx = 7 * s, ly = 7 * s, lw = w - 14 * s, lh = 47 * s;
		java.awt.geom.RoundRectangle2D.Double labelShape = new java.awt.geom.RoundRectangle2D.Double(lx, ly, lw, lh, 5 * s, 5 * s);
		g.setPaint(new GradientPaint(0, (float) ly, new Color(255, 253, 246), 0, (float) (ly + lh), new Color(236, 230, 214)));
		g.fill(labelShape);
		g.setStroke(new java.awt.BasicStroke((float) (2.4 * s)));

		if (tier == 4)
		{
			g.setPaint(new java.awt.LinearGradientPaint((float) lx, 0, (float) (lx + lw), 0, RAINBOW_AT, RAINBOW));
		}
		else
		{
			g.setColor(accent);
		}

		g.draw(labelShape);
		g.setStroke(new java.awt.BasicStroke((float) Math.max(0.7, 0.7 * s)));
		g.setColor(new Color(214, 170, 60));
		g.draw(new java.awt.geom.RoundRectangle2D.Double(lx + 2.4 * s, ly + 2.4 * s, lw - 4.8 * s, lh - 4.8 * s, 3 * s, 3 * s));

		// Grade box: GEM MT 10.
		double gx = lx + lw - 36 * s, gy = ly + 4.6 * s, gw = 31 * s, gh = lh - 9.2 * s;
		g.setPaint(new GradientPaint(0, (float) gy, new Color(60, 24, 100), 0, (float) (gy + gh), new Color(30, 12, 56)));
		g.fill(new java.awt.geom.RoundRectangle2D.Double(gx, gy, gw, gh, 4 * s, 4 * s));
		g.setStroke(new java.awt.BasicStroke((float) Math.max(0.8, 0.9 * s)));
		g.setColor(new Color(236, 190, 70));
		g.draw(new java.awt.geom.RoundRectangle2D.Double(gx, gy, gw, gh, 4 * s, 4 * s));
		g.setFont(g.getFont().deriveFont(Font.BOLD, (float) (6.6 * s)));
		g.setColor(new Color(255, 232, 150));
		g.drawString("GEM MT", (float) (gx + (gw - g.getFontMetrics().stringWidth("GEM MT")) / 2), (float) (gy + 9.5 * s));
		g.setFont(g.getFont().deriveFont(Font.BOLD, (float) (21 * s)));
		g.setColor(Color.WHITE);
		g.drawString("10", (float) (gx + (gw - g.getFontMetrics().stringWidth("10")) / 2), (float) (gy + gh - 5.5 * s));

		double left = lx + 6 * s;
		double right = gx - 4 * s;

		// Year, set and collector number.
		slabText(g, graded.year + " MONSTER LOG", left, ly + 9 * s, 5.4 * s, Font.BOLD, accentText);
		slabTextRight(g, "#" + String.format("%03d", graded.number), right, ly + 9 * s, 5.6 * s, Font.BOLD, accentText);

		// Name, shrunk to fit.
		String shown = name.toUpperCase(java.util.Locale.ROOT);
		double size = 8.4 * s;
		g.setFont(g.getFont().deriveFont(Font.BOLD, (float) size));

		while (g.getFontMetrics().stringWidth(shown) > right - left && size > 4 * s)
		{
			size -= 0.3 * s;
			g.setFont(g.getFont().deriveFont(Font.BOLD, (float) size));
		}

		slabText(g, shown, left, ly + 19.4 * s, size, Font.BOLD, ink);

		// Card color and combat level.
		String combat = info != null && info.combat > 0 ? "COMBAT " + info.combat : "COMBAT N/A";
		slabText(g, VARIETY[tier] + "  \u2022  " + combat, left, ly + 26.6 * s, 5.4 * s, Font.PLAIN, ink);

		// Barcode and certificate number, the same every time for the same card.
		java.util.Random random = new java.util.Random((name.toLowerCase(java.util.Locale.ROOT) + graded.year).hashCode());
		double bx = left;
		g.setColor(ink);

		while (bx < left + 35 * s)
		{
			double bar = (0.5 + random.nextInt(3) * 0.5) * s;
			g.fill(new java.awt.geom.Rectangle2D.Double(bx, ly + 30 * s, bar, 6.4 * s));
			bx += bar + (0.5 + random.nextInt(2) * 0.5) * s;
		}

		long cert = Math.abs((name.toLowerCase(java.util.Locale.ROOT) + graded.year).hashCode() * 7919L) % 100000000L;
		slabText(g, String.format("%08d", cert), left, ly + 41.6 * s, 5.2 * s, Font.PLAIN, ink);

		// The four subgrades, all 10.
		String[] subs = {"CENTER", "CORNER", "EDGES", "SURFACE"};
		double sx = left + 40 * s;
		double cellW = (right - sx) / 2;

		for (int i = 0; i < 4; i++)
		{
			double cx = sx + (i % 2) * cellW;
			double cy = ly + 33.5 * s + (i / 2) * 7.4 * s;
			slabText(g, subs[i], cx, cy, 4.4 * s, Font.BOLD, accentText);
			slabTextRight(g, "10", cx + cellW - 1.5 * s, cy, 5.8 * s, Font.BOLD, ink);
		}

		g.setColor(new Color(accentText.getRed(), accentText.getGreen(), accentText.getBlue(), 120));
		g.setStroke(new java.awt.BasicStroke((float) Math.max(0.5, 0.5 * s)));
		g.draw(new java.awt.geom.Line2D.Double(sx - 3 * s, ly + 29.5 * s, sx - 3 * s, ly + 42 * s));

		// The window with the card inside.
		double wy = ly + lh + 5 * s, wh = h - wy - 8 * s, ww = w - 14 * s;
		g.setColor(new Color(40, 42, 50));
		g.fill(new java.awt.geom.RoundRectangle2D.Double(7 * s, wy, ww, wh, 5 * s, 5 * s));
		g.setColor(new Color(20, 22, 28));
		g.setStroke(new java.awt.BasicStroke((float) Math.max(1, 1.2 * s)));
		g.draw(new java.awt.geom.RoundRectangle2D.Double(7 * s, wy, ww, wh, 5 * s, 5 * s));
		g.setColor(new Color(255, 255, 255, 40));
		g.setStroke(new java.awt.BasicStroke((float) Math.max(0.8, 0.8 * s)));
		g.draw(new java.awt.geom.RoundRectangle2D.Double(9 * s, wy + 2 * s, ww - 4 * s, wh - 4 * s, 4 * s, 4 * s));

		int ch = Math.max(8, (int) (wh - 10 * s));
		int cw = Math.max(6, (int) (ch * WIDTH / (double) HEIGHT));
		BufferedImage card = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
		Graphics2D cg = card.createGraphics();
		cg.setFont(g.getFont());
		cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		cg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		cg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		paintCard(cg, cw, ch, name, kills, picture, info, false, null);
		cg.dispose();
		g.drawImage(card, (int) (7 * s + (ww - cw) / 2), (int) (wy + (wh - ch) / 2), null);

		// Glossy shine across the plastic.
		Graphics2D shine = (Graphics2D) g.create();
		shine.clip(new java.awt.geom.RoundRectangle2D.Double(1, 1, w - 3, h - 3, arc, arc));
		shine.setPaint(new java.awt.LinearGradientPaint(0, (float) (h * 0.9), (float) (w * 0.9), 0,
			new float[]{0f, 0.38f, 0.46f, 0.54f, 0.62f, 1f},
			new Color[]{new Color(255, 255, 255, 0), new Color(255, 255, 255, 0), new Color(255, 255, 255, 70),
				new Color(255, 255, 255, 18), new Color(255, 255, 255, 0), new Color(255, 255, 255, 0)}));
		shine.fillRect(0, 0, w, h);
		shine.dispose();
		g.dispose();
	}

	/** A cream bar with a thin dark outline, like the title and type lines on a printed card. */
	private static void paperBar(Graphics2D g, Theme t, int x, int y, int w, int h, int round, double s)
	{
		g.setPaint(new GradientPaint(0, y, tint(CREAM, t.edgeLight, 0.14), 0, y + h, tint(new Color(196, 176, 138), t.edgeLight, 0.14)));
		g.fillRoundRect(x, y, w, h, round, round);
		java.awt.Stroke old = g.getStroke();
		g.setStroke(new java.awt.BasicStroke(Math.max(1f, (float) (1.1 * s))));
		g.setColor(new Color(60, 44, 26));
		g.drawRoundRect(x, y, w, h, round, round);
		g.setStroke(old);
	}

	private static Color tint(Color base, Color toward, double amount)
	{
		return new Color((int) (base.getRed() + (toward.getRed() - base.getRed()) * amount),
			(int) (base.getGreen() + (toward.getGreen() - base.getGreen()) * amount),
			(int) (base.getBlue() + (toward.getBlue() - base.getBlue()) * amount));
	}

	private static void rarityMark(Graphics2D g, int tier, double cx, double cy, double r)
	{
		// Always five star slots. Gold stars are filled for the card's tier (1 brown, 2 purple, 3 red, 4 gold,
		// 5 holo) and the rest are empty outlines, so you can see how many are missing. cx is the centre of the last star.
		int stars = Math.max(1, Math.min(5, tier + 1));
		double gap = r * 2.7;

		for (int i = 0; i < 5; i++)
		{
			java.awt.Shape shape = star(cx - (4 - i) * gap, cy, r * 1.3, r * 0.55);

			if (i < stars)
			{
				g.setColor(new Color(244, 200, 64));
				g.fill(shape);
				g.setColor(new Color(30, 22, 12));
			}
			else
			{
				g.setColor(new Color(70, 52, 28, 28));
				g.fill(shape);
				g.setColor(new Color(70, 52, 28, 95));
			}

			g.draw(shape);
		}
	}

	/** A four-pointed twinkle: long thin points up, down, left and right. */
	private static java.awt.Shape sparkle(double cx, double cy, double r)
	{
		java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();

		for (int i = 0; i < 8; i++)
		{
			double angle = -Math.PI / 2 + i * Math.PI / 4;
			double d = i % 2 == 0 ? r : r * 0.2;
			double x = cx + Math.cos(angle) * d;
			double y = cy + Math.sin(angle) * d;

			if (i == 0)
			{
				p.moveTo(x, y);
			}
			else
			{
				p.lineTo(x, y);
			}
		}

		p.closePath();
		return p;
	}

	private static java.awt.Shape star(double cx, double cy, double outer, double inner)
	{
		java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();

		for (int i = 0; i < 10; i++)
		{
			double angle = -Math.PI / 2 + i * Math.PI / 5;
			double r = i % 2 == 0 ? outer : inner;
			double x = cx + Math.cos(angle) * r;
			double y = cy + Math.sin(angle) * r;

			if (i == 0)
			{
				p.moveTo(x, y);
			}
			else
			{
				p.lineTo(x, y);
			}
		}

		p.closePath();
		return p;
	}

	/** The everyday card: a dark frame, cream title bar and type line, framed picture, parchment text box. */
	private static void paintFantasy(Graphics2D g, int w, int h, String name, int kills, BufferedImage picture,
		CardArt.Info info, boolean selected)
	{
		Theme t = themeFor(info);
		double s = w / (double) WIDTH;
		int arc = (int) (12 * s);
		int e = Math.max(1, (int) Math.round(1.5 * s));

		// Card stock edge, then the dark frame.
		g.setColor(new Color(244, 242, 234));
		g.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
		g.setPaint(new GradientPaint(0, 0, shade(t.bodyTop, 0.65), 0, h, shade(t.bodyBottom, 0.75)));
		g.fillRoundRect(e, e, w - 1 - 2 * e, h - 1 - 2 * e, arc - e, arc - e);

		// The colored face inside the frame.
		int fp = (int) Math.round(6 * s);
		g.setPaint(new GradientPaint(0, fp, shade(t.bannerTop, 0.95), 0, h - fp, shade(t.bannerBottom, 0.85)));
		g.fillRoundRect(fp, fp, w - 2 * fp, h - 2 * fp, (int) (8 * s), (int) (8 * s));

		if (selected)
		{
			java.awt.Stroke old = g.getStroke();
			g.setStroke(new java.awt.BasicStroke((float) (2.5 * s)));
			g.setColor(BRIGHT_GOLD);
			g.drawRoundRect(e + 1, e + 1, w - 3 - 2 * e, h - 3 - 2 * e, arc - e, arc - e);
			g.setStroke(old);
		}

		int x0 = (int) Math.round(10 * s);
		int bw = w - 2 * x0;
		int round = (int) (6 * s);

		// Title bar: name on the left, hitpoints on the right.
		int titleTop = (int) Math.round(10 * s);
		int titleH = (int) Math.round(17 * s);
		paperBar(g, t, x0, titleTop, bw, titleH, (int) (8 * s), s);
		int pillW = (int) (39 * s);
		drawFittedLeft(g, name, x0 + (int) (5 * s), titleTop, bw - pillW - (int) (9 * s), titleH, (float) (10.5 * s), Font.BOLD, INK);

		int pillX = x0 + bw - pillW - (int) (2 * s);
		int pillY = titleTop + (int) (2.5 * s);
		int pillH = titleH - (int) (5 * s);
		g.setColor(new Color(28, 24, 22));
		g.fillRoundRect(pillX, pillY, pillW, pillH, pillH, pillH);
		g.setColor(t.edgeLight);
		g.drawRoundRect(pillX, pillY, pillW, pillH, pillH, pillH);
		String hp = info != null && info.hitpoints > 0 ? String.valueOf(info.hitpoints) : "-";
		Font small = g.getFont().deriveFont(Font.BOLD, (float) (7.5 * s));
		Font big = g.getFont().deriveFont(Font.BOLD, (float) (10.5 * s));
		FontMetrics fs = g.getFontMetrics(small);
		FontMetrics fb = g.getFontMetrics(big);
		int total = fs.stringWidth("HP ") + fb.stringWidth(hp);
		int tx = pillX + (pillW - total) / 2;
		int base = pillY + (pillH + fb.getAscent() - fb.getDescent()) / 2;
		g.setFont(small);
		g.setColor(t.label);
		g.drawString("HP ", tx, base);
		g.setFont(big);
		g.setColor(Color.WHITE);
		g.drawString(hp, tx + fs.stringWidth("HP "), base);

		// Picture in a thin gold frame.
		int artTop = titleTop + titleH + (int) (3 * s);
		int artH = (int) (82 * s);
		int frame = Math.max(1, (int) Math.round(1.6 * s));
		g.setColor(t.edgeLight);
		g.fillRect(x0 - frame, artTop - frame, bw + 2 * frame, artH + 2 * frame);
		g.setPaint(new java.awt.RadialGradientPaint(w / 2f, artTop + artH / 2f, (float) (Math.max(bw, artH) * 0.7),
			new float[]{0f, 1f}, new Color[]{shade(t.bodyTop, 1.9), t.bodyBottom}));
		g.fillRect(x0, artTop, bw, artH);

		if (tier(info) == 3)
		{
			// The gold foil sits behind the picture so the monster itself stays clear.
			paintFoil(g, x0, artTop, bw, artH, s, name, false);
		}

		if (picture != null)
		{
			double fit = Math.min((bw - 4 * s) / picture.getWidth(), (artH - 4 * s) / picture.getHeight());
			int dw = Math.max(1, (int) (picture.getWidth() * fit));
			int dh = Math.max(1, (int) (picture.getHeight() * fit));
			g.drawImage(picture, x0 + (bw - dw) / 2, artTop + (artH - dh) / 2, dw, dh, null);
		}
		else
		{
			Color figure = TINTS[Math.floorMod(name.toLowerCase().hashCode(), TINTS.length)];
			g.setColor(figure);
			g.fillOval((int) (w / 2.0 - 13 * s), (int) (artTop + 14 * s), (int) (26 * s), (int) (26 * s));
			g.fillRect((int) (w / 2.0 - 19 * s), (int) (artTop + 42 * s), (int) (38 * s), (int) (20 * s));
		}

		if (tier(info) == 3)
		{
			paintFoil(g, x0, artTop, bw, artH, s, name, true);
		}

		// Type line with the combat level and a rarity mark.
		int typeTop = artTop + artH + (int) (3 * s);
		int typeH = (int) (13 * s);
		paperBar(g, t, x0, typeTop, bw, typeH, (int) (6 * s), s);
		String type = info != null && info.combat > 0 ? "Combat level " + info.combat : "Combat level N/A";
		drawFittedLeft(g, type, x0 + (int) (5 * s), typeTop, bw - (int) (20 * s), typeH, (float) (7.5 * s), Font.BOLD, INK);
		rarityMark(g, tier(info), x0 + bw - 8 * s, typeTop + typeH / 2.0, 2.6 * s);

		// Parchment text box with the examine text.
		int textTop = typeTop + typeH + (int) (3 * s);
		int textH = (int) (52 * s);
		g.setPaint(new GradientPaint(0, textTop, new Color(244, 234, 204), 0, textTop + textH, new Color(224, 208, 168)));
		g.fillRect(x0, textTop, bw, textH);
		java.awt.Stroke old = g.getStroke();
		g.setStroke(new java.awt.BasicStroke(Math.max(1f, (float) (1.1 * s))));
		g.setColor(new Color(60, 44, 26));
		g.drawRect(x0, textTop, bw, textH);
		g.setStroke(old);
		drawWrapped(g, info == null || info.examine == null ? "" : info.examine, x0 + (int) (3 * s), textTop, bw - (int) (6 * s), textH,
			(float) (8.6 * s), 4, INK, false);

		// Kills on the left, max hit plate on the right.
		int rowTop = textTop + textH + (int) (4 * s);
		int rowH = (int) (14 * s);
		drawFittedLeft(g, kills > 0 ? "Kills: " + kills : "Not killed yet", x0 + (int) (2 * s), rowTop, bw - (int) (64 * s), rowH,
			(float) (9 * s), Font.BOLD, new Color(250, 238, 206));
		int plateW = (int) (58 * s);
		int plateX = x0 + bw - plateW;
		g.setPaint(new GradientPaint(0, rowTop, new Color(214, 216, 222), 0, rowTop + rowH, new Color(166, 168, 178)));
		g.fillRoundRect(plateX, rowTop, plateW, rowH, round * 2, round * 2);
		g.setColor(new Color(50, 50, 60));
		g.drawRoundRect(plateX, rowTop, plateW, rowH, round * 2, round * 2);
		String hit = info != null && info.maxHit > 0 ? "Max hit " + info.maxHit : "Max hit -";
		drawFitted(g, hit, plateX, rowTop, plateW, rowH, (float) (8 * s), Font.BOLD, new Color(30, 30, 38));

		// Fine print along the bottom, like a real card.
		int footTop = rowTop + rowH + (int) (3 * s);
		int footH = h - fp - (int) (2 * s) - footTop;
		drawFittedLeft(g, "Art: OSRS Wiki  •  Monster Log fan project", x0 + (int) (2 * s), footTop, bw, Math.max(4, footH),
			(float) (5.5 * s), Font.PLAIN, new Color(236, 222, 190));
	}

	/** Repeating rainbow bands, fine rainbow lines and a bright glint, painted over the whole card area. */
	private static void holoSheen(Graphics2D g, int w, int h, double s, int bandAlpha)
	{
		g.setPaint(new java.awt.LinearGradientPaint(new java.awt.geom.Point2D.Double(0, h * 0.1), new java.awt.geom.Point2D.Double(w * 0.7, h * 0.55),
			RAINBOW_AT, withAlpha(RAINBOW, bandAlpha), java.awt.MultipleGradientPaint.CycleMethod.REFLECT));
		g.fillRect(0, 0, w, h);
		java.awt.Stroke lineOld = g.getStroke();
		g.setStroke(new java.awt.BasicStroke(Math.max(0.6f, (float) (0.7 * s))));

		for (double lx = -h * 0.6; lx < w; lx += 2.6 * s)
		{
			g.setColor(withAlpha(Color.getHSBColor((float) (((lx + h) / (w * 1.4)) % 1.0), 0.55f, 1f), 55));
			g.draw(new java.awt.geom.Line2D.Double(lx, h, lx + h * 0.6, 0));
		}

		g.setStroke(lineOld);
		g.setPaint(new java.awt.LinearGradientPaint(new java.awt.geom.Point2D.Double(w * 0.05, h * 0.05), new java.awt.geom.Point2D.Double(w * 0.95, h * 0.6),
			new float[]{0f, 0.38f, 0.5f, 0.62f, 1f},
			new Color[]{new Color(255, 255, 255, 0), new Color(255, 255, 255, 0), new Color(255, 255, 255, 120), new Color(255, 255, 255, 0), new Color(255, 255, 255, 0)}));
		g.fillRect(0, 0, w, h);
	}

	/** The rarest cards (combat level above 350): rainbow foil edge, full-art picture, shimmer and sparkles. */
	private static void paintHolo(Graphics2D g, int w, int h, String name, int kills, BufferedImage picture,
		CardArt.Info info, boolean selected)
	{
		double s = w / (double) WIDTH;
		int arc = (int) (12 * s);
		int e = Math.max(1, (int) Math.round(1.5 * s));
		java.awt.LinearGradientPaint rainbow = new java.awt.LinearGradientPaint(0, 0, w, h, RAINBOW_AT, RAINBOW);

		g.setColor(new Color(244, 242, 234));
		g.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
		g.setPaint(rainbow);
		g.fillRoundRect(e, e, w - 1 - 2 * e, h - 1 - 2 * e, arc - e, arc - e);

		int fp = (int) Math.round(5.5 * s);
		java.awt.Shape face = new java.awt.geom.RoundRectangle2D.Double(fp, fp, w - 2 * fp, h - 2 * fp, 8 * s, 8 * s);

		// The frame gets the same holographic layer as the picture area: rainbow bands, fine lines, a glint and sparkles.
		java.awt.geom.Area ring = new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(e, e, w - 1 - 2 * e, h - 1 - 2 * e, arc - e, arc - e));
		ring.subtract(new java.awt.geom.Area(face));
		Graphics2D frame = (Graphics2D) g.create();
		frame.clip(ring);
		holoSheen(frame, w, h, s, 120);
		frame.dispose();

		g.setPaint(new java.awt.RadialGradientPaint(w / 2f, (float) (80 * s), (float) (h * 0.7), new float[]{0f, 1f},
			new Color[]{new Color(150, 132, 102), new Color(24, 20, 20)}));
		g.fill(face);
		java.awt.Stroke old = g.getStroke();
		g.setStroke(new java.awt.BasicStroke(Math.max(1f, (float) (1.4 * s))));
		g.setColor(selected ? BRIGHT_GOLD : new Color(235, 235, 245));
		g.draw(face);
		g.setStroke(old);

		java.awt.Shape oldClip = g.getClip();
		g.setClip(face);

		int artTop = (int) (22 * s);
		int artH = (int) (150 * s);

		// Holographic effect behind the picture.
		holoSheen(g, w, h, s, 120);

		if (picture != null)
		{
			double fit = Math.min((w - 2 * fp) / (double) picture.getWidth(), artH / (double) picture.getHeight());
			int dw = Math.max(1, (int) (picture.getWidth() * fit));
			int dh = Math.max(1, (int) (picture.getHeight() * fit));
			g.drawImage(picture, (w - dw) / 2, artTop + (artH - dh) / 2, dw, dh, null);
		}
		else
		{
			g.setColor(new Color(150, 110, 170));
			g.fillOval((int) (w / 2.0 - 20 * s), (int) (artTop + 40 * s), (int) (40 * s), (int) (40 * s));
			g.fillRect((int) (w / 2.0 - 28 * s), (int) (artTop + 84 * s), (int) (56 * s), (int) (30 * s));
		}

		Color dark = new Color(10, 8, 10);
		g.setPaint(new GradientPaint(0, 0, withAlpha(dark, 215), 0, (int) (46 * s), withAlpha(dark, 0)));
		g.fillRect(0, 0, w, (int) (46 * s));
		g.setPaint(new GradientPaint(0, (int) (118 * s), withAlpha(dark, 0), 0, (int) (160 * s), withAlpha(dark, 235)));
		g.fillRect(0, (int) (118 * s), w, h);

		// Star sparkles, the same every time for the same card.
		java.util.Random random = new java.util.Random(name.toLowerCase().hashCode());

		for (int i = 0; i < 20; i++)
		{
			double x = fp + random.nextDouble() * (w - 2 * fp);
			double y = fp + random.nextDouble() * (140 * s);
			double r = (i < 5 ? 3.2 + random.nextDouble() * 2.6 : 1.3 + random.nextDouble() * 1.7) * s;
			int alpha = 120 + random.nextInt(120);

			if (i < 5)
			{
				g.setPaint(new java.awt.RadialGradientPaint((float) x, (float) y, (float) (r * 2.2), new float[]{0f, 1f},
					new Color[]{new Color(255, 255, 255, 80), new Color(255, 255, 255, 0)}));
				g.fill(new java.awt.geom.Ellipse2D.Double(x - r * 2.2, y - r * 2.2, r * 4.4, r * 4.4));
			}

			java.awt.Shape spark = sparkle(x, y, r);
			g.setColor(new Color(255, 255, 255, alpha));
			g.fill(spark);
			g.setColor(new Color(255, 255, 255, Math.min(255, alpha + 30)));
			g.fill(sparkle(x, y, r * 0.45));
		}

		// Name in rainbow foil, hitpoints on the right.
		int nameTop = (int) (11 * s);
		int nameH = (int) (17 * s);
		Font nameFont = g.getFont().deriveFont(Font.BOLD, (float) (11.5 * s));
		FontMetrics nf = g.getFontMetrics(nameFont);
		String shown = name;

		while (nf.stringWidth(shown) > w - 2 * fp - (int) (54 * s) && shown.length() > 3)
		{
			shown = shown.substring(0, shown.length() - 2) + "…";
		}

		int nx = fp + (int) (4 * s);
		int ny = nameTop + (nameH + nf.getAscent() - nf.getDescent()) / 2;
		g.setFont(nameFont);
		g.setColor(new Color(0, 0, 0, 210));
		g.drawString(shown, nx + 1, ny + 1);
		g.setPaint(new java.awt.LinearGradientPaint(nx, 0, nx + nf.stringWidth(shown) + 1, 0, RAINBOW_AT, RAINBOW));
		g.drawString(shown, nx, ny);
		drawFitted(g, "HP " + (info.hitpoints > 0 ? info.hitpoints : "-"), w - fp - (int) (50 * s), nameTop, (int) (46 * s), nameH,
			(float) (9 * s), Font.BOLD, Color.WHITE);

		// Glass panel with the facts, examine text and kills.
		int panelX = fp + (int) (3 * s);
		int panelW = w - 2 * panelX;
		int panelTop = (int) (150 * s);
		int panelH = (int) (60 * s);
		g.setColor(new Color(14, 12, 14, 200));
		g.fillRoundRect(panelX, panelTop, panelW, panelH, (int) (7 * s), (int) (7 * s));
		g.setColor(new Color(235, 235, 245, 200));
		g.drawRoundRect(panelX, panelTop, panelW, panelH, (int) (7 * s), (int) (7 * s));
		drawFitted(g, "Combat level " + info.combat + "  •  Max hit " + (info.maxHit > 0 ? info.maxHit : "-"), panelX, panelTop + (int) (2 * s),
			panelW, (int) (12 * s), (float) (7.5 * s), Font.BOLD, new Color(255, 236, 170));
		g.setColor(new Color(235, 235, 245, 110));
		g.fillRect(panelX + (int) (10 * s), panelTop + (int) (15 * s), panelW - (int) (20 * s), Math.max(1, (int) s));
		drawWrapped(g, info.examine == null ? "" : info.examine, panelX + (int) (3 * s), panelTop + (int) (16 * s), panelW - (int) (6 * s),
			(int) (28 * s), (float) (8 * s), 3, new Color(240, 238, 232), true);
		drawFitted(g, kills > 0 ? "Kills: " + kills : "Not killed yet", panelX, panelTop + (int) (44 * s), panelW, (int) (14 * s),
			(float) (9 * s), Font.BOLD, new Color(255, 226, 120));

		g.setClip(oldClip);

		// Foil shimmer over the whole card.
		g.setPaint(new java.awt.LinearGradientPaint(0, h, w, 0, RAINBOW_AT, withAlpha(RAINBOW, 30)));
		g.fillRoundRect(e, e, w - 1 - 2 * e, h - 1 - 2 * e, arc - e, arc - e);

		// Fine print and rarity star.
		drawFittedLeft(g, "Art: OSRS Wiki  •  Monster Log", fp + (int) (4 * s), h - fp - (int) (9 * s), w - 2 * fp - (int) (56 * s), (int) (8 * s),
			(float) (5.5 * s), Font.PLAIN, new Color(235, 235, 245));
		rarityMark(g, 4, w - fp - 13.5 * s, h - fp - 7 * s, 3.64 * s);
	}

	/** Gold foil over a gold card's picture: slanted metallic gold bands, a bright glint and a few sparkles. */
	private static void paintFoil(Graphics2D g2, int x, int y, int w, int h, double s, String name, boolean sparklesOnly)
	{
		Graphics2D g = (Graphics2D) g2.create();
		g.clipRect(x, y, w, h);

		if (!sparklesOnly)
		{
		// Slanted bands of light and dark gold, like brushed gold foil.
		float band = (float) (w * 0.55);
		g.setPaint(new java.awt.LinearGradientPaint(x, y + h, x + band, y,
			new float[]{0f, 0.25f, 0.5f, 0.75f, 1f},
			new Color[]{new Color(255, 236, 150, 95), new Color(190, 130, 20, 70), new Color(255, 245, 190, 120), new Color(200, 140, 30, 70), new Color(255, 236, 150, 95)},
			java.awt.MultipleGradientPaint.CycleMethod.REFLECT));
		g.fillRect(x, y, w, h);

		// A bright diagonal glint, like light catching the foil.
		g.setPaint(new java.awt.LinearGradientPaint(x + w * 0.2f, y + h, x + w * 0.8f, y,
			new float[]{0f, 0.42f, 0.5f, 0.58f, 1f},
			new Color[]{new Color(255, 255, 255, 0), new Color(255, 255, 255, 0), new Color(255, 255, 235, 150), new Color(255, 255, 255, 0), new Color(255, 255, 255, 0)}));
		g.fillRect(x, y, w, h);
		g.dispose();
		return;
		}

		// A few small sparkles in front, the same every time for the same card.
		java.util.Random random = new java.util.Random(name.hashCode() * 31L + 7);

		for (int i = 0; i < 4; i++)
		{
			double sx = x + 6 * s + random.nextDouble() * (w - 12 * s);
			double sy = y + 6 * s + random.nextDouble() * (h - 12 * s);
			double size = (1.2 + random.nextDouble() * 1.4) * s;
			g.setColor(new Color(255, 250, 215, 190));
			g.fill(star(sx, sy, size * 1.6, size * 0.4));
		}

		g.dispose();
	}

	private static Color[] withAlpha(Color[] colors, int alpha)
	{
		Color[] out = new Color[colors.length];

		for (int i = 0; i < colors.length; i++)
		{
			out[i] = withAlpha(colors[i], alpha);
		}

		return out;
	}

	/** Like drawFitted, but the text starts at the left edge of the box instead of being centered. */
	private static void drawFittedLeft(Graphics2D g, String text, int x, int y, int w, int h, float size, int style, Color color)
	{
		Font font = g.getFont().deriveFont(style, size);
		FontMetrics fm = g.getFontMetrics(font);
		float min = Math.max(6f, size * 0.7f);

		while (fm.stringWidth(text) > w && size > min)
		{
			size -= 0.5f;
			font = font.deriveFont(size);
			fm = g.getFontMetrics(font);
		}

		String shown = text;

		while (fm.stringWidth(shown) > w && shown.length() > 2)
		{
			shown = shown.substring(0, shown.length() - 2) + "…";
		}

		g.setFont(font);
		g.setColor(color);
		g.drawString(shown, x, y + (h + fm.getAscent() - fm.getDescent()) / 2);
	}

	/** 0 brown, 1 purple, 2 red, 3 gold. */
	static int tier(CardArt.Info info)
	{
		if (isHolo(info))
		{
			return 4;
		}

		Theme t = themeFor(info);
		return t == GOLD_THEME ? 3 : t == RED ? 2 : t == PURPLE ? 1 : 0;
	}

	/** The bright color of a card's tier, used for glows and sparks. */
	static Color glowColor(CardArt.Info info)
	{
		if (isHolo(info))
		{
			return new Color(255, 236, 150);
		}

		return themeFor(info).edgeLight;
	}

	private static java.awt.image.BufferedImage backPicture;
	private static boolean backPictureTried;

	/** The picture on the back of a card (monsterlog_cardback.png), or null if it can't be read. */
	private static synchronized java.awt.image.BufferedImage backPicture()
	{
		if (!backPictureTried)
		{
			backPictureTried = true;

			try (java.io.InputStream in = CardTile.class.getResourceAsStream("monsterlog_cardback.png"))
			{
				if (in != null)
				{
					java.awt.image.BufferedImage read = javax.imageio.ImageIO.read(in);
					java.awt.image.BufferedImage argb = new java.awt.image.BufferedImage(read.getWidth(), read.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
					Graphics2D ig = argb.createGraphics();
					ig.drawImage(read, 0, 0, null);
					ig.dispose();
					// A touch brighter so the dark robe stands out on the card.
					backPicture = new java.awt.image.RescaleOp(new float[]{1.22f, 1.22f, 1.22f, 1f}, new float[]{10f, 10f, 10f, 0f}, null).filter(argb, null);
				}
			}
			catch (java.io.IOException | RuntimeException e)
			{
				// The back is then just the plain card.
			}
		}

		return backPicture;
	}

	/**
	 * The card back in its softer, dimmed look. Used for the empty slots in the card book and for the
	 * roll animation, so both match.
	 */
	static void paintSoftBack(Graphics2D g, int w, int h)
	{
		paintBack(g, w, h);
		double s = w / (double) WIDTH;
		int arc = (int) (18 * s);
		g.setColor(new Color(48, 41, 36, 128));
		g.fill(new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, arc, arc));
	}

	/**
	 * Draws text along a gentle arc. (cx, y) is the middle of the text. With arch = true the text bows upward
	 * (the ends dip down), otherwise it bows downward (the ends rise).
	 */
	private static void drawArcText(Graphics2D g, String text, double cx, double y, double radius, boolean arch, float size, int style, Color color)
	{
		Font font = g.getFont().deriveFont(style, size);
		FontMetrics fm = g.getFontMetrics(font);
		double total = fm.stringWidth(text);
		double angle = -total / 2 / radius;
		double centerY = arch ? y + radius : y - radius;
		Object oldAa = g.getRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING);
		g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setFont(font);

		for (int i = 0; i < text.length(); i++)
		{
			String ch = text.substring(i, i + 1);
			double adv = fm.stringWidth(ch);
			double a = angle + adv / 2 / radius;
			double px = cx + radius * Math.sin(a);
			double py = arch ? centerY - radius * Math.cos(a) : centerY + radius * Math.cos(a);
			java.awt.geom.AffineTransform old = g.getTransform();
			g.translate(px, py);
			g.rotate(arch ? a : -a);
			g.setColor(new Color(0, 0, 0, 120));
			g.drawString(ch, (float) (-adv / 2 + 1), (fm.getAscent() - fm.getDescent()) / 2f + 1);
			g.setColor(color);
			g.drawString(ch, (float) (-adv / 2), (fm.getAscent() - fm.getDescent()) / 2f);
			g.setTransform(old);
			angle += adv / radius;
		}

		if (oldAa != null)
		{
			g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, oldAa);
		}
	}

	/** The back of a card, shown while it is being rolled. The picture in the middle is monsterlog_cardback.png. */
	static void paintBack(Graphics2D g, int w, int h)
	{
		double s = w / (double) WIDTH;
		int arc = (int) (18 * s);
		int edge = Math.max(3, (int) Math.round(4 * s));
		java.awt.Shape cardShape = new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, arc, arc);
		java.awt.Shape face = new java.awt.geom.RoundRectangle2D.Double(edge, edge, w - 1 - 2 * edge, h - 1 - 2 * edge, arc - edge, arc - edge);
		g.setPaint(new GradientPaint(0, 0, BROWN.edgeLight, w, h, BROWN.edgeDark));
		g.fill(cardShape);

		// A purple glow behind the picture so the dark robe stands out.
		g.setPaint(new java.awt.RadialGradientPaint(w / 2f, h * 0.45f, (float) (h * 0.62), new float[]{0f, 1f},
			new Color[]{new Color(112, 84, 150), new Color(24, 18, 34)}));
		g.fill(face);

		java.awt.Stroke old = g.getStroke();
		g.setStroke(new java.awt.BasicStroke(Math.max(1f, (float) (1.5 * s))));
		g.setColor(BROWN.line);
		int inset = (int) (10 * s);
		g.drawRoundRect(inset, inset, w - 1 - 2 * inset, h - 1 - 2 * inset, (int) (12 * s), (int) (12 * s));
		g.setStroke(old);

		paintBackArt(g, w, h);
	}

	/** Death, the book and the two curved words, with no card around them, so the binder cover can use them directly. */
	static void paintBackArt(Graphics2D g, int w, int h)
	{
		paintBackArt(g, w, h, 1.0);
	}

	/** Same, with the two words scaled up or down (1.0 is the card's size). */
	static void paintBackArt(Graphics2D g, int w, int h, double words)
	{
		paintBackArt(g, w, h, words, "MONSTER LOG");
	}

	/** Same, with other words along the bottom (the card binder's cover says CARD COLLECTION). */
	static void paintBackArt(Graphics2D g, int w, int h, double words, String bottomWords)
	{
		double s = w / (double) WIDTH;
		int inset = (int) (10 * s);
		java.awt.image.BufferedImage picture = backPicture();

		if (picture != null)
		{
			// Between the word at the top and the words at the bottom, centred.
			double top = inset + (33 + (words - 1) * 24) * s;
			double bottom = h - inset - (40 + (words - 1) * 24) * s;
			double maxW = w - 2 * inset - 14 * s;
			double maxH = bottom - top;
			double scale = Math.min(maxW / picture.getWidth(), maxH / picture.getHeight());
			int pw = (int) Math.round(picture.getWidth() * scale);
			int ph = (int) Math.round(picture.getHeight() * scale);
			Object oldHint = g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.drawImage(picture, (w - pw) / 2, (int) Math.round(top + (maxH - ph) / 2), pw, ph, null);

			if (oldHint != null)
			{
				g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, oldHint);
			}
		}

		// The words curve gently around the figure: the top one arches over it, the bottom one cups under it.
		drawArcText(g, "DEATH'S", w / 2.0, inset + (17 + (words - 1) * 14) * s, 190 * s * words, true, (float) (17 * s * words), Font.BOLD, BROWN.line);
		// Longer bottom words are made a little smaller so they still fit across.
		float bottomSize = (float) (16 * s * words);
		double room = w - 2 * inset - 30 * s;
		FontMetrics bottomMetrics = g.getFontMetrics(g.getFont().deriveFont(Font.BOLD, bottomSize));

		if (bottomMetrics.stringWidth(bottomWords) > room)
		{
			bottomSize = (float) (bottomSize * room / bottomMetrics.stringWidth(bottomWords));
		}

		drawArcText(g, bottomWords, w / 2.0, h - inset - (20 + (words - 1) * 12) * s, 190 * s * words, false, bottomSize, Font.BOLD, BROWN.line);
	}

	private static Color withAlpha(Color c, int alpha)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
	}

	private static Color shade(Color c, double factor)
	{
		return new Color(Math.min(255, (int) (c.getRed() * factor)), Math.min(255, (int) (c.getGreen() * factor)),
			Math.min(255, (int) (c.getBlue() * factor)));
	}

	private static String number(int value)
	{
		return value > 0 ? String.valueOf(value) : "-";
	}

	/** Centers wrapped text in a box (up to maxLines), cutting it short with ... if it still doesn't fit. */
	private static void drawWrapped(Graphics2D g, String text, int x, int y, int w, int h, float size, int maxLines, Color color,
		boolean outline)
	{
		if (text.isEmpty())
		{
			return;
		}

		Font font = g.getFont().deriveFont(Font.ITALIC, Math.max(6f, size));
		FontMetrics fm = g.getFontMetrics(font);
		int maxWidth = w - 4;
		java.util.List<String> lines = new java.util.ArrayList<>();
		StringBuilder line = new StringBuilder();

		for (String word : text.split(" "))
		{
			String attempt = line.length() == 0 ? word : line + " " + word;

			if (fm.stringWidth(attempt) <= maxWidth || line.length() == 0)
			{
				line = new StringBuilder(attempt);
			}
			else
			{
				lines.add(line.toString());
				line = new StringBuilder(word);
			}
		}

		lines.add(line.toString());

		if (lines.size() > maxLines)
		{
			StringBuilder rest = new StringBuilder(lines.get(maxLines - 1));

			for (int i = maxLines; i < lines.size(); i++)
			{
				rest.append(' ').append(lines.get(i));
			}

			String last = rest.toString();

			while (last.length() > 1 && fm.stringWidth(last + "\u2026") > maxWidth)
			{
				last = last.substring(0, last.length() - 1);
			}

			lines.set(maxLines - 1, last.trim() + "\u2026");
		}

		int count = Math.min(maxLines, lines.size());
		int lineH = fm.getHeight();
		int top = y + (h - lineH * count) / 2 + fm.getAscent();
		g.setFont(font);

		for (int i = 0; i < count; i++)
		{
			String shown = lines.get(i);

			while (fm.stringWidth(shown) > maxWidth && shown.length() > 2)
			{
				shown = shown.substring(0, shown.length() - 2) + "\u2026";
			}

			int lx = x + (w - fm.stringWidth(shown)) / 2;
			int ly = top + i * lineH;

			if (outline)
			{
				g.setColor(new Color(0, 0, 0, 200));
				g.drawString(shown, lx + 1, ly + 1);
			}

			g.setColor(color);
			g.drawString(shown, lx, ly);
		}
	}

	/** Centers text in a box, shrinking the font a little if it doesn't fit, and cutting it short as a last resort. */
	private static void drawFitted(Graphics2D g, String text, int x, int y, int w, int h, float size, int style, Color color)
	{
		Font font = g.getFont().deriveFont(style, size);
		FontMetrics fm = g.getFontMetrics(font);
		float min = Math.max(7f, size * 0.7f);

		while (fm.stringWidth(text) > w - 6 && size > min)
		{
			size -= 0.5f;
			font = font.deriveFont(size);
			fm = g.getFontMetrics(font);
		}

		String shown = text;

		while (fm.stringWidth(shown) > w - 6 && shown.length() > 2)
		{
			shown = shown.substring(0, shown.length() - 2) + "…";
			shown = shown.replace("……", "…");
		}

		g.setFont(font);
		g.setColor(color);
		g.drawString(shown, x + (w - fm.stringWidth(shown)) / 2, y + (h + fm.getAscent() - fm.getDescent()) / 2);
	}
}
