package com.monsterlog;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.IntConsumer;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * The Monster Log window's list, drawn as an open purple book like the plugin's logo: two parchment pages,
 * a grey spine binding at the top and bottom, grey corner pieces and page edges along the bottom.
 * Every letter starts on a left page with its letter, count and progress bar, and its monsters run on
 * across as many pages as they need. Pages turn with an animation, and the book can be closed and opened.
 */
final class MonsterLogBook extends JPanel
{
	/** One monster on a page. */
	static final class Entry
	{
		final String name;
		final int count;
		final long loot;

		Entry(String name, int count, long loot)
		{
			this.name = name;
			this.count = count;
			this.loot = loot;
		}
	}

	/** A letter (or a sorted list) and its monsters. group is the letter's place in the list on the left, or -1. */
	static final class Section
	{
		final int group;
		final String title;
		final String countText;
		final double fraction;
		final List<Entry> entries;

		Section(int group, String title, String countText, double fraction, List<Entry> entries)
		{
			this.group = group;
			this.title = title;
			this.countText = countText;
			this.fraction = fraction;
			this.entries = entries;
		}
	}

	/** Something that shows the right-click menu for a monster. */
	interface RowMenu
	{
		void show(Component invoker, int x, int y, String name);
	}

	/** One page: a run of a section's monsters. section is -1 for an empty page. */
	private static final class Page
	{
		final int section;
		final int start;
		final int end;
		final boolean head;

		Page(int section, int start, int end, boolean head)
		{
			this.section = section;
			this.start = start;
			this.end = end;
			this.head = head;
		}
	}

	/** Where everything sits for the current size. */
	private static final class Geo
	{
		Rectangle book;
		Rectangle left;
		Rectangle right;
		int gutterX;
	}

	private static final int ROW = 32;
	private static final int HEAD = 96;
	private static final int FOOT = 26;
	private static final int TOP_PAD = 6;
	private static final int EDGE = 40;
	private static final int INSET = 10;
	private static final int COVER_TOP = 28;
	private static final int COVER_SIDE = 30;
	private static final int STRIP = 14;
	private static final int COVER_BOTTOM = 28 + STRIP + 4;
	private static final int GUTTER = 24;
	private static final int TILE = 40;
	private static final int CORNER = 40;
	private static final int TURN_MILLIS = 520;
	private static final int SWING_MILLIS = 1100;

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
	private static final Color ROW_LINE = new Color(196, 176, 136);
	private static final Color DONE_INK = new Color(24, 112, 32);
	private static final Color TODO_INK = new Color(165, 35, 30);
	static final Color BROWN_INK = new Color(72, 54, 34);
	// Dark gold for loot values, readable on the parchment.
	private static final Color LOOT_INK = new Color(140, 88, 8);
	static final Color LETTER_INK = new Color(120, 30, 20);
	private static final Color BAR_DONE = new Color(60, 150, 60);
	private static final Color BAR_TODO = new Color(185, 70, 60);
	private static final Color BAR_FRAME = new Color(90, 70, 45);
	private static final Color GOLD = new Color(178, 148, 62);
	private static final Color GOLD_DARK = new Color(120, 96, 36);
	private static final Color GOLD_LIGHT = new Color(214, 186, 100);

	private static TexturePaint grain;
	private static BufferedImage deathPicture;
	private static boolean deathPictureTried;
	private BufferedImage fadedDeath;

	private final RowMenu rowMenu;
	private final IntConsumer onGroupShown;
	private Runnable onChange;

	private List<Section> sections = Collections.emptyList();
	private final List<Page> pages = new ArrayList<>();
	private boolean dirty = true;
	private int laidOutWidth = -1;
	private int laidOutHeight = -1;
	private int spread = 0;

	// Where to stay when the pages are laid out again: the section shown and the first monster on its left page.
	private String anchorTitle = null;
	private int anchorRow = 0;
	private int anchorGroup = -1;

	// The page turn.
	private final Timer timer;
	private long turnStart;
	private boolean turnForward;
	private BufferedImage oldLeft;
	private BufferedImage oldRight;
	private BufferedImage newLeft;
	private BufferedImage newRight;

	// Opening and closing: 0 is shut, 1 is open.
	private final Timer swingTimer;
	private double openAmount = 1;
	private double swingFrom;
	private double swingTo;
	private long swingStart;
	private BufferedImage openLeftHalf;
	private BufferedImage openRightHalf;
	private BufferedImage frontCover;

	MonsterLogBook(RowMenu rowMenu, IntConsumer onGroupShown)
	{
		this.rowMenu = rowMenu;
		this.onGroupShown = onGroupShown;
		setOpaque(false);
		setFocusable(true);

		timer = new Timer(15, e ->
		{
			if (System.currentTimeMillis() - turnStart >= TURN_MILLIS)
			{
				endTurn();
			}

			repaint();
		});

		MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				requestFocusInWindow();

				if (e.isPopupTrigger())
				{
					showMenu(e);
				}
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				if (e.isPopupTrigger())
				{
					showMenu(e);
				}
			}

			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() != MouseEvent.BUTTON1)
				{
					return;
				}

				if (!isOpen())
				{
					if (openAmount <= 0 && closedRect().contains(e.getPoint()))
					{
						open();
					}

					return;
				}

				int tab = tabAt(e.getPoint());

				if (tab >= 0)
				{
					turnTo(spreadOf(tab));
					return;
				}

				int side = turnZone(e.getPoint());

				if (side < 0)
				{
					previous();
				}
				else if (side > 0)
				{
					next();
				}
			}

			@Override
			public void mouseMoved(MouseEvent e)
			{
				boolean overClosed = openAmount <= 0 && !swingTimer.isRunning() && closedRect().contains(e.getPoint());
				setCursor(overClosed || tabAt(e.getPoint()) >= 0 || turnZone(e.getPoint()) != 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				setCursor(Cursor.getDefaultCursor());
			}

			@Override
			public void mouseWheelMoved(MouseWheelEvent e)
			{
				if (timer.isRunning() || swingTimer.isRunning())
				{
					return;
				}

				if (e.getWheelRotation() > 0)
				{
					next();
				}
				else if (e.getWheelRotation() < 0)
				{
					previous();
				}
			}
		};
		addMouseListener(mouse);
		addMouseMotionListener(mouse);
		addMouseWheelListener(mouse);

		swingTimer = new Timer(15, e -> swingStep());
	}

	private void swingStep()
	{
		double raw = Math.min(1, (System.currentTimeMillis() - swingStart) / (double) SWING_MILLIS);
		double eased = 0.5 - 0.5 * Math.cos(Math.PI * raw);
		openAmount = swingFrom + (swingTo - swingFrom) * eased;

		if (raw >= 1)
		{
			openAmount = swingTo;
			swingTimer.stop();
			openLeftHalf = openRightHalf = frontCover = null;
			changed();
		}

		repaint();
	}

	/** Told whenever the page, the number of pages, or opening and closing changes, for the buttons under the book. */
	void setOnChange(Runnable listener)
	{
		onChange = listener;
	}

	private void changed()
	{
		if (onChange != null)
		{
			onChange.run();
		}
	}

	/** True only when the book is fully open and still. */
	boolean isSettledOpen()
	{
		return isOpen();
	}

	/** True when the book is shut and still. */
	boolean isClosed()
	{
		return openAmount <= 0 && !swingTimer.isRunning();
	}

	boolean swinging()
	{
		return swingTimer.isRunning();
	}

	boolean canGoBack()
	{
		return spread > 0;
	}

	boolean canGoForward()
	{
		return spread < spreadCount() - 1;
	}

	/** "Pages 1-2 of 30". */
	String pageText()
	{
		layoutPages();
		int a = spread * 2 + 1;
		return "Pages " + a + "-" + (a + 1) + " of " + Math.max(2, pages.size());
	}

	void first()
	{
		layoutPages();
		turnTo(0);
	}

	void last()
	{
		layoutPages();
		turnTo(spreadCount() - 1);
	}

	/** Turns to the spread with this page number on it. */
	void goToPage(int page)
	{
		layoutPages();
		turnTo(Math.max(0, Math.min(spreadCount() - 1, (page - 1) / 2)));
	}

	/** Turns to the first page of a letter (or other heading), if it is in the book. Returns false if not found. */
	boolean goToLetter(String text)
	{
		layoutPages();

		for (int i = 0; i < sections.size(); i++)
		{
			String title = sections.get(i).title;
			boolean match = title.equalsIgnoreCase(text) || ("#".equals(text) && title.length() > 1);

			if (sections.get(i).group >= 0 && match)
			{
				turnTo(spreadOf(i));
				return true;
			}
		}

		return false;
	}

	/** Shuts the book straight away, with no animation. */
	void setClosedNow()
	{
		swingTimer.stop();
		endTurn();
		openAmount = 0;
		openLeftHalf = openRightHalf = frontCover = null;
		changed();
		repaint();
	}

	/** Opens the book if it is shut or closing, and closes it if it is open or opening. */
	void toggleOpen()
	{
		boolean headingOpen = swingTimer.isRunning() ? swingTo >= 1 : openAmount >= 1;
		swingTo(headingOpen ? 0 : 1);
	}


	/** Swings the book open. */
	void open()
	{
		swingTo(1);
	}

	/** Swings the book shut. */
	void close()
	{
		swingTo(0);
	}

	private boolean isOpen()
	{
		return openAmount >= 1 && !swingTimer.isRunning();
	}

	private void swingTo(double target)
	{
		if (openAmount == target && !swingTimer.isRunning())
		{
			return;
		}

		if (timer.isRunning())
		{
			endTurn();
		}

		layoutPages();

		if (getWidth() <= 0 || getHeight() <= 0)
		{
			openAmount = target;
			changed();
			return;
		}

		makeSwingImages();
		swingFrom = openAmount;
		swingTo = target;
		swingStart = System.currentTimeMillis();
		swingTimer.start();
		changed();
	}

	/** New pages to show. Stays on the same letter and place when it can. Call on the Swing thread. */
	void setSections(List<Section> newSections)
	{
		rememberPlace();
		sections = newSections;
		dirty = true;
		openLeftHalf = openRightHalf = frontCover = null;
		layoutPages();
		repaint();
	}

	/** Turns to the first page of the letter in this place in the list on the left. */
	void showGroup(int group)
	{
		layoutPages();

		for (int i = 0; i < sections.size(); i++)
		{
			if (sections.get(i).group == group)
			{
				turnTo(spreadOf(i));
				return;
			}
		}
	}

	/** Turns forward, or opens the book when it is shut. */
	void next()
	{
		layoutPages();

		if (openAmount < 1 || swingTimer.isRunning())
		{
			open();
			return;
		}

		turnTo(spread + 1);
	}

	/** Turns back, or closes the book from its first pages. */
	void previous()
	{
		layoutPages();

		if (openAmount < 1 || swingTimer.isRunning())
		{
			return;
		}

		if (spread == 0)
		{
			close();
			return;
		}

		turnTo(spread - 1);
	}

	private int spreadCount()
	{
		return Math.max(1, pages.size() / 2);
	}

	/** The first spread of a section. */
	private int spreadOf(int section)
	{
		for (int i = 0; i < pages.size(); i++)
		{
			if (pages.get(i).section == section)
			{
				return i / 2;
			}
		}

		return 0;
	}

	private void rememberPlace()
	{
		if (pages.isEmpty() || spread * 2 >= pages.size())
		{
			return;
		}

		Page left = pages.get(spread * 2);

		if (left.section >= 0 && left.section < sections.size())
		{
			Section s = sections.get(left.section);
			anchorTitle = s.title;
			anchorGroup = s.group;
			anchorRow = left.start;
		}
	}

	/** Splits the sections into pages for the current size. Each section starts on a left page. */
	private void layoutPages()
	{
		int w = getWidth();
		int h = getHeight();

		if (w <= 0 || h <= 0)
		{
			return;
		}

		if (!dirty && w == laidOutWidth && h == laidOutHeight)
		{
			return;
		}

		if (!dirty)
		{
			rememberPlace();
		}

		dirty = false;
		openLeftHalf = openRightHalf = frontCover = null;
		int pagesBefore = pages.size();
		laidOutWidth = w;
		laidOutHeight = h;
		pages.clear();

		Geo geo = geo();
		int fit = Math.max(1, (geo.left.height - FOOT - TOP_PAD) / ROW);
		int fitHead = Math.max(1, (geo.left.height - FOOT - TOP_PAD - HEAD) / ROW);

		for (int si = 0; si < sections.size(); si++)
		{
			int n = sections.get(si).entries.size();
			int pos = 0;
			boolean first = true;

			do
			{
				int cap = first ? fitHead : fit;
				pages.add(new Page(si, pos, Math.min(n, pos + cap), first));
				pos += cap;
				first = false;
			}
			while (pos < n);

			if (pages.size() % 2 == 1)
			{
				pages.add(new Page(-1, 0, 0, false));
			}
		}

		if (pages.isEmpty())
		{
			pages.add(new Page(-1, 0, 0, false));
			pages.add(new Page(-1, 0, 0, false));
		}

		// Back to the same section and place, or the nearest letter after it.
		int target = 0;

		if (anchorTitle != null)
		{
			int best = -1;

			for (int i = 0; i < pages.size(); i += 2)
			{
				Page p = pages.get(i);

				if (p.section < 0)
				{
					continue;
				}

				Section s = sections.get(p.section);

				if (s.title.equals(anchorTitle) && s.group == anchorGroup)
				{
					if (best < 0 || p.start <= anchorRow)
					{
						best = i / 2;
					}
				}
			}

			if (best < 0 && anchorGroup >= 0)
			{
				for (int i = 0; i < pages.size(); i += 2)
				{
					Page p = pages.get(i);

					if (p.section >= 0 && sections.get(p.section).group >= anchorGroup)
					{
						best = i / 2;
						break;
					}
				}
			}

			target = Math.max(0, best);
		}

		int before = spread;
		spread = Math.min(target, spreadCount() - 1);
		tellGroup();

		if (spread != before || pages.size() != pagesBefore)
		{
			changed();
		}
	}

	private void tellGroup()
	{
		if (onGroupShown == null || spread * 2 >= pages.size())
		{
			return;
		}

		Page left = pages.get(spread * 2);

		if (left.section >= 0)
		{
			onGroupShown.accept(sections.get(left.section).group);
		}
	}

	/** Turns to a spread with the page-turn animation. */
	private void turnTo(int target)
	{
		if (timer.isRunning())
		{
			endTurn();
		}

		if (target < 0 || target >= spreadCount() || target == spread)
		{
			if (!isOpen() && target == spread)
			{
				open();
			}

			return;
		}

		// While shut (or swinging), go straight to the page and open the book there.
		if (!isOpen())
		{
			spread = target;
			rememberPlace();
			tellGroup();
			changed();
			open();
			repaint();
			return;
		}

		Geo geo = geo();
		oldLeft = pageImage(spread * 2, geo.left.width, geo.left.height, true);
		oldRight = pageImage(spread * 2 + 1, geo.right.width, geo.right.height, false);
		turnForward = target > spread;
		spread = target;
		rememberPlace();
		newLeft = pageImage(spread * 2, geo.left.width, geo.left.height, true);
		newRight = pageImage(spread * 2 + 1, geo.right.width, geo.right.height, false);
		turnStart = System.currentTimeMillis();
		timer.start();
		tellGroup();
		changed();
		repaint();
	}

	private void endTurn()
	{
		timer.stop();
		oldLeft = oldRight = newLeft = newRight = null;
		repaint();
	}

	private Geo geo()
	{
		Geo g = new Geo();
		int w = getWidth();
		int h = getHeight();
		g.book = new Rectangle(INSET, INSET, Math.max(0, w - INSET * 2), Math.max(0, h - INSET * 2));
		int pageW = Math.max(40, (g.book.width - COVER_SIDE * 2 - GUTTER) / 2);
		int pageH = Math.max(40, g.book.height - COVER_TOP - COVER_BOTTOM);
		int x = g.book.x + (g.book.width - (pageW * 2 + GUTTER)) / 2;
		int y = g.book.y + COVER_TOP;
		g.left = new Rectangle(x, y, pageW, pageH);
		g.gutterX = x + pageW;
		g.right = new Rectangle(x + pageW + GUTTER, y, pageW, pageH);
		return g;
	}

	/** -1 over the left page's outer edge or back arrow, 1 over the right page's, 0 anywhere else. */
	private int turnZone(Point p)
	{
		if (timer.isRunning() || !isOpen())
		{
			return 0;
		}

		Geo geo = geo();
		boolean canBack = true;
		boolean canForward = spread < spreadCount() - 1;
		Rectangle backZone = new Rectangle(geo.left.x - COVER_SIDE, geo.left.y, EDGE + COVER_SIDE, geo.left.height);
		Rectangle backArrow = new Rectangle(geo.left.x, geo.left.y + geo.left.height - FOOT, 60, FOOT);
		Rectangle forwardZone = new Rectangle(geo.right.x + geo.right.width - EDGE, geo.right.y, EDGE + COVER_SIDE, geo.right.height);
		Rectangle forwardArrow = new Rectangle(geo.right.x + geo.right.width - 60, geo.right.y + geo.right.height - FOOT, 60, FOOT);

		if (canBack && (backZone.contains(p) || backArrow.contains(p)))
		{
			return -1;
		}

		if (canForward && (forwardZone.contains(p) || forwardArrow.contains(p)))
		{
			return 1;
		}

		return 0;
	}

	private void showMenu(MouseEvent e)
	{
		if (timer.isRunning() || !isOpen() || rowMenu == null)
		{
			return;
		}

		layoutPages();
		Geo geo = geo();
		Rectangle page = geo.left.contains(e.getPoint()) ? geo.left : geo.right.contains(e.getPoint()) ? geo.right : null;

		if (page == null)
		{
			return;
		}

		int index = spread * 2 + (page == geo.left ? 0 : 1);

		if (index >= pages.size())
		{
			return;
		}

		Page p = pages.get(index);

		if (p.section < 0)
		{
			return;
		}

		int top = page.y + TOP_PAD + (p.head ? HEAD : 0);
		int row = (e.getY() - top) / ROW;

		if (e.getY() < top || row < 0 || p.start + row >= p.end)
		{
			return;
		}

		rowMenu.show(this, e.getX(), e.getY(), sections.get(p.section).entries.get(p.start + row).name);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		layoutPages();

		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		Geo geo = geo();

		if (openAmount < 1 || swingTimer.isRunning())
		{
			paintSwing(g2);
			g2.dispose();
			return;
		}

		paintOpenBook(g2, geo);
		g2.dispose();
	}

	/** The open book: cover, the two pages (or a page turning) and the fold between them. */
	private void paintOpenBook(Graphics2D g2, Geo geo)
	{
		paintCover(g2, geo);
		paintTabs(g2, geo);

		if (timer.isRunning() && oldLeft != null)
		{
			paintTurn(g2, geo);
		}
		else
		{
			paintPageAt(g2, spread * 2, geo.left, true);
			paintPageAt(g2, spread * 2 + 1, geo.right, false);
		}

		paintGutter(g2, geo);
	}

	/** Where the open book splits into its two halves: the middle of the fold. */
	private int splitX()
	{
		return geo().gutterX + GUTTER / 2;
	}

	/** The shut book: the right half's size, in the middle. */
	private Rectangle closedRect()
	{
		Geo geo = geo();
		int w = geo.book.x + geo.book.width - splitX();
		return new Rectangle(geo.book.x + (geo.book.width - w) / 2, geo.book.y, w, geo.book.height);
	}

	/** Pictures of the open book's two halves and of the front cover, for the swing. */
	private void makeSwingImages()
	{
		if (openLeftHalf != null && frontCover != null)
		{
			return;
		}

		Geo geo = geo();
		BufferedImage whole = new BufferedImage(Math.max(1, getWidth()), Math.max(1, getHeight()), BufferedImage.TYPE_INT_ARGB);
		Graphics2D ig = whole.createGraphics();
		ig.setFont(getFont());
		ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		paintOpenBook(ig, geo);
		ig.dispose();

		int split = splitX();
		int top = geo.book.y;
		int h = Math.max(1, geo.book.height);
		openLeftHalf = whole.getSubimage(geo.book.x, top, Math.max(1, split - geo.book.x), h);
		openRightHalf = whole.getSubimage(split, top, Math.max(1, geo.book.x + geo.book.width - split), h);

		Rectangle closed = closedRect();
		frontCover = new BufferedImage(Math.max(1, closed.width), h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D cg = frontCover.createGraphics();
		cg.setFont(getFont());
		cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		paintFrontCover(cg, closed.width, h);
		cg.dispose();
	}

	/**
	 * The book shut, opening or closing. The book slides from the middle to its open place while the front cover
	 * folds in toward the spine, then the left half of the open book unfolds out from it.
	 */
	private void paintSwing(Graphics2D g)
	{
		makeSwingImages();
		double a = Math.max(0, Math.min(1, openAmount));
		Rectangle closed = closedRect();
		int split = splitX();
		int dx = (int) Math.round((1 - a) * (closed.x - split));
		int top = closed.y;
		int h = closed.height;
		double lift = Math.sin(Math.PI * a) * 0.03;

		if (a <= 0)
		{
			g.drawImage(frontCover, closed.x, top, null);
			return;
		}

		g.drawImage(openRightHalf, split + dx, top, null);

		if (a < 0.5)
		{
			shadeUnder(g, new Rectangle(split + dx, top, openRightHalf.getWidth(), h), 1 - 2 * a, false);
			int w = (int) Math.round(frontCover.getWidth() * (1 - 2 * a));
			drawSwinging(g, frontCover, split + dx, top, w, h, lift, a * 2);
		}
		else
		{
			int w = (int) Math.round(openLeftHalf.getWidth() * (2 * a - 1));
			drawSwinging(g, openLeftHalf, split + dx - w, top, w, h, lift, 2 - a * 2);
		}
	}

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

	/**
	 * The front of the shut book, like the logo: purple with soft squares, a grey spine, grey corners and a gold plate,
	 * with the page edges and a little of the back cover showing on the right and along the bottom.
	 */
	private void paintFrontCover(Graphics2D g, int w, int h)
	{
		int[] front = paintClosedShell(g, w, h);
		paintPlate(g, getFont(), "Death's Monster Log", front[0], front[1], front[2]);
		paintNote(g, getFont(), front[0], front[1], front[2], 0.61, "Dear mortal,",
			new String[] {"Please return the log to my office when finished."}, 1, "- Death", false, false);
		paintOpenHint(g, getFont(), front[0], front[1], front[2]);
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

	/** "Click to open" in gold near the bottom of a shut book's front cover. Also used on the card binder. */
	static void paintOpenHint(Graphics2D g, Font baseFont, int spineW, int cw, int ch)
	{
		Font font = baseFont.deriveFont(Font.BOLD, 20f);
		FontMetrics fm = g.getFontMetrics(font);
		String words = "Click to open";
		int x = spineW + (cw - spineW - fm.stringWidth(words)) / 2;
		int y = ch - 18 - fm.getDescent();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setFont(font);
		g.setColor(COVER_EDGE);
		g.drawString(words, x + 1, y + 1);
		g.setColor(GOLD_LIGHT);
		g.drawString(words, x, y);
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

	private void paintPageAt(Graphics2D g, int index, Rectangle r, boolean leftSide)
	{
		Graphics2D pg = (Graphics2D) g.create(r.x, r.y, r.width, r.height);
		paintPage(pg, index, r.width, r.height, leftSide);
		pg.dispose();
	}

	private BufferedImage pageImage(int index, int w, int h, boolean leftSide)
	{
		BufferedImage img = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
		Graphics2D ig = img.createGraphics();
		ig.setFont(getFont());
		ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		paintPage(ig, index, w, h, leftSide);
		ig.dispose();
		return img;
	}

	/** The turning page: it folds toward the spine, then the new page opens out on the other side. */
	private void paintTurn(Graphics2D g, Geo geo)
	{
		double raw = Math.min(1, (System.currentTimeMillis() - turnStart) / (double) TURN_MILLIS);
		double t = 0.5 - 0.5 * Math.cos(Math.PI * raw);
		Rectangle l = geo.left;
		Rectangle r = geo.right;
		double lift = Math.sin(Math.PI * t) * 0.035;

		if (turnForward)
		{
			g.drawImage(oldLeft, l.x, l.y, null);
			g.drawImage(newRight, r.x, r.y, null);

			if (t < 0.5)
			{
				shadeUnder(g, r, (1 - 2 * t), false);
				int w = (int) Math.round(r.width * (1 - 2 * t));
				drawTurning(g, oldRight, r.x, r.y, w, r.height, lift, t * 2);
			}
			else
			{
				shadeUnder(g, l, (2 * t - 1), true);
				int w = (int) Math.round(l.width * (2 * t - 1));
				drawTurning(g, newLeft, l.x + l.width - w, l.y, w, l.height, lift, 2 - t * 2);
			}
		}
		else
		{
			g.drawImage(newLeft, l.x, l.y, null);
			g.drawImage(oldRight, r.x, r.y, null);

			if (t < 0.5)
			{
				shadeUnder(g, l, (1 - 2 * t), true);
				int w = (int) Math.round(l.width * (1 - 2 * t));
				drawTurning(g, oldLeft, l.x + l.width - w, l.y, w, l.height, lift, t * 2);
			}
			else
			{
				shadeUnder(g, r, (2 * t - 1), false);
				int w = (int) Math.round(r.width * (2 * t - 1));
				drawTurning(g, newRight, r.x, r.y, w, r.height, lift, 2 - t * 2);
			}
		}
	}

	/** The turning page squeezed to its width, a little taller in the middle of the turn, darker as it stands up. */
	private static void drawTurning(Graphics2D g, BufferedImage img, int x, int y, int w, int h, double lift, double dark)
	{
		if (w <= 0)
		{
			return;
		}

		int extra = (int) Math.round(h * lift);
		g.drawImage(img, x, y - extra, w, h + extra * 2, null);
		g.setColor(new Color(40, 25, 10, (int) Math.round(Math.min(1, Math.max(0, dark)) * 110)));
		g.fillRect(x, y - extra, w, h + extra * 2);
		g.setColor(PAPER_EDGE);
		g.drawRect(x, y - extra, w - 1, h + extra * 2 - 1);
	}

	/** A soft shadow on the page underneath, next to the turning page. */
	private static void shadeUnder(Graphics2D g, Rectangle page, double amount, boolean leftSide)
	{
		int alpha = (int) Math.round(90 * Math.max(0, Math.min(1, amount)));
		int spineX = leftSide ? page.x + page.width : page.x;
		int far = leftSide ? spineX - page.width : spineX + page.width;
		g.setPaint(new GradientPaint(spineX, 0, new Color(30, 20, 10, alpha), far, 0, new Color(30, 20, 10, 0)));
		g.fillRect(page.x, page.y, page.width, page.height);
	}

	/** A letter tab sticking out from the side of the pages. */
	private static final class Tab
	{
		final int section;
		final Rectangle bounds;
		final boolean leftSide;
		final boolean current;

		Tab(int section, Rectangle bounds, boolean leftSide, boolean current)
		{
			this.section = section;
			this.bounds = bounds;
			this.leftSide = leftSide;
			this.current = current;
		}
	}

	private static final int TAB_OUT = 22;
	private static final int TAB_TUCK = 6;

	/**
	 * The letter tabs down the outside edges of the pages, like an index. Each letter keeps its own height;
	 * the current letter and the ones before it sit on the left, the letters still to come on the right.
	 */
	private List<Tab> tabs(Geo geo)
	{
		List<Tab> out = new ArrayList<>();
		List<Integer> letters = new ArrayList<>();

		for (int i = 0; i < sections.size(); i++)
		{
			if (sections.get(i).group >= 0)
			{
				letters.add(i);
			}
		}

		if (letters.isEmpty() || pages.isEmpty())
		{
			return out;
		}

		int current = -1;

		if (spread * 2 < pages.size())
		{
			current = pages.get(spread * 2).section;
		}

		int top = geo.left.y + 4;
		int span = geo.left.height - 8;
		int slot = Math.max(10, span / letters.size());
		int tabH = Math.max(8, Math.min(26, slot - 2));

		for (int n = 0; n < letters.size(); n++)
		{
			int si = letters.get(n);
			boolean left = si <= current;
			int y = top + n * slot + (slot - tabH) / 2;
			Rectangle r = left
				? new Rectangle(geo.left.x - TAB_OUT, y, TAB_OUT + TAB_TUCK, tabH)
				: new Rectangle(geo.right.x + geo.right.width - TAB_TUCK, y, TAB_OUT + TAB_TUCK, tabH);
			out.add(new Tab(si, r, left, si == current));
		}

		return out;
	}

	/** The section of the letter tab under the mouse, or -1. */
	private int tabAt(Point p)
	{
		if (!isOpen() || timer.isRunning())
		{
			return -1;
		}

		for (Tab tab : tabs(geo()))
		{
			Rectangle hit = new Rectangle(tab.bounds);

			if (tab.leftSide)
			{
				hit.width -= TAB_TUCK;
			}
			else
			{
				hit.x += TAB_TUCK;
				hit.width -= TAB_TUCK;
			}

			if (hit.contains(p))
			{
				return tab.section;
			}
		}

		return -1;
	}

	private void paintTabs(Graphics2D g, Geo geo)
	{
		Font font = getFont().deriveFont(Font.BOLD, 16f);
		g.setFont(font);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		FontMetrics fm = g.getFontMetrics();

		for (Tab tab : tabs(geo))
		{
			Rectangle r = tab.bounds;
			g.setColor(tab.current ? PAPER : PAGE_TAN);
			g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
			g.setColor(PAGE_DARK);
			g.setStroke(new BasicStroke(1f));
			g.drawRoundRect(r.x, r.y, r.width - 1, r.height - 1, 8, 8);

			// Single letters as they are; "Other" (everything that isn't a letter) gets a # so it fits like the rest.
			String title = sections.get(tab.section).title;
			String letter = title.length() == 1 ? title : "#";
			int outX = tab.leftSide ? r.x : r.x + TAB_TUCK;
			int textX = outX + (TAB_OUT - fm.stringWidth(letter)) / 2;
			int textY = r.y + (r.height - fm.getHeight()) / 2 + fm.getAscent();

			if (r.height >= 12)
			{
				g.setColor(tab.current ? LETTER_INK : BROWN_INK);
				g.drawString(letter, textX, textY);
			}
		}
	}

	private void paintCover(Graphics2D g, Geo geo)
	{
		Rectangle b = geo.book;

		if (b.width <= 0 || b.height <= 0)
		{
			return;
		}

		paintSquares(g, b.x, b.y, b.width, b.height);

		g.setColor(COVER_EDGE);
		g.setStroke(new BasicStroke(2f));
		g.drawRect(b.x + 1, b.y + 1, b.width - 2, b.height - 2);

		// Page edges along the bottom, under each page.
		int stripY = geo.left.y + geo.left.height + 4;

		for (Rectangle p : new Rectangle[] {geo.left, geo.right})
		{
			paintPageEdge(g, p.x, p.width, stripY, STRIP);
		}

		// The spine binding shows only at the top and the bottom.
		paintBinding(g, geo.gutterX, b.y + 2, geo.left.y);
		paintBinding(g, geo.gutterX, geo.left.y + geo.left.height, b.y + b.height - 3);

		// Grey corner pieces on all four corners.
		int x0 = b.x;
		int y0 = b.y;
		int x1 = b.x + b.width - 1;
		int y1 = b.y + b.height - 1;
		corner(g, new int[] {x0, x0 + CORNER, x0}, new int[] {y0, y0, y0 + CORNER});
		corner(g, new int[] {x1, x1 - CORNER, x1}, new int[] {y0, y0, y0 + CORNER});
		corner(g, new int[] {x0, x0, x0 + CORNER}, new int[] {y1, y1 - CORNER, y1});
		corner(g, new int[] {x1, x1, x1 - CORNER}, new int[] {y1, y1 - CORNER, y1});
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

	private static void paintBinding(Graphics2D g, int x, int y0, int y1)
	{
		paintBinding(g, x, y0, y1, GUTTER);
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

	/** The fold between the pages: darkest in the middle. */
	private static void paintGutter(Graphics2D g, Geo geo)
	{
		paintFold(g, geo.gutterX, geo.left.y, geo.left.y + geo.left.height, GUTTER);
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

	/** One parchment page, drawn at 0,0. */
	private void paintPage(Graphics2D g, int index, int w, int h, boolean leftSide)
	{
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		paintPaper(g, w, h, leftSide);

		// An old blood stain, soaked faintly into the paper under the writing: exactly one on every two-page spread,
		// on the left or right page. The same page always has the same stain (or none), so they don't move about.
		int stainedSide = new Random((index / 2) * 104729L + 31).nextInt(2);
		Random stains = new Random(index * 7919L + 17);

		if (index >= 0 && index % 2 == stainedSide)
		{
			double r = 14 + stains.nextInt(16);
			double sx = 30 + stains.nextDouble() * Math.max(1, w - 60);
			double sy = 40 + stains.nextDouble() * Math.max(1, h - FOOT - 80);
			Graphics2D sg = (Graphics2D) g.create();
			sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			sg.clipRect(0, 0, w, h);
			paintStain(sg, sx, sy, r, stains, 48);
			sg.dispose();
		}

		g.setColor(PAPER_EDGE);
		g.setStroke(new BasicStroke(1f));
		g.drawRect(0, 0, w - 1, h - 1);

		Font small = getFont().deriveFont(Font.PLAIN, 16f);
		Font big = getFont().deriveFont(Font.BOLD, 32f);

		if (index >= 0 && index < pages.size())
		{
			Page p = pages.get(index);

			if (p.section >= 0 && p.section < sections.size())
			{
				Section s = sections.get(p.section);
				int y = TOP_PAD;

				if (p.head)
				{
					paintHeading(g, s, w, big, small);
					y += HEAD;
				}

				g.setFont(small);
				FontMetrics fm = g.getFontMetrics();

				for (int i = p.start; i < p.end; i++)
				{
					paintEntry(g, s.entries.get(i), y, w, fm);
					y += ROW;
				}
			}
			else
			{
				paintFadedDeath(g, w, h);
			}

			// Page number and the arrow on the outer corner.
			g.setFont(small);
			FontMetrics fm = g.getFontMetrics();
			String number = String.valueOf(index + 1);
			int baseline = h - (FOOT - fm.getAscent()) / 2 - 3;
			g.setColor(PAGE_DARK);
			g.drawString(number, (w - fm.stringWidth(number)) / 2, baseline);

			boolean arrow = leftSide || spread < spreadCount() - 1;

			if (arrow && !timer.isRunning())
			{
				int cy = h - FOOT / 2 - 1;
				int cx = leftSide ? 22 : w - 22;
				int d = leftSide ? -1 : 1;
				g.setColor(BROWN_INK);
				g.fillPolygon(new int[] {cx + d * 7, cx - d * 5, cx - d * 5}, new int[] {cy, cy - 7, cy + 7}, 3);
			}
		}
	}

	/** A blank page shows the card-back picture (monsterlog_cardback.png), faded into the paper. */
	private void paintFadedDeath(Graphics2D g, int w, int h)
	{
		BufferedImage source = deathPicture();

		if (source == null)
		{
			return;
		}

		int maxW = (int) Math.round((w - 60) * 0.8);
		int maxH = (int) Math.round((h - FOOT - 60) * 0.8);
		double scale = Math.min(maxW / (double) source.getWidth(), maxH / (double) source.getHeight());
		int pw = Math.max(1, (int) Math.round(source.getWidth() * scale));
		int ph = Math.max(1, (int) Math.round(source.getHeight() * scale));

		if (fadedDeath == null || fadedDeath.getWidth() != pw || fadedDeath.getHeight() != ph)
		{
			// Shrunk in halves so it stays smooth, then made see-through.
			BufferedImage img = source;

			while (img.getWidth() >= pw * 2 && img.getHeight() >= ph * 2)
			{
				img = resized(img, img.getWidth() / 2, img.getHeight() / 2, 1f);
			}

			fadedDeath = resized(img, pw, ph, 0.2f);
		}

		g.drawImage(fadedDeath, (w - pw) / 2, (h - FOOT - ph) / 2, null);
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
				// Blank pages then stay plain.
				deathPicture = null;
			}
		}

		return deathPicture;
	}

	/** The letter, how many are done and a progress bar, at the top of a letter's first page. */
	private void paintHeading(Graphics2D g, Section s, int w, Font big, Font small)
	{
		Font titleFont = big;
		FontMetrics fm = g.getFontMetrics(titleFont);

		for (float size : new float[] {24f, 16f})
		{
			if (fm.stringWidth(s.title) <= w - 24)
			{
				break;
			}

			titleFont = titleFont.deriveFont(size);
			fm = g.getFontMetrics(titleFont);
		}

		g.setFont(titleFont);
		g.setColor(LETTER_INK);
		g.drawString(s.title, (w - fm.stringWidth(s.title)) / 2, 6 + fm.getAscent());

		g.setFont(small);
		FontMetrics sm = g.getFontMetrics();
		g.setColor(BROWN_INK);
		g.drawString(s.countText, (w - sm.stringWidth(s.countText)) / 2, 44 + sm.getAscent());

		int barX = 24;
		int barW = w - 48;
		int barY = 68;
		g.setColor(BAR_FRAME);
		g.fillRect(barX - 1, barY - 1, barW + 2, 10);
		g.setColor(BAR_TODO);
		g.fillRect(barX, barY, barW, 8);
		g.setColor(BAR_DONE);
		g.fillRect(barX, barY, (int) Math.round(barW * Math.max(0, Math.min(1, s.fraction))), 8);

		g.setColor(PAGE_DARK);
		g.drawLine(64, HEAD - 6, w - 64, HEAD - 6);
	}

	private static void paintEntry(Graphics2D g, Entry e, int y, int w, FontMetrics fm)
	{
		boolean done = e.count > 0;
		int baseline = y + (ROW - fm.getHeight()) / 2 + fm.getAscent();

		if (done)
		{
			Graphics2D cg = (Graphics2D) g.create();
			cg.setColor(DONE_INK);
			cg.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			int cy = y + ROW / 2 - 8;
			cg.drawLine(16, cy + 8, 20, cy + 12);
			cg.drawLine(20, cy + 12, 27, cy + 3);
			cg.dispose();
		}

		int nameX = 34;
		int countRight = w - 30;
		String count = done ? NumberFormat.getIntegerInstance().format(e.count) + (e.count == 1 ? " kill" : " kills") : "";
		int countW = fm.stringWidth(count);

		// Loot sits in its own column, lined up left of the widest usual kill count.
		String lootText = done && e.loot > 0 ? MonsterLogPanel.gp(e.loot) : "";
		int lootRight = countRight - fm.stringWidth("9,999 kills") - 14;
		int nameRoom = lootText.isEmpty() ? countRight - nameX - (countW > 0 ? countW + 10 : 0)
			: lootRight - fm.stringWidth(lootText) - nameX - 10;

		g.setColor(done ? DONE_INK : TODO_INK);
		g.drawString(fit(e.name, fm, nameRoom), nameX, baseline);

		if (!lootText.isEmpty())
		{
			g.setColor(LOOT_INK);
			g.drawString(lootText, lootRight - fm.stringWidth(lootText), baseline);
		}

		if (!count.isEmpty())
		{
			g.setColor(BROWN_INK);
			g.drawString(count, countRight - countW, baseline);
		}

		g.setColor(ROW_LINE);
		g.drawLine(8, y + ROW - 1, w - 8, y + ROW - 1);
	}

	/** Shortens a name with "..." when it doesn't fit. */
	private static String fit(String text, FontMetrics fm, int width)
	{
		if (fm.stringWidth(text) <= width)
		{
			return text;
		}

		String dots = "...";

		for (int n = text.length() - 1; n > 0; n--)
		{
			String s = text.substring(0, n) + dots;

			if (fm.stringWidth(s) <= width)
			{
				return s;
			}
		}

		return dots;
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
