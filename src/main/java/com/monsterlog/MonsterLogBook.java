package com.monsterlog;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Drawing pieces shared by the plugin's books: the shut purple book with its plate, note and stamp (used on the
 * card binder), the open book's parchment, edges, binding and fold, the paper grain, blood stains, and the
 * card-back picture of Death. The Monster Log window itself is MonsterLogWindow.
 */
final class MonsterLogBook
{
	private static final int TILE = 40;
	private static final int CORNER = 40;
	// The open book: the purple cover showing around the pages, the fold between them and the page edges at the bottom.
	private static final int COVER_TOP = 28;
	private static final int COVER_SIDE = 30;
	private static final int STRIP = 14;
	private static final int COVER_BOTTOM = 28 + STRIP + 4;
	static final int GUTTER = 24;

	private static final Color PURPLE = new Color(59, 19, 78);
	private static final Color COVER_EDGE = new Color(30, 10, 40);
	private static final Color METAL = new Color(127, 127, 126);
	private static final Color METAL_LIGHT = new Color(170, 170, 170);
	private static final Color METAL_DARK = new Color(62, 62, 62);
	static final Color PAPER = new Color(229, 212, 175);
	static final Color PAPER_EDGE = new Color(120, 98, 66);
	static final Color PAGE_TAN = new Color(205, 180, 135);
	static final Color PAGE_LINE = new Color(184, 160, 116);
	static final Color PAGE_DARK = new Color(150, 128, 92);
	static final Color BROWN_INK = new Color(72, 54, 34);
	static final Color LETTER_INK = new Color(120, 30, 20);
	private static final Color GOLD = new Color(178, 148, 62);
	private static final Color GOLD_DARK = new Color(120, 96, 36);
	private static final Color GOLD_LIGHT = new Color(214, 186, 100);

	private static TexturePaint grain;
	private static BufferedImage deathPicture;
	private static boolean deathPictureTried;

	private MonsterLogBook()
	{
	}

	/** The front of the shut Monster Log: the shut book with its gold plate and Death's taped note. */
	static void paintShutLog(Graphics2D g, Font baseFont, int w, int h)
	{
		int[] front = paintClosedShell(g, w, h);
		paintPlate(g, baseFont, "Death's Monster Log", front[0], front[1], front[2]);
		paintNote(g, baseFont, front[0], front[1], front[2], 0.61, "Dear mortal,",
			new String[] {"Please return the log to my office when finished."}, 1, "- Death", false, false);
	}

	/**
	 * The open book, drawn at 0,0, w by h: purple cover, two parchment pages (Death faded into the right one), the
	 * fold and spine binding between them, page edges along the bottom and grey corners. Returns where it splits into
	 * two halves: the middle of the fold.
	 */
	static int paintOpenLog(Graphics2D g, int w, int h)
	{
		int pageW = Math.max(40, (w - COVER_SIDE * 2 - GUTTER) / 2);
		int pageH = Math.max(40, h - COVER_TOP - COVER_BOTTOM);
		int x = (w - (pageW * 2 + GUTTER)) / 2;
		int y = COVER_TOP;
		int gutterX = x + pageW;

		paintSquares(g, 0, 0, w, h);
		g.setColor(COVER_EDGE);
		g.setStroke(new BasicStroke(2f));
		g.drawRect(1, 1, w - 2, h - 2);

		for (int px : new int[] {x, gutterX + GUTTER})
		{
			paintPageEdge(g, px, pageW, y + pageH + 4, STRIP);
			Graphics2D pg = (Graphics2D) g.create(px, y, pageW, pageH);
			paintPaper(pg, pageW, pageH, px == x);

			if (px != x)
			{
				paintFadedDeath(pg, pageW, pageH);
			}

			pg.setColor(PAPER_EDGE);
			pg.setStroke(new BasicStroke(1f));
			pg.drawRect(0, 0, pageW - 1, pageH - 1);
			pg.dispose();
		}

		paintBinding(g, gutterX, 2, y, GUTTER);
		paintBinding(g, gutterX, y + pageH, h - 3, GUTTER);
		paintFold(g, gutterX, y, y + pageH, GUTTER);
		corner(g, new int[] {0, CORNER, 0}, new int[] {0, 0, CORNER});
		corner(g, new int[] {w - 1, w - 1 - CORNER, w - 1}, new int[] {0, 0, CORNER});
		corner(g, new int[] {0, 0, CORNER}, new int[] {h - 1, h - 1 - CORNER, h - 1});
		corner(g, new int[] {w - 1, w - 1, w - 1 - CORNER}, new int[] {h - 1, h - 1 - CORNER, h - 1});
		return gutterX + GUTTER / 2;
	}

	/**
	 * The shut book without anything on its front: back cover, page edges, the front cover's soft purple squares,
	 * grey spine and grey corners. Also used by the card binder. Returns the spine's width and the front cover's
	 * width and height.
	 */
	static int[] paintClosedShell(Graphics2D g, int w, int h)
	{
		int cw = w - 20;
		int ch = h - 20;
		int backX = 12;
		int backY = 16;
		int spineW = Math.max(16, cw / 11);

		// Everything behind the front cover stays inside the book's outline: the left side slants from the front
		// cover's bottom-left corner down to the back cover's.
		Graphics2D bg = (Graphics2D) g.create();
		bg.clip(new Polygon(new int[] {0, w, w, backX, 0}, new int[] {0, 0, h, h, ch}, 5));

		// The back cover, just showing past the pages, with its metal corners tucked under them.
		bg.setColor(scale(PURPLE, 0.82f));
		bg.fillRect(backX, backY, w - backX, h - backY);
		bg.setColor(COVER_EDGE);
		bg.setStroke(new BasicStroke(2f));
		bg.drawRect(backX + 1, backY + 1, w - backX - 2, h - backY - 2);

		// The spine carries on along the back cover's left side.
		for (int i = 0; i < spineW; i++)
		{
			int v = (int) Math.round((112 + 22 * Math.sin((i + 0.5) / spineW * Math.PI)) * 0.88);
			bg.setColor(new Color(v, v, v - 1));
			bg.drawLine(backX + i, backY, backX + i, h - 1);
		}

		bg.setColor(METAL_DARK);
		bg.setStroke(new BasicStroke(1f));
		bg.drawLine(backX + spineW - 1, backY, backX + spineW - 1, h - 1);
		bg.drawLine(backX, h - 1, backX + spineW - 1, h - 1);
		corner(bg, new int[] {w - 1, w - 1 - CORNER, w - 1}, new int[] {backY, backY, backY + CORNER});
		corner(bg, new int[] {w - 1, w - 1, w - 1 - CORNER}, new int[] {h - 1, h - 1 - CORNER, h - 1});

		// The pages between the covers, showing along the bottom right up to the spine, and down the right side.
		int pagesLeft = 0;
		int pagesTop = backY + 6;
		int pagesRight = cw + 8;
		int pagesBottom = ch + 8;
		bg.setColor(PAGE_TAN);
		bg.fillRect(pagesLeft, pagesTop, pagesRight - pagesLeft, pagesBottom - pagesTop);
		bg.setColor(PAGE_LINE);
		bg.setStroke(new BasicStroke(1f));

		for (int k = 3; k <= 6; k += 3)
		{
			bg.drawPolyline(new int[] {pagesRight - k, pagesRight - k, pagesLeft},
				new int[] {pagesTop + 2, pagesBottom - k, pagesBottom - k}, 3);
		}

		bg.setColor(PAGE_DARK);
		bg.drawLine(pagesRight - 1, pagesTop, pagesRight - 1, pagesBottom - 1);
		bg.drawLine(pagesLeft, pagesBottom - 1, pagesRight - 1, pagesBottom - 1);
		bg.dispose();

		// The front cover, with the squares kept soft.
		paintSquares(g, 0, 0, cw, ch);
		g.setColor(COVER_EDGE);
		g.setStroke(new BasicStroke(2f));
		g.drawRect(1, 1, cw - 2, ch - 2);

		// Grey spine down the left of the front cover.
		for (int i = 0; i < spineW; i++)
		{
			int v = (int) Math.round(112 + 22 * Math.sin((i + 0.5) / spineW * Math.PI));
			g.setColor(new Color(v, v, v - 1));
			g.drawLine(i, 0, i, ch - 1);
		}

		g.setStroke(new BasicStroke(2f));
		g.setColor(METAL_LIGHT);
		g.drawLine(1, 0, 1, ch - 1);
		g.setColor(METAL_DARK);
		g.drawLine(spineW - 1, 0, spineW - 1, ch - 1);

		// The rounded back of the spine, seen edge-on: a thin grey strip from the front cover down to the back cover.
		Polygon wrap = new Polygon(new int[] {0, 4, backX + 4, backX}, new int[] {ch, ch, h, h}, 4);
		g.setColor(new Color(100, 100, 98));
		g.fillPolygon(wrap);
		g.setColor(METAL_DARK);
		g.setStroke(new BasicStroke(1f));
		g.drawLine(0, ch, backX, h - 1);

		// Grey corners on the right.
		corner(g, new int[] {cw - 1, cw - 1 - CORNER, cw - 1}, new int[] {0, 0, CORNER});
		corner(g, new int[] {cw - 1, cw - 1, cw - 1 - CORNER}, new int[] {ch - 1, ch - 1 - CORNER, ch - 1});
		return new int[] {spineW, cw, ch};
	}

	/** The gold plate near the top of the front cover, with a name on it. Returns the plate's bottom edge. */
	static int paintPlate(Graphics2D g, Font baseFont, String name, int spineW, int cw, int ch)
	{
		int plateW = (int) Math.round((cw - spineW) * 0.8);
		int plateH = 60;
		int plateX = spineW + (cw - spineW - plateW) / 2;
		int plateY = (int) Math.round(ch * 0.12);
		g.setColor(GOLD);
		g.fillRect(plateX, plateY, plateW, plateH);
		g.setColor(GOLD_LIGHT);
		g.fillRect(plateX, plateY, plateW, 2);
		g.fillRect(plateX, plateY, 2, plateH);
		g.setColor(GOLD_DARK);
		g.fillRect(plateX, plateY + plateH - 2, plateW, 2);
		g.fillRect(plateX + plateW - 2, plateY, 2, plateH);

		Font font = baseFont.deriveFont(Font.BOLD, 32f);
		FontMetrics fm = g.getFontMetrics(font);

		for (float size : new float[] {24f, 16f})
		{
			if (fm.stringWidth(name) <= plateW - 16)
			{
				break;
			}

			font = font.deriveFont(size);
			fm = g.getFontMetrics(font);
		}

		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setFont(font);
		g.setColor(new Color(70, 48, 14));
		g.drawString(name, plateX + (plateW - fm.stringWidth(name)) / 2, plateY + (plateH - fm.getHeight()) / 2 + fm.getAscent());
		return plateY + plateH;
	}

	/**
	 * A parchment note taped to the front cover, with a dried blood stain on a bottom corner: a heading, lines of
	 * writing (each wrapped to fit; those from italicFrom on are slanted) and an optional signature in the bottom
	 * right. It grows taller if the writing needs it. With stamped set, the heading is a red rubber stamp instead of
	 * writing; a null heading leaves it out. Also used on the card binder's cover.
	 */
	static void paintNote(Graphics2D g, Font baseFont, int spineW, int cw, int ch, double centerY,
		String heading, String[] paragraphs, int italicFrom, String sign, boolean stainOnRight, boolean stamped)
	{
		// The note is tilted, so the words are drawn a little bigger than the usual 16 to stay easy to read.
		Font bold = baseFont.deriveFont(Font.BOLD, 20f);
		Font plain = baseFont.deriveFont(Font.PLAIN, 20f);
		FontMetrics bm = g.getFontMetrics(bold);
		FontMetrics pm = g.getFontMetrics(plain);
		int nw = (int) Math.round((cw - spineW) * 0.68);
		int pad = Math.max(12, nw / 13);
		List<String> lines = new ArrayList<>();
		int firstItalicLine = Integer.MAX_VALUE;

		for (int p = 0; p < paragraphs.length; p++)
		{
			if (p == italicFrom)
			{
				firstItalicLine = lines.size();
			}

			lines.addAll(wrap(paragraphs[p], pm, nw - pad * 2));
		}

		// Slanted writing, made by leaning the letters over (the game font has no italic of its own).
		Font slanted = plain.deriveFont(java.awt.geom.AffineTransform.getShearInstance(-0.22, 0));

		int headingH = heading == null ? -8 - bm.getAscent() + pm.getAscent() : stamped ? bm.getHeight() + 22 : bm.getHeight();
		int needed = pad + bm.getAscent() + headingH + 8 + Math.max(0, lines.size() - 1) * (pm.getHeight() + 2)
			+ pm.getDescent() + (sign != null ? 6 + bm.getHeight() + pad : pad);
		int nh = Math.max((int) Math.round(nw * 0.62), needed);
		double cx = spineW + (cw - spineW) / 2.0;
		double cy = ch * centerY;
		double angle = Math.toRadians(-2.5);

		Graphics2D ng = (Graphics2D) g.create();
		ng.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		ng.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		ng.translate(cx, cy);
		ng.rotate(angle);
		int x0 = -nw / 2;
		int y0 = -nh / 2;

		// Shadow, paper (the same parchment and grain as the pages) and a darker edge.
		ng.setColor(new Color(0, 0, 0, 95));
		ng.fillRect(x0 + 4, y0 + 6, nw, nh);
		ng.setColor(PAPER);
		ng.fillRect(x0, y0, nw, nh);
		ng.setPaint(grain());
		ng.fillRect(x0, y0, nw, nh);

		for (int i = 0; i < 6; i++)
		{
			ng.setColor(new Color(115, 85, 40, 12));
			ng.drawRect(x0 + i, y0 + i, nw - 1 - i * 2, nh - 1 - i * 2);
		}

		// The stain soaks into the bottom left corner.
		Graphics2D sg = (Graphics2D) ng.create();
		sg.clipRect(x0, y0, nw, nh);
		paintStain(sg, x0 + nw * (stainOnRight ? 0.9 : 0.1), y0 + nh * 0.85, nh * 0.18, new Random(11), 78);
		sg.dispose();

		ng.setColor(PAGE_DARK);
		ng.setStroke(new BasicStroke(1.3f));
		ng.drawRect(x0, y0, nw - 1, nh - 1);

		// The message.
		int y = y0 + pad + bm.getAscent();

		if (heading == null)
		{
			y = y0 + pad + pm.getAscent();
		}
		else if (stamped)
		{
			paintStamp(ng, bold, heading.toUpperCase(), x0 + nw / 2.0, y0 + pad + (bm.getHeight() + 14) / 2.0,
				new Color(176, 24, 24), -6, 0.85f);
			y += headingH + 8;
		}
		else
		{
			ng.setFont(bold);
			ng.setColor(LETTER_INK);
			ng.drawString(heading, x0 + pad, y);
			y += bm.getHeight() + 8;
		}

		ng.setFont(plain);
		ng.setColor(BROWN_INK);

		for (int i = 0; i < lines.size(); i++)
		{
			ng.setFont(i >= firstItalicLine ? slanted : plain);
			ng.drawString(lines.get(i), x0 + pad, y);
			y += pm.getHeight() + 2;
		}

		if (sign != null)
		{
			ng.setFont(bold);
			ng.setColor(LETTER_INK);
			ng.drawString(sign, x0 + nw - pad - bm.stringWidth(sign), y0 + nh - pad - bm.getDescent());
		}

		// Two strips of tape over the top corners.
		tape(ng, x0 + 8, y0 + 6, -38, nw);
		tape(ng, x0 + nw - 8, y0 + 6, 38, nw);
		ng.dispose();
	}

	/** A rubber stamp: words in a double-lined box, a little crooked and worn where the ink didn't take. */
	static void paintStamp(Graphics2D g, Font font, String words, double cx, double cy, Color ink, double degrees, float opacity)
	{
		FontMetrics fm = g.getFontMetrics(font);
		int w = fm.stringWidth(words) + 24;
		int h = fm.getHeight() + 14;
		BufferedImage img = new BufferedImage(w + 4, h + 4, BufferedImage.TYPE_INT_ARGB);
		Graphics2D ig = img.createGraphics();
		ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		ig.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		ig.setColor(ink);
		ig.setStroke(new BasicStroke(2.4f));
		ig.drawRoundRect(2, 2, w - 1, h - 1, 8, 8);
		ig.setStroke(new BasicStroke(1f));
		ig.drawRoundRect(6, 6, w - 9, h - 9, 5, 5);
		ig.setFont(font);
		ig.drawString(words, 2 + (w - fm.stringWidth(words)) / 2, 2 + (h - fm.getHeight()) / 2 + fm.getAscent());

		// Worn spots where the ink didn't take.
		ig.setComposite(AlphaComposite.getInstance(AlphaComposite.DST_OUT));
		Random random = new Random(23);

		for (int i = 0; i < w * h / 9; i++)
		{
			ig.setColor(new Color(0, 0, 0, 40 + random.nextInt(170)));
			int size = random.nextInt(4) == 0 ? 2 : 1;
			ig.fillRect(random.nextInt(w + 4), random.nextInt(h + 4), size, size);
		}

		ig.dispose();

		Graphics2D sg = (Graphics2D) g.create();
		sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		sg.translate(cx, cy);
		sg.rotate(Math.toRadians(degrees));
		sg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, opacity));
		sg.drawImage(img, -img.getWidth() / 2, -img.getHeight() / 2, null);
		sg.dispose();
	}

	private static void tape(Graphics2D g, double x, double y, double degrees, int noteW)
	{
		Graphics2D tg = (Graphics2D) g.create();
		tg.translate(x, y);
		tg.rotate(Math.toRadians(degrees));
		int tw = Math.max(36, noteW / 4);
		int th = Math.max(12, tw / 3);
		java.awt.geom.Path2D.Double strip = new java.awt.geom.Path2D.Double();
		strip.moveTo(-tw / 2.0, -th / 2.0);

		// Torn ends: a little zigzag down each short side.
		for (int i = 1; i <= 5; i++)
		{
			strip.lineTo(-tw / 2.0 + (i % 2 == 1 ? 2 : 0), -th / 2.0 + i * th / 5.0);
		}

		strip.lineTo(tw / 2.0, th / 2.0);

		for (int i = 1; i <= 5; i++)
		{
			strip.lineTo(tw / 2.0 - (i % 2 == 1 ? 2 : 0), th / 2.0 - i * th / 5.0);
		}

		strip.closePath();
		tg.setColor(new Color(237, 227, 199, 184));
		tg.fill(strip);
		tg.setColor(new Color(153, 133, 97, 140));
		tg.setStroke(new BasicStroke(0.8f));
		tg.draw(strip);
		tg.dispose();
	}

	/** Splits words into lines that fit the width. */
	private static List<String> wrap(String text, FontMetrics fm, int width)
	{
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();

		for (String word : text.split(" "))
		{
			String next = line.length() == 0 ? word : line + " " + word;

			if (fm.stringWidth(next) > width && line.length() > 0)
			{
				lines.add(line.toString());
				line = new StringBuilder(word);
			}
			else
			{
				line = new StringBuilder(next);
			}
		}

		if (line.length() > 0)
		{
			lines.add(line.toString());
		}

		return lines;
	}

	/** A dried blood stain: a few soft, uneven splotches and some small drops beside them. */
	static void paintStain(Graphics2D g, double x, double y, double r, Random random, int alpha)
	{
		Color blood = new Color(107, 10, 10, alpha);
		g.setColor(blood);
		g.fill(splotch(x, y, r, random, 0.28));
		g.fill(splotch(x - r * 0.13, y + r * 0.07, r * 0.73, random, 0.28));
		g.setColor(new Color(107, 10, 10, Math.min(255, alpha + 12)));
		g.fill(splotch(x + r * 0.07, y + r * 0.13, r * 0.43, random, 0.28));

		int drops = 3 + random.nextInt(3);

		for (int i = 0; i < drops; i++)
		{
			double a = -Math.PI / 2 + random.nextDouble() * Math.PI * 0.8;
			double d = r * (1.2 + random.nextDouble() * 1.0);
			double dr = r * (0.06 + random.nextDouble() * 0.09);
			g.setColor(new Color(107, 10, 10, Math.min(255, alpha + 35)));
			g.fill(splotch(x + Math.cos(a) * d, y + Math.sin(a) * d, dr, random, 0.2));
		}
	}

	/** An uneven round shape with smooth edges. */
	private static java.awt.Shape splotch(double x, double y, double r, Random random, double rough)
	{
		int n = 18;
		double[] px = new double[n];
		double[] py = new double[n];

		for (int i = 0; i < n; i++)
		{
			double t = i * Math.PI * 2 / n;
			double rr = r * (1 + (random.nextDouble() * 2 - 1) * rough);
			px[i] = x + rr * Math.cos(t);
			py[i] = y + rr * Math.sin(t) * 0.85;
		}

		java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();
		path.moveTo((px[n - 1] + px[0]) / 2, (py[n - 1] + py[0]) / 2);

		for (int i = 0; i < n; i++)
		{
			int j = (i + 1) % n;
			path.quadTo(px[i], py[i], (px[i] + px[j]) / 2, (py[i] + py[j]) / 2);
		}

		path.closePath();
		return path;
	}

	/** The tan edges of the pages, showing under a page of the open book. */
	static void paintPageEdge(Graphics2D g, int pageX, int pageW, int y, int h)
	{
		int line1 = y + (int) Math.round(h * 5 / 14.0);
		int line2 = y + (int) Math.round(h * 9 / 14.0);
		g.setColor(PAGE_TAN);
		g.fillRect(pageX - 2, y, pageW + 4, h);
		g.setColor(PAGE_LINE);
		g.drawLine(pageX, line1, pageX + pageW - 1, line1);
		g.drawLine(pageX, line2, pageX + pageW - 1, line2);
		g.setColor(PAGE_DARK);
		g.setStroke(new BasicStroke(1f));
		g.drawRect(pageX - 2, y, pageW + 3, h - 1);
	}

	/** Purple with large soft squares, each a slightly different shade, with faint seams between them. */
	static void paintSquares(Graphics2D g, int x, int y, int w, int h)
	{
		g.setColor(PURPLE);
		g.fillRect(x, y, w, h);
		Graphics2D cg = (Graphics2D) g.create(x, y, w, h);

		for (int ty = 0; ty * TILE < h; ty++)
		{
			for (int tx = 0; tx * TILE < w; tx++)
			{
				int hash = (tx * 73856093) ^ (ty * 19349663);
				float shade = ((hash >>> 8) & 0xFF) / 255f * 0.06f - 0.03f;
				cg.setColor(scale(PURPLE, 1 + shade));
				cg.fillRect(tx * TILE, ty * TILE, TILE, TILE);
			}
		}

		cg.setColor(scale(PURPLE, 0.95f));

		for (int sx = 0; sx < w; sx += TILE)
		{
			cg.fillRect(sx, 0, 1, h);
		}

		for (int sy = 0; sy < h; sy += TILE)
		{
			cg.fillRect(0, sy, w, 1);
		}

		cg.dispose();
	}

	static void corner(Graphics2D g, int[] xs, int[] ys)
	{
		Polygon p = new Polygon(xs, ys, 3);
		g.setColor(METAL);
		g.fillPolygon(p);
		g.setColor(new Color(165, 165, 165));
		g.setStroke(new BasicStroke(1.5f));
		g.drawPolygon(p);
	}

	/** A piece of the grey spine binding, width wide, from y0 to y1. */
	static void paintBinding(Graphics2D g, int x, int y0, int y1, int width)
	{
		if (y1 <= y0)
		{
			return;
		}

		for (int i = 0; i < width; i++)
		{
			int v = (int) Math.round(112 + 22 * Math.sin((i + 0.5) / width * Math.PI));
			g.setColor(new Color(v, v, v - 1));
			g.drawLine(x + i, y0, x + i, y1);
		}

		g.setStroke(new BasicStroke(2f));
		g.setColor(METAL_LIGHT);
		g.drawLine(x + 1, y0, x + 1, y1);
		g.drawLine(x, y0 + 1, x + width - 1, y0 + 1);
		g.setColor(METAL_DARK);
		g.drawLine(x + width - 1, y0, x + width - 1, y1);
		g.drawLine(x, y1 - 1, x + width - 1, y1 - 1);
	}

	/** The fold where two pages meet, width wide: darkest in the middle. */
	static void paintFold(Graphics2D g, int x, int y0, int y1, int width)
	{
		for (int i = 0; i < width; i++)
		{
			double t = Math.abs(i - (width - 1) / 2.0) / ((width - 1) / 2.0);
			g.setColor(new Color((int) (120 + 70 * t), (int) (98 + 64 * t), (int) (66 + 50 * t)));
			g.drawLine(x + i, y0, x + i, y1 - 1);
		}
	}

	/** Parchment with a faint grain, darker toward the spine as if the page curves into the binding. Drawn at 0,0. */
	static void paintPaper(Graphics2D g, int w, int h, boolean leftSide)
	{
		g.setColor(PAPER);
		g.fillRect(0, 0, w, h);
		g.setPaint(grain());
		g.fillRect(0, 0, w, h);

		int spineX = leftSide ? w : 0;
		int fade = leftSide ? w - 44 : 44;
		g.setPaint(new GradientPaint(spineX, 0, new Color(60, 40, 10, 62), fade, 0, new Color(60, 40, 10, 0)));
		g.fillRect(0, 0, w, h);
	}

	/** Death's picture (the card-back picture) in the middle of a page, faded into the paper, like the old book's blank pages. */
	private static void paintFadedDeath(Graphics2D g, int w, int h)
	{
		BufferedImage source = deathPicture();

		if (source == null)
		{
			return;
		}

		int maxW = (int) Math.round((w - 60) * 0.8);
		int maxH = (int) Math.round((h - 60) * 0.8);
		double scale = Math.min(maxW / (double) source.getWidth(), maxH / (double) source.getHeight());
		int pw = Math.max(1, (int) Math.round(source.getWidth() * scale));
		int ph = Math.max(1, (int) Math.round(source.getHeight() * scale));

		// Shrunk in halves so it stays smooth, then made see-through.
		BufferedImage img = source;

		while (img.getWidth() >= pw * 2 && img.getHeight() >= ph * 2)
		{
			img = resized(img, img.getWidth() / 2, img.getHeight() / 2, 1f);
		}

		g.drawImage(resized(img, pw, ph, 0.2f), (w - pw) / 2, (h - ph) / 2, null);
	}

	private static BufferedImage resized(BufferedImage src, int w, int h, float alpha)
	{
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	/** The card-back picture (monsterlog_cardback.png), loaded once. Null if it can't be read. */
	static synchronized BufferedImage deathPicture()
	{
		if (!deathPictureTried)
		{
			deathPictureTried = true;

			try (java.io.InputStream in = MonsterLogBook.class.getResourceAsStream("monsterlog_cardback.png"))
			{
				if (in != null)
				{
					deathPicture = javax.imageio.ImageIO.read(in);
				}
			}
			catch (java.io.IOException | RuntimeException e)
			{
				// The pages then stay plain.
				deathPicture = null;
			}
		}

		return deathPicture;
	}

	private static Color scale(Color c, float f)
	{
		return new Color(Math.min(255, Math.round(c.getRed() * f)), Math.min(255, Math.round(c.getGreen() * f)), Math.min(255, Math.round(c.getBlue() * f)));
	}

	/** A faint paper grain, made once and tiled. */
	static TexturePaint grain()
	{
		if (grain == null)
		{
			BufferedImage img = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB);
			Random random = new Random(7);

			for (int y = 0; y < img.getHeight(); y++)
			{
				for (int x = 0; x < img.getWidth(); x++)
				{
					int a = random.nextInt(14);
					img.setRGB(x, y, random.nextBoolean() ? (a << 24) | 0x5a4020 : (a << 24) | 0xfff4dc);
				}
			}

			grain = new TexturePaint(img, new Rectangle(0, 0, img.getWidth(), img.getHeight()));
		}

		return grain;
	}
}