package com.monsterlog;

import java.awt.Color;
import java.awt.Font;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The cards laid out like a card book: three cards across and three down on each page, two pages side by side
 * (one page on a very small window). Cards you own are in full colour; cards you don't have yet sit in their slots
 * greyed out, as a preview. Slots after the last card show the card back. The pages turn with a quick flip.
 * The book only has the pages its cards need.
 */
final class CardBookPanel extends JPanel
{
	interface Listener
	{
		/** A card was clicked. owned says whether the player has it, or it is a greyed preview. */
		void cardClicked(String name, boolean owned);

		void pageChanged();
	}

	private static final int COLS = 3;
	private static final int ROWS = 3;
	private static final int PER_PAGE = COLS * ROWS;

	// Sizes in "card units" (a card is CardTile.WIDTH x CardTile.HEIGHT); everything scales together.
	private static final int GAP = 8;
	private static final int COVER = 22;
	private static final int SPINE = 24;
	private static final double TWO_PAGE_MIN_SCALE = 0.5;
	private static final double MAX_SCALE = 1.15;
	private static final int FLIP_MILLIS = 420;

	private static final Color SLEEVE = new Color(214, 195, 154);
	private static final Color COVER_EDGE = new Color(30, 10, 40);

	private final MonsterLogPlugin plugin;
	private final Listener listener;

	private List<String> cards = Collections.emptyList();
	private Set<String> owned = Collections.emptySet();
	private String emptyText = "";
	private int totalSlots = 2 * PER_PAGE;
	private String selected;
	private int firstSlot = 0;
	private boolean lastTwoPages = true;

	// Greyed previews already drawn, so they aren't turned grey again on every paint. Only the last few are kept.
	private final Map<String, Object[]> greyed = new LinkedHashMap<String, Object[]>(64, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest)
		{
			return size() > 4 * PER_PAGE;
		}
	};

	// Page-turn animation state.
	private Timer timer;
	private boolean animating;
	private long animStart;
	private boolean forward;
	private int newFirst;
	private BufferedImage leftOld;
	private BufferedImage rightOld;
	private BufferedImage leftNew;
	private BufferedImage rightNew;

	private static final class Layout
	{
		boolean twoPages;
		double scale;
		int tileW;
		int tileH;
		int gap;
		int pageW;
		int pageH;
		int cover;
		int spine;
		int bookX;
		int bookY;
		int bookW;
		int bookH;
		int leftX;
		int rightX;
		int pageY;
	}

	CardBookPanel(MonsterLogPlugin plugin, Listener listener)
	{
		this.plugin = plugin;
		this.listener = listener;
		setOpaque(false);

		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (animating || !SwingUtilities.isLeftMouseButton(e))
				{
					return;
				}

				String name = cardAt(e.getPoint());

				if (name != null)
				{
					listener.cardClicked(name, owned.contains(name));
				}
			}
		});

		addMouseMotionListener(new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				setCursor(!animating && cardAt(e.getPoint()) != null
					? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
			}
		});

		// Turns on the hover text: the card's full name (see getToolTipText).
		setToolTipText("");

		addMouseWheelListener(e ->
		{
			if (e.getWheelRotation() > 0)
			{
				next();
			}
			else if (e.getWheelRotation() < 0)
			{
				previous();
			}
		});
	}

	/** Hovering a card shows its full name, since the name on the card is small. Nothing between cards or while a page turns. */
	@Override
	public String getToolTipText(MouseEvent e)
	{
		return animating ? null : cardAt(e.getPoint());
	}

	// ---- What the book shows ----

	/**
	 * Sets the cards to show (already sorted) and which of them the player owns; the rest are greyed previews.
	 * emptyText shows on the first page when there are no cards. Pages are added two at a time, so both sides of
	 * the open book are always there.
	 */
	void setCards(List<String> sortedCards, Set<String> ownedCards, String emptyText)
	{
		cards = sortedCards;
		owned = ownedCards;
		this.emptyText = emptyText;
		int spread = 2 * PER_PAGE;
		totalSlots = (Math.max(1, cards.size()) + spread - 1) / spread * spread;
		firstSlot = aligned(firstSlot);
		stopAnimation();
		repaint();
		listener.pageChanged();
	}

	void setSelected(String name)
	{
		selected = name;
		repaint();
	}

	/** Back to the first page without a flip (used when the sort order, tab or letter changes). */
	void showFirstPage()
	{
		stopAnimation();
		firstSlot = 0;
		repaint();
		listener.pageChanged();
	}

	// ---- Pages ----

	private int pagesShown()
	{
		return lastTwoPages ? 2 : 1;
	}

	private int slotsShown()
	{
		return pagesShown() * PER_PAGE;
	}

	private int aligned(int slot)
	{
		int step = slotsShown();
		int last = (totalSlots - 1) / step * step;
		return Math.max(0, Math.min(last, slot / step * step));
	}

	int pageCount()
	{
		return totalSlots / PER_PAGE;
	}

	/** The page number (from 1) of the left-hand page now showing. */
	int currentPage()
	{
		return firstSlot / PER_PAGE + 1;
	}

	String pageText()
	{
		int a = currentPage();
		int n = pageCount();

		if (pagesShown() == 2 && a + 1 <= n)
		{
			return "Pages " + a + "-" + (a + 1) + " of " + n;
		}

		return "Page " + a + " of " + n;
	}

	boolean canGoBack()
	{
		return firstSlot > 0;
	}

	boolean canGoForward()
	{
		return firstSlot + slotsShown() < totalSlots;
	}

	void previous()
	{
		moveTo(firstSlot - slotsShown());
	}

	void next()
	{
		moveTo(firstSlot + slotsShown());
	}

	private void moveTo(int slot)
	{
		if (animating)
		{
			return;
		}

		int target = aligned(slot);

		if (target == firstSlot)
		{
			return;
		}

		Layout l = bookLayout();

		if (l.pageW <= 0 || !isShowing())
		{
			firstSlot = target;
			repaint();
			listener.pageChanged();
			return;
		}

		forward = target > firstSlot;
		newFirst = target;
		leftOld = pageImage(firstSlot, l, true);
		leftNew = pageImage(target, l, true);
		rightOld = l.twoPages ? pageImage(firstSlot + PER_PAGE, l, false) : null;
		rightNew = l.twoPages ? pageImage(target + PER_PAGE, l, false) : null;
		animating = true;
		animStart = System.nanoTime();
		timer = new Timer(15, e -> tick());
		timer.start();
	}

	private void tick()
	{
		if ((System.nanoTime() - animStart) / 1_000_000L >= FLIP_MILLIS)
		{
			stopAnimation();
			firstSlot = newFirst;
			repaint();
			listener.pageChanged();
			return;
		}

		repaint();
	}

	private void stopAnimation()
	{
		if (timer != null)
		{
			timer.stop();
			timer = null;
		}

		animating = false;
		leftOld = null;
		leftNew = null;
		rightOld = null;
		rightNew = null;
	}

	// ---- Layout ----

	private Layout bookLayout()
	{
		return layoutFor(getWidth(), getHeight(), false);
	}

	/** Where everything goes for a book in a width x height space. twoPages forces two pages whatever the size. */
	private static Layout layoutFor(int width, int height, boolean twoPages)
	{
		double pageUnitsW = COLS * CardTile.WIDTH + (COLS + 1) * GAP;
		double unitsH = ROWS * CardTile.HEIGHT + (ROWS + 1) * GAP + 2 * COVER;
		double w = Math.max(1, width);
		double h = Math.max(1, height);
		double twoScale = Math.min(w / (2 * pageUnitsW + SPINE + 2 * COVER), h / unitsH);
		double oneScale = Math.min(w / (pageUnitsW + 2 * COVER), h / unitsH);

		Layout l = new Layout();
		l.twoPages = twoPages || twoScale >= TWO_PAGE_MIN_SCALE;
		l.scale = Math.max(twoPages ? 0.05 : 0.2, Math.min(MAX_SCALE, l.twoPages ? twoScale : oneScale));
		l.gap = Math.max(3, (int) Math.round(GAP * l.scale));
		l.tileW = (int) Math.round(CardTile.WIDTH * l.scale);
		l.tileH = (int) Math.round(CardTile.HEIGHT * l.scale);
		l.pageW = COLS * l.tileW + (COLS + 1) * l.gap;
		l.pageH = ROWS * l.tileH + (ROWS + 1) * l.gap;
		l.cover = Math.max(6, (int) Math.round(COVER * l.scale));
		l.spine = l.twoPages ? Math.max(8, (int) Math.round(SPINE * l.scale)) : 0;
		l.bookW = (l.twoPages ? 2 * l.pageW + l.spine : l.pageW) + 2 * l.cover;
		l.bookH = l.pageH + 2 * l.cover;
		l.bookX = (width - l.bookW) / 2;
		l.bookY = (height - l.bookH) / 2;
		l.leftX = l.bookX + l.cover;
		l.rightX = l.leftX + l.pageW + l.spine;
		l.pageY = l.bookY + l.cover;
		return l;
	}

	private String cardAt(Point p)
	{
		Layout l = bookLayout();

		for (int page = 0; page < (l.twoPages ? 2 : 1); page++)
		{
			int px = page == 0 ? l.leftX : l.rightX;
			int start = firstSlot + page * PER_PAGE;

			for (int r = 0; r < ROWS; r++)
			{
				for (int c = 0; c < COLS; c++)
				{
					int tx = px + l.gap + c * (l.tileW + l.gap);
					int ty = l.pageY + l.gap + r * (l.tileH + l.gap);
					int slot = start + r * COLS + c;

					if (p.x >= tx && p.x < tx + l.tileW && p.y >= ty && p.y < ty + l.tileH && slot < cards.size())
					{
						return cards.get(slot);
					}
				}
			}
		}

		return null;
	}

	// ---- Painting ----

	@Override
	protected void paintComponent(Graphics graphics)
	{
		super.paintComponent(graphics);
		Graphics2D g = (Graphics2D) graphics.create();
		hints(g);

		Layout l = bookLayout();

		if (l.twoPages != lastTwoPages)
		{
			// The window changed size enough to switch between one and two pages.
			lastTwoPages = l.twoPages;
			stopAnimation();
			firstSlot = aligned(firstSlot);
			SwingUtilities.invokeLater(listener::pageChanged);
		}

		paintCover(g, l);

		if (!animating)
		{
			paintPage(g, firstSlot, l.leftX, l.pageY, l, true);

			if (l.twoPages)
			{
				paintPage(g, firstSlot + PER_PAGE, l.rightX, l.pageY, l, false);
			}

			g.dispose();
			return;
		}

		paintFlip(g, l);
		g.dispose();
	}

	/**
	 * The binder shut, drawn like the Monster Log book: soft purple squares, a grey spine and corners, page edges and
	 * a little of the back cover, with a gold plate saying "Death's Card Collection", a red "Property of Death" stamp
	 * and a note taped on asking for the binder back. Used for the window's opening.
	 */
	static void paintShutBinder(Graphics2D g, Font baseFont, int fullW, int fullH)
	{
		Graphics2D cg = (Graphics2D) g.create();
		cg.setFont(baseFont);
		hints(cg);
		int[] front = MonsterLogBook.paintClosedShell(cg, fullW, fullH);
		int spineW = front[0];
		int cw = front[1];
		int ch = front[2];
		int plateBottom = MonsterLogBook.paintPlate(cg, baseFont, "Death's Card Collection", spineW, cw, ch);

		// "Property of Death" stamped in dark, faded red across the middle of the cover, and a note taped on below asking for
		// the binder back: the address is in slanted writing and the note's stain is on its right.
		MonsterLogBook.paintStamp(cg, baseFont.deriveFont(java.awt.Font.BOLD, 32f), "PROPERTY OF DEATH",
			spineW + (cw - spineW) / 2.0, (plateBottom + ch * 0.55) / 2.0, new Color(150, 18, 18), -8, 0.62f);
		MonsterLogBook.paintNote(cg, baseFont, spineW, cw, ch, 0.73, null,
			new String[] {"If found, please return to:", "Death's Domain", "Edgeville", "Kingdom of Misthalin", "Gielinor"},
			1, null, true, false);
		cg.dispose();
	}

	/**
	 * The binder open at 0,0, w by h, with two pages of card sleeves holding card backs. Used for the window's opening.
	 * Returns where it splits into two halves: the middle of the fold.
	 */
	static int paintOpenBinder(Graphics2D g, int w, int h)
	{
		Layout l = layoutFor(w, h, true);
		hints(g);
		paintCover(g, l);

		for (int page = 0; page < 2; page++)
		{
			int x = page == 0 ? l.leftX : l.rightX;
			paintPaperPage(g, x, l.pageY, l, page == 0);

			for (int r = 0; r < ROWS; r++)
			{
				for (int c = 0; c < COLS; c++)
				{
					int tx = x + l.gap + c * (l.tileW + l.gap);
					int ty = l.pageY + l.gap + r * (l.tileH + l.gap);
					paintSleeve(g, tx, ty, l);
					Graphics2D t = (Graphics2D) g.create();
					t.translate(tx, ty);
					CardTile.paintSoftBack(t, l.tileW, l.tileH);
					t.dispose();
				}
			}
		}

		return l.leftX + l.pageW + l.spine / 2;
	}

	private static void hints(Graphics2D g)
	{
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
	}

	/**
	 * The open binder's cover, like the Monster Log book: soft purple squares, grey corners, the spine binding
	 * showing only at the top and bottom, the fold between the pages, and tan page edges under each page.
	 */
	private static void paintCover(Graphics2D g, Layout l)
	{
		MonsterLogBook.paintSquares(g, l.bookX, l.bookY, l.bookW, l.bookH);
		g.setColor(COVER_EDGE);
		g.setStroke(new java.awt.BasicStroke(2f));
		g.drawRect(l.bookX + 1, l.bookY + 1, l.bookW - 2, l.bookH - 2);

		int pagesBottom = l.pageY + l.pageH;
		int stripGap = Math.max(2, l.cover / 8);
		int stripH = Math.max(5, (int) Math.round(l.cover * 0.45));
		g.setStroke(new java.awt.BasicStroke(1f));
		MonsterLogBook.paintPageEdge(g, l.leftX, l.pageW, pagesBottom + stripGap, stripH);

		if (l.twoPages)
		{
			MonsterLogBook.paintPageEdge(g, l.rightX, l.pageW, pagesBottom + stripGap, stripH);
			int sx = l.leftX + l.pageW;
			MonsterLogBook.paintFold(g, sx, l.pageY, pagesBottom, l.spine);
			MonsterLogBook.paintBinding(g, sx, l.bookY + 2, l.pageY, l.spine);
			MonsterLogBook.paintBinding(g, sx, pagesBottom, l.bookY + l.bookH - 3, l.spine);
		}

		int corner = Math.max(14, (int) Math.round(l.cover * 1.8));
		int x0 = l.bookX;
		int y0 = l.bookY;
		int x1 = l.bookX + l.bookW - 1;
		int y1 = l.bookY + l.bookH - 1;
		MonsterLogBook.corner(g, new int[] {x0, x0 + corner, x0}, new int[] {y0, y0, y0 + corner});
		MonsterLogBook.corner(g, new int[] {x1, x1 - corner, x1}, new int[] {y0, y0, y0 + corner});
		MonsterLogBook.corner(g, new int[] {x0, x0, x0 + corner}, new int[] {y1, y1 - corner, y1});
		MonsterLogBook.corner(g, new int[] {x1, x1, x1 - corner}, new int[] {y1, y1 - corner, y1});
	}

	/** The parchment of one page. leftSide says which edge is next to the spine. */
	private static void paintPaperPage(Graphics2D g, int x, int y, Layout l, boolean leftSide)
	{
		Graphics2D pg = (Graphics2D) g.create(x, y, l.pageW, l.pageH);
		MonsterLogBook.paintPaper(pg, l.pageW, l.pageH, leftSide && l.twoPages);
		pg.setColor(MonsterLogBook.PAPER_EDGE);
		pg.setStroke(new java.awt.BasicStroke(1f));
		pg.drawRect(0, 0, l.pageW - 1, l.pageH - 1);
		pg.dispose();
	}

	/** The clear sleeve a card sits in. */
	private static void paintSleeve(Graphics2D g, int tx, int ty, Layout l)
	{
		g.setColor(SLEEVE);
		g.fillRoundRect(tx - 2, ty - 2, l.tileW + 4, l.tileH + 4, 10, 10);
		g.setColor(MonsterLogBook.PAGE_DARK);
		g.setStroke(new java.awt.BasicStroke(1f));
		g.drawRoundRect(tx - 2, ty - 2, l.tileW + 3, l.tileH + 3, 10, 10);
	}

	/** A parchment page with nine card sleeves. leftSide says which edge is next to the spine. */
	private void paintPage(Graphics2D g, int startSlot, int x, int y, Layout l, boolean leftSide)
	{
		paintPaperPage(g, x, y, l, leftSide);

		for (int r = 0; r < ROWS; r++)
		{
			for (int c = 0; c < COLS; c++)
			{
				int slot = startSlot + r * COLS + c;
				int tx = x + l.gap + c * (l.tileW + l.gap);
				int ty = y + l.gap + r * (l.tileH + l.gap);
				paintSleeve(g, tx, ty, l);

				if (slot >= totalSlots)
				{
					continue;
				}

				Graphics2D t = (Graphics2D) g.create();
				t.translate(tx, ty);

				if (slot < cards.size())
				{
					String name = cards.get(slot);
					BufferedImage picture = plugin.cardPicture(name, this::repaint);

					if (owned.contains(name))
					{
						CardTile.paintCard(t, l.tileW, l.tileH, name, plugin.cardKills(name), picture,
							plugin.cardInfo(name), name.equals(selected), plugin.cardGrade(name));
					}
					else
					{
						// A card not collected yet: its preview, washed out in grey.
						t.drawImage(greyCard(name, picture, l.tileW, l.tileH), 0, 0, null);
					}

					paintSelectionMarks(t, l, name);
				}
				else
				{
					// An empty slot: the back of a card in its softer look.
					CardTile.paintSoftBack(t, l.tileW, l.tileH);
				}

				t.dispose();
			}
		}

		if (cards.isEmpty() && startSlot == 0 && !emptyText.isEmpty())
		{
			// Nothing to show (for example no graded cards yet): say so on the first page.
			Graphics2D t = (Graphics2D) g.create();
			t.setFont(getFont().deriveFont(Font.BOLD, (float) Math.max(14, 20 * l.scale)));
			java.awt.FontMetrics fm = t.getFontMetrics();
			int tw = fm.stringWidth(emptyText);
			int th = fm.getHeight();
			int bx = x + (l.pageW - tw) / 2 - 12;
			int by = y + (l.pageH - th) / 2 - 6;
			t.setColor(new Color(40, 30, 20, 210));
			t.fillRoundRect(bx, by, tw + 24, th + 12, 12, 12);
			t.setColor(MonsterLogBook.PAPER);
			t.drawString(emptyText, bx + 12, by + 6 + fm.getAscent());
			t.dispose();
		}
	}

	/** A card the player doesn't own yet, drawn and turned grey. Kept for a while so it isn't redone on every paint. */
	private BufferedImage greyCard(String name, BufferedImage picture, int w, int h)
	{
		CardArt.Info info = plugin.cardInfo(name);
		Object[] cached = greyed.get(name);

		if (cached != null && cached[0] == picture && cached[1] == info && (int) cached[2] == w * 10000 + h)
		{
			return (BufferedImage) cached[3];
		}

		BufferedImage grey = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
		Graphics2D gg = grey.createGraphics();
		hints(gg);
		gg.setFont(getFont());
		CardTile.paintCard(gg, w, h, name, plugin.cardKills(name), picture, info, false);
		gg.dispose();
		CardTile.toGrey(grey);
		greyed.put(name, new Object[]{picture, info, w * 10000 + h, grey});
		return grey;
	}

	private BufferedImage pageImage(int startSlot, Layout l, boolean leftSide)
	{
		BufferedImage image = new BufferedImage(l.pageW, l.pageH, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setFont(getFont());
		hints(g);
		paintPage(g, startSlot, 0, 0, l, leftSide);
		g.dispose();
		return image;
	}

	/** One frame of the page turn: the turning page squeezes toward the spine, then the next one opens out. */
	private void paintFlip(Graphics2D g, Layout l)
	{
		double progress = Math.min(1.0, (System.nanoTime() - animStart) / 1_000_000.0 / FLIP_MILLIS);

		if (!l.twoPages || rightOld == null)
		{
			// One page: the old page folds away toward the spine side over the new page.
			double sx = 1 - smooth(progress);
			g.drawImage(leftNew, l.leftX, l.pageY, null);
			int w = Math.max(1, (int) Math.round(l.pageW * sx));
			int x = forward ? l.leftX : l.leftX + l.pageW - w;
			drawTurning(g, leftOld, x, l.pageY, w, l.pageH, sx);
			return;
		}

		boolean firstHalf = progress < 0.5;
		double q = firstHalf ? progress * 2 : (progress - 0.5) * 2;
		double open = smooth(q);

		if (forward)
		{
			g.drawImage(leftOld, l.leftX, l.pageY, null);
			g.drawImage(rightNew, l.rightX, l.pageY, null);

			if (firstHalf)
			{
				double sx = 1 - open;
				int w = Math.max(1, (int) Math.round(l.pageW * sx));
				drawTurning(g, rightOld, l.rightX, l.pageY, w, l.pageH, sx);
			}
			else
			{
				int w = Math.max(1, (int) Math.round(l.pageW * open));
				drawTurning(g, leftNew, l.leftX + l.pageW - w, l.pageY, w, l.pageH, open);
			}
		}
		else
		{
			g.drawImage(leftNew, l.leftX, l.pageY, null);
			g.drawImage(rightOld, l.rightX, l.pageY, null);

			if (firstHalf)
			{
				double sx = 1 - open;
				int w = Math.max(1, (int) Math.round(l.pageW * sx));
				drawTurning(g, leftOld, l.leftX + l.pageW - w, l.pageY, w, l.pageH, sx);
			}
			else
			{
				int w = Math.max(1, (int) Math.round(l.pageW * open));
				drawTurning(g, rightNew, l.rightX, l.pageY, w, l.pageH, open);
			}
		}
	}

	/** Draws the turning page squeezed to a width, darker the more it is squeezed. */
	private static void drawTurning(Graphics2D g, BufferedImage image, int x, int y, int w, int h, double openness)
	{
		g.drawImage(image, x, y, w, h, null);
		int shade = (int) Math.round(150 * (1 - openness));

		if (shade > 0)
		{
			g.setColor(new Color(0, 0, 0, Math.min(200, shade)));
			g.fillRect(x, y, w, h);
		}
	}

	private static double smooth(double t)
	{
		double c = Math.max(0, Math.min(1, t));
		return c * c * (3 - 2 * c);
	}

	/**
	 * While a card is picked for grading: it gets a bright glowing outline and a "TO GRADE" tag,
	 * and every other card is dimmed, so the picked one stands out.
	 */
	private void paintSelectionMarks(Graphics2D t, Layout l, String name)
	{
		if (selected == null)
		{
			return;
		}

		double s = l.tileW / (double) CardTile.WIDTH;
		int arc = (int) (12 * s);

		t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		t.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

		if (!name.equals(selected))
		{
			t.setColor(new Color(0, 0, 0, 120));
			t.fillRoundRect(0, 0, l.tileW - 1, l.tileH - 1, arc, arc);
			return;
		}

		// Glow: wide, faint strokes first, then a solid bright one on top.
		java.awt.Stroke old = t.getStroke();
		for (int i = 4; i >= 1; i--)
		{
			t.setStroke(new java.awt.BasicStroke((float) (i * 3.2 * s) + 2f));
			t.setColor(new Color(255, 214, 64, 40 + (4 - i) * 18));
			t.drawRoundRect(0, 0, l.tileW - 1, l.tileH - 1, arc, arc);
		}
		t.setStroke(new java.awt.BasicStroke((float) Math.max(3, 3.5 * s)));
		t.setColor(new Color(255, 236, 120));
		t.drawRoundRect(0, 0, l.tileW - 1, l.tileH - 1, arc, arc);
		t.setStroke(old);

		// A tag across the bottom of the card.
		String text = "TO GRADE";
		java.awt.Font font = t.getFont().deriveFont(java.awt.Font.BOLD, (float) Math.max(10, 15 * s));
		t.setFont(font);
		java.awt.FontMetrics fm = t.getFontMetrics();
		int padX = (int) (10 * s);
		int tw = fm.stringWidth(text) + 2 * padX;
		int th = fm.getHeight() + (int) (4 * s);
		int tx = (l.tileW - tw) / 2;
		int ty = l.tileH - th - (int) (14 * s);
		t.setColor(new Color(255, 214, 64));
		t.fillRoundRect(tx, ty, tw, th, th, th);
		t.setColor(new Color(40, 28, 8));
		t.drawString(text, tx + padX, ty + (th - fm.getHeight()) / 2 + fm.getAscent());
	}
}
