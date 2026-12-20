package com.monsterlog;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.Timer;

/**
 * The 2 second book opening shown over a window when it opens: the shut purple book, then the cover swinging open
 * and the pages unfolding while the book fades into the window. A click skips it. It is the window's glass pane, so
 * it covers everything while it plays. The Monster Log uses its own book; the card collection passes in its binder.
 */
final class BookIntro extends JComponent
{
	/** Draws the shut book's front at 0,0, w by h. */
	interface ShutPainter
	{
		void paint(Graphics2D g, Font baseFont, int w, int h);
	}

	/** Draws the open book at 0,0, w by h, and returns where it splits into two halves (the middle of the fold). */
	interface OpenPainter
	{
		int paint(Graphics2D g, int w, int h);
	}

	private static final int TOTAL_MILLIS = 2000;
	// The shut book stays on screen for a moment, then the cover swings open between these times. Halfway through
	// the opening the book starts fading into the log.
	private static final int SWING_FROM = 600;
	private static final int SWING_TO = 1400;
	private static final int FADE_FROM = 1000;

	private final Timer timer = new Timer(15, e -> step());
	private final ShutPainter shutPainter;
	private final OpenPainter openPainter;
	private long start;

	private int laidOutWidth = -1;
	private int laidOutHeight = -1;
	private Rectangle book;
	private int split;
	private BufferedImage cover;
	private BufferedImage leftHalf;
	private BufferedImage rightHalf;
	private BufferedImage openBook;

	/** The Monster Log's own book. */
	BookIntro()
	{
		this(MonsterLogBook::paintShutLog, MonsterLogBook::paintOpenLog);
	}

	BookIntro(ShutPainter shutPainter, OpenPainter openPainter)
	{
		this.shutPainter = shutPainter;
		this.openPainter = openPainter;
		setOpaque(false);
		setFont(new JLabel().getFont());
		// Any click skips it. Being a glass pane with a mouse listener also keeps clicks off the log underneath.
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				finish();
			}
		});
	}

	/** Starts from the shut book. */
	void play()
	{
		start = System.currentTimeMillis();
		setVisible(true);
		timer.start();
		repaint();
	}

	/** Stops and shows the log. */
	void finish()
	{
		timer.stop();
		setVisible(false);
	}

	private void step()
	{
		if (System.currentTimeMillis() - start >= TOTAL_MILLIS)
		{
			finish();
			return;
		}

		repaint();
	}

	/** Makes the pictures of the shut cover and the open book for the window's current size. */
	private void layoutBook()
	{
		int w = getWidth();
		int h = getHeight();

		if (w == laidOutWidth && h == laidOutHeight && openBook != null)
		{
			return;
		}

		laidOutWidth = w;
		laidOutHeight = h;
		int bookH = Math.max(120, Math.min(h - 120, (int) ((w - 120) / 1.45)));
		int bookW = (int) Math.round(bookH * 1.45);
		book = new Rectangle((w - bookW) / 2, (h - bookH) / 2, bookW, bookH);

		openBook = new BufferedImage(bookW, bookH, BufferedImage.TYPE_INT_ARGB);
		Graphics2D og = openBook.createGraphics();
		og.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		og.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		// The game font, like the rest of the window (a new picture would otherwise draw any words in Java's own font).
		og.setFont(getFont());
		split = openPainter.paint(og, bookW, bookH);
		og.dispose();
		leftHalf = openBook.getSubimage(0, 0, split, bookH);
		rightHalf = openBook.getSubimage(split, 0, bookW - split, bookH);

		cover = new BufferedImage(Math.max(1, bookW - split), bookH, BufferedImage.TYPE_INT_ARGB);
		Graphics2D cg = cover.createGraphics();
		cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		cg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		shutPainter.paint(cg, getFont(), cover.getWidth(), bookH);
		cg.dispose();
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		if (getWidth() <= 0 || getHeight() <= 0)
		{
			return;
		}

		layoutBook();
		long t = System.currentTimeMillis() - start;
		double fade = t <= FADE_FROM ? 0 : Math.min(1, (t - FADE_FROM) / (double) (TOTAL_MILLIS - FADE_FROM));
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (1 - fade)));
		OsrsStyle.paintStone(g2, getWidth(), getHeight());

		// Eased so the cover starts and finishes its swing gently.
		double a = Math.max(0, Math.min(1, (t - SWING_FROM) / (double) (SWING_TO - SWING_FROM)));
		a = 0.5 - 0.5 * Math.cos(Math.PI * a);
		paintSwing(g2, a);
		g2.dispose();
	}

	/**
	 * The book from shut (0) to open (1). The book slides from the middle to its open place while the front cover
	 * folds in toward the spine, then the left half of the open book unfolds out from it.
	 */
	private void paintSwing(Graphics2D g, double a)
	{
		int closedX = book.x + (book.width - cover.getWidth()) / 2;
		int splitX = book.x + split;
		int dx = (int) Math.round((1 - a) * (closedX - splitX));
		int top = book.y;
		int h = book.height;
		double lift = Math.sin(Math.PI * a) * 0.03;

		if (a <= 0)
		{
			g.drawImage(cover, closedX, top, null);
			return;
		}

		g.drawImage(rightHalf, splitX + dx, top, null);

		if (a < 0.5)
		{
			shadeUnder(g, new Rectangle(splitX + dx, top, rightHalf.getWidth(), h), 1 - 2 * a);
			int w = (int) Math.round(cover.getWidth() * (1 - 2 * a));
			drawSwinging(g, cover, splitX + dx, top, w, h, lift, a * 2);
		}
		else
		{
			int w = (int) Math.round(leftHalf.getWidth() * (2 * a - 1));
			drawSwinging(g, leftHalf, splitX + dx - w, top, w, h, lift, 2 - a * 2);
		}
	}

	/** A half of the book squeezed to its width as it swings, a little taller in the middle, darker as it stands up. */
	private static void drawSwinging(Graphics2D g, BufferedImage img, int x, int y, int w, int h, double lift, double dark)
	{
		if (w <= 0)
		{
			return;
		}

		int extra = (int) Math.round(h * lift);
		g.drawImage(img, x, y - extra, w, h + extra * 2, null);

		// Darken only the picture, not the clear corners around it.
		BufferedImage shade = new BufferedImage(w, h + extra * 2, BufferedImage.TYPE_INT_ARGB);
		Graphics2D sg = shade.createGraphics();
		sg.drawImage(img, 0, 0, w, h + extra * 2, null);
		sg.setComposite(AlphaComposite.SrcAtop);
		sg.setColor(new Color(20, 8, 26, (int) Math.round(Math.min(1, Math.max(0, dark)) * 120)));
		sg.fillRect(0, 0, w, h + extra * 2);
		sg.dispose();
		g.drawImage(shade, x, y - extra, null);
	}

	/** A soft shadow on the right page, next to the cover as it swings. */
	private static void shadeUnder(Graphics2D g, Rectangle page, double amount)
	{
		int alpha = (int) Math.round(90 * Math.max(0, Math.min(1, amount)));
		g.setPaint(new GradientPaint(page.x, 0, new Color(30, 20, 10, alpha), page.x + page.width, 0, new Color(30, 20, 10, 0)));
		g.fillRect(page.x, page.y, page.width, page.height);
	}
}
