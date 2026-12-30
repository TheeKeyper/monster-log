package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

/**
 * A separate window opened from the Overview button, the book logo or the title: how much of the list is done,
 * the done / to do / total kills numbers, the total loot value with deaths beside it, and your top 10 by kills, by loot or by deaths,
 * in boxes with the monsters' pictures like Death's Monster Log.
 * Doesn't block the game.
 */
final class OverviewWindow extends JDialog
{
	private static final Color DONE = new Color(120, 220, 120);
	private static final Color TODO = new Color(220, 100, 100);
	private static final Color LOOT_GOLD = new Color(255, 200, 60);
	private static final int TOP = 10;

	private final JLabel percentLabel = label("", 48f, Font.BOLD, Color.WHITE);
	private final JLabel boxCount = label("", 24f, Font.BOLD, Color.WHITE);
	private double doneFraction;
	private final JLabel doneNumber = label("", 32f, Font.BOLD, DONE);
	private final JLabel todoNumber = label("", 32f, Font.BOLD, TODO);
	private final JLabel killsNumber = label("", 32f, Font.BOLD, Color.WHITE);
	private final JLabel pointsNumber = label("", 18f, Font.BOLD, new Color(226, 180, 60));
	private final JLabel cardsNumber = label("", 18f, Font.BOLD, Color.WHITE);
	private final JLabel gradedNumber = label("", 18f, Font.BOLD, Color.WHITE);
	private final JLabel lootNumber = label("", 32f, Font.BOLD, OsrsStyle.ORANGE);
	private final JLabel lootFrom = label("", 16f, Font.PLAIN, OsrsStyle.TEXT);
	private final JLabel topTitle = label("Top kills", 16f, Font.BOLD, Color.WHITE);
	private static final String SORT_DEATHS = "Sort: Most deaths";
	private static final String SORT_RECENT = "Sort: Most recent";
	private static final DateTimeFormatter LOGGED = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
	private final JComboBox<String> topSort = new JComboBox<>(new String[] {"Sort: Most kills", "Sort: Most loot", SORT_DEATHS,
		SORT_RECENT});
	private final JPanel topRows = new JPanel();
	private final JLabel deathsNumber = label("", 32f, Font.BOLD, MonsterLogPanel.DEATHS_RED);

	// The last numbers shown, so switching the top 10 between kills, loot and deaths can redraw it.
	private Map<String, Integer> lastKills;
	private Map<String, Long> lastLoot;
	private Map<String, Integer> lastDeaths;
	private int lastUnknownDeaths;
	private Map<String, Long> lastDoneAt;
	// The height the window was last fitted to. A height the player drags it to is kept while everything fits in it.
	private int fittedHeight;

	// The done / to do / total kills / deaths boxes. Deaths is left out while the Show deaths setting is off.
	private final JPanel doneCard = numberCard(doneNumber, "Done", PixelIcon.CHECK);
	private final JPanel todoCard = numberCard(todoNumber, "To do", PixelIcon.CROSS);
	private final JPanel killsCard = numberCard(killsNumber, "Total kills", PixelIcon.SWORD);
	private final JPanel deathsCard = numberCard(deathsNumber, "Deaths", PixelIcon.SKULL);
	private final JPanel numberBoxes = new JPanel();
	private boolean deathsShown = true;
	// Opens the box for editing a death count: the monster's name (null for Unknown) and the window to show it over.
	private final BiConsumer<String, Component> editDeaths;
	// A monster's wiki picture, or null while it loads or when there is none. Calls back when it is ready.
	private final BiFunction<String, Runnable, BufferedImage> pictures;

	// The points and cards boxes, and the gap under them. Hidden along with the card collection.
	private final JPanel cardsRow = cardsRow();
	private final java.awt.Component cardsGap = Box.createVerticalStrut(8);

	OverviewWindow(Window owner, boolean cardsShown, boolean deathsShown, BiConsumer<String, Component> editDeaths,
		BiFunction<String, Runnable, BufferedImage> pictures)
	{
		super(owner, "Death's Monster Log overview", ModalityType.MODELESS);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		this.editDeaths = editDeaths;
		this.pictures = pictures;

		JPanel content = new Content();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBorder(BorderFactory.createEmptyBorder(12, 16, 16, 16));

		content.add(header());
		content.add(Box.createVerticalStrut(13));
		content.add(progressCard());
		content.add(Box.createVerticalStrut(8));
		content.add(numbersRow());
		content.add(Box.createVerticalStrut(8));
		content.add(lootRow());
		content.add(Box.createVerticalStrut(8));
		content.add(cardsRow);
		content.add(cardsGap);
		content.add(topCard());

		// Scrolls only if the window is too short for everything, on a small screen or when dragged smaller.
		JScrollPane scroll = new JScrollPane(content, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		setContentPane(scroll);
		setCardsShown(cardsShown);
		setDeathsShown(deathsShown);
		pack();
		setMinimumSize(new Dimension(400, 300));
		setSize(500, Math.max(getHeight(), 300));
		fittedHeight = getHeight();
	}

	/** The stone background with everything on it. Fills the window, and scrolls when the window is shorter than it. */
	private static final class Content extends OsrsStyle.StonePanel implements Scrollable
	{
		Content()
		{
			super(null);
		}

		@Override
		public Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
		{
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
		{
			return Math.max(16, visible.height - 32);
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height;
		}
	}

	/**
	 * Keeps the open window as tall as what is in it, so nothing is cut off when the top 10 list or the boxes change.
	 * A height the player dragged the window to is kept as long as everything still fits in it.
	 */
	private void fitHeight()
	{
		if (!isShowing())
		{
			return;
		}

		int wanted = getPreferredSize().height;

		if (getHeight() != fittedHeight && wanted <= getHeight())
		{
			return;
		}

		setHeightOnScreen(wanted);
	}

	/** Called just before the window opens: as tall as what is in it, but no taller than the screen, and all on it. */
	void fitOnScreen()
	{
		setHeightOnScreen(getPreferredSize().height);
	}

	/** Sets the height, at most the screen's height (without the taskbar). Moves the window up if it would go off the bottom. */
	private void setHeightOnScreen(int wanted)
	{
		int height = wanted;
		int y = getY();
		GraphicsConfiguration screen = getGraphicsConfiguration();

		if (screen != null)
		{
			Rectangle bounds = screen.getBounds();
			Insets edges = Toolkit.getDefaultToolkit().getScreenInsets(screen);
			int top = bounds.y + edges.top;
			int bottom = bounds.y + bounds.height - edges.bottom;
			height = Math.min(wanted, bottom - top);
			y = Math.max(top, Math.min(y, bottom - height));
		}

		setBounds(getX(), y, getWidth(), height);
		fittedHeight = height;
		validate();
	}

	/** Shows or hides the points and cards boxes. If the window is open, its height follows. */
	void setCardsShown(boolean shown)
	{
		if (cardsRow.isVisible() == shown)
		{
			return;
		}

		cardsRow.setVisible(shown);
		cardsGap.setVisible(shown);
		fitHeight();
	}

	/** Shows or hides the Deaths box and the Most deaths sort, to match the Show deaths setting. */
	void setDeathsShown(boolean shown)
	{
		if (deathsShown == shown)
		{
			return;
		}

		deathsShown = shown;
		fillNumbersRow();

		if (shown)
		{
			topSort.insertItemAt(SORT_DEATHS, 2);
		}
		else
		{
			if (SORT_DEATHS.equals(topSort.getSelectedItem()))
			{
				topSort.setSelectedIndex(0);
			}

			topSort.removeItem(SORT_DEATHS);
		}

		showTop();
	}

	private void fillNumbersRow()
	{
		numberBoxes.removeAll();
		numberBoxes.setLayout(new java.awt.GridLayout(1, 3, 8, 0));
		numberBoxes.add(doneCard);
		numberBoxes.add(todoCard);
		numberBoxes.add(killsCard);
		deathsCard.setVisible(deathsShown);

		numberBoxes.revalidate();
		numberBoxes.repaint();
	}

	private static JLabel label(String text, float size, int style, Color color)
	{
		JLabel l = new JLabel(text);
		l.setForeground(color);
		l.setFont(l.getFont().deriveFont(style, size));
		return l;
	}

	private static JPanel card(JPanel inner)
	{
		inner.setBackground(OsrsStyle.WELL);
		inner.setBorder(BorderFactory.createCompoundBorder(OsrsStyle.sunken(), BorderFactory.createEmptyBorder(11, 11, 11, 11)));
		inner.setAlignmentX(LEFT_ALIGNMENT);
		return inner;
	}

	private static TitleBar header()
	{
		TitleBar bar = new TitleBar("Overview", 32f, "Death's Monster Log", 34);
		bar.setAlignmentX(LEFT_ALIGNMENT);
		bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, bar.getPreferredSize().height));
		return bar;
	}

	private JPanel progressCard()
	{
		// The whole box is the progress bar: faded red, with faded green filling in from the left. The words sit on top.
		JPanel inner = new JPanel(new BorderLayout(0, 2))
		{
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				int w = getWidth();
				int h = getHeight();
				int fade = 128;
				g.setColor(OsrsStyle.WELL);
				g.fillRect(0, 0, w, h);
				g.setColor(new Color(200, 30, 30, fade));
				g.fillRect(0, 0, w, h);
				g.setColor(OsrsStyle.WELL);
				g.fillRect(0, 0, (int) Math.round(w * doneFraction), h);
				g.setColor(new Color(30, 180, 50, fade));
				g.fillRect(0, 0, (int) Math.round(w * doneFraction), h);
			}
		};

		JPanel big = new JPanel(new BorderLayout());
		big.setOpaque(false);
		big.add(label("Monsters and NPCs done", 16f, Font.PLAIN, OsrsStyle.TEXT), BorderLayout.NORTH);
		big.add(percentLabel, BorderLayout.WEST);
		JPanel countWrap = new JPanel(new BorderLayout());
		countWrap.setOpaque(false);
		countWrap.add(boxCount, BorderLayout.SOUTH);
		big.add(countWrap, BorderLayout.EAST);
		inner.add(big, BorderLayout.CENTER);
		JPanel card = card(inner);
		card.setOpaque(true);
		return card;
	}

	private JPanel numbersRow()
	{
		numberBoxes.setOpaque(false);
		numberBoxes.setAlignmentX(LEFT_ALIGNMENT);
		fillNumbersRow();
		numberBoxes.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));
		return numberBoxes;
	}

	private JPanel cardsRow()
	{
		JPanel row = new JPanel(new java.awt.GridLayout(1, 3, 8, 0));
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);
		row.add(smallCard(pointsNumber, "Points"));
		row.add(smallCard(cardsNumber, "Cards"));
		row.add(smallCard(gradedNumber, "Graded"));
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
		return row;
	}

	private static JPanel numberCard(JLabel number, String caption, Icon icon)
	{
		JPanel p = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
		number.setHorizontalAlignment(SwingConstants.CENTER);
		JLabel c = label(caption, 16f, Font.PLAIN, OsrsStyle.TEXT);
		c.setIcon(icon);
		c.setIconTextGap(6);
		c.setHorizontalAlignment(SwingConstants.CENTER);
		p.add(number);
		p.add(c);
		p.setBackground(OsrsStyle.WELL);
		p.setBorder(BorderFactory.createCompoundBorder(OsrsStyle.sunken(), BorderFactory.createEmptyBorder(5, 1, 5, 1)));
		return p;
	}

	/** A slim box with the number and its label side by side, for the points and cards line. */
	private static JPanel smallCard(JLabel number, String caption)
	{
		JPanel p = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 6, 0));
		JLabel c = label(caption, 14f, Font.PLAIN, OsrsStyle.TEXT);
		p.add(number);
		p.add(c);
		p.setBackground(OsrsStyle.WELL);
		p.setBorder(BorderFactory.createCompoundBorder(OsrsStyle.sunken(), BorderFactory.createEmptyBorder(5, 1, 3, 1)));
		return p;
	}

	/** The loot box, with the Deaths box beside it on the right (hidden with the Show deaths setting). */
	private JPanel lootRow()
	{
		JPanel row = new JPanel(new BorderLayout(8, 0));
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);
		row.add(lootCard(), BorderLayout.CENTER);
		deathsCard.setPreferredSize(new Dimension(110, 1));
		row.add(deathsCard, BorderLayout.EAST);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
		return row;
	}

	private JPanel lootCard()
	{
		JPanel inner = new JPanel(new BorderLayout(0, 2));
		JLabel caption = label("Total loot value", 16f, Font.PLAIN, OsrsStyle.TEXT);
		caption.setIcon(PixelIcon.COINS);
		caption.setIconTextGap(6);
		inner.add(caption, BorderLayout.NORTH);
		JPanel fromWrap = new JPanel(new BorderLayout());
		fromWrap.setOpaque(false);
		fromWrap.add(lootFrom, BorderLayout.SOUTH);
		JPanel line = new JPanel(new BorderLayout())
		{
			@Override
			public void doLayout()
			{
				// A big number in a narrow window needs the whole line. Total kills is right above it anyway.
				fromWrap.setVisible(lootNumber.getPreferredSize().width + fromWrap.getPreferredSize().width < getWidth());
				super.doLayout();
			}
		};
		line.setOpaque(false);
		line.add(lootNumber, BorderLayout.WEST);
		line.add(fromWrap, BorderLayout.EAST);
		inner.add(line, BorderLayout.CENTER);
		JPanel card = card(inner);
		card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
		return card;
	}

	private JPanel topCard()
	{
		JPanel inner = new JPanel(new BorderLayout(0, 8));
		JPanel head = new JPanel(new BorderLayout(10, 0));
		head.setOpaque(false);
		head.add(topTitle, BorderLayout.WEST);
		OsrsStyle.styleCombo(topSort);
		topSort.setFont(topSort.getFont().deriveFont(Font.PLAIN, 16f));
		topSort.setToolTipText("Show your top 10 by kills, loot value or deaths, or your 10 most recent entries");
		topSort.addActionListener(e -> showTop());
		head.add(topSort, BorderLayout.EAST);
		inner.add(head, BorderLayout.NORTH);
		topRows.setLayout(new BoxLayout(topRows, BoxLayout.Y_AXIS));
		topRows.setOpaque(false);
		inner.add(topRows, BorderLayout.CENTER);
		return card(inner);
	}

	/** Refreshes everything. Call on the Swing thread. */
	void update(int done, int total, Map<String, Integer> killCounts, Map<String, Long> loot, int pointsEarned, int cardsEarned,
		int cardsGraded, Map<String, Integer> deaths, int unknownDeaths, Map<String, Long> doneAt)
	{
		NumberFormat nf = NumberFormat.getIntegerInstance();
		double fraction = total == 0 ? 0 : (double) done / total;

		percentLabel.setText(String.format("%.1f%%", 100.0 * fraction));
		doneFraction = Math.max(0, Math.min(1, fraction));
		boxCount.setText(nf.format(done) + " / " + nf.format(total) + " done");
		repaint();
		pointsNumber.setText(nf.format(pointsEarned));
		cardsNumber.setText(nf.format(cardsEarned));
		gradedNumber.setText(nf.format(cardsGraded));

		long sum = 0;

		if (killCounts != null)
		{
			for (Integer kills : killCounts.values())
			{
				sum += kills == null ? 0 : kills;
			}
		}

		long lootSum = 0;

		if (loot != null)
		{
			for (Long value : loot.values())
			{
				lootSum += value == null ? 0 : Math.max(0, value);
			}
		}

		doneNumber.setText(nf.format(done));
		todoNumber.setText(nf.format(Math.max(0, total - done)));
		killsNumber.setText(nf.format(sum));
		lootNumber.setText(MonsterLogPanel.gp(lootSum));
		lootFrom.setText("from " + nf.format(sum) + (sum == 1 ? " kill" : " kills"));

		int deathSum = Math.max(0, unknownDeaths);

		if (deaths != null)
		{
			for (Integer count : deaths.values())
			{
				deathSum += count == null ? 0 : count;
			}
		}

		deathsNumber.setText(nf.format(deathSum));

		lastKills = killCounts;
		lastLoot = loot;
		lastDeaths = deaths;
		lastUnknownDeaths = Math.max(0, unknownDeaths);
		lastDoneAt = doneAt;
		showTop();

		if (isShowing())
		{
			return;
		}

		// First time it is shown (or after rows change while hidden): fit the window to its content.
		pack();
		setSize(500, getHeight());
		fittedHeight = getHeight();
	}

	/** Fills the top 10 list, sorted by kills or by loot value, or with the 10 monsters you logged most recently. */
	private void showTop()
	{
		if (SORT_DEATHS.equals(topSort.getSelectedItem()))
		{
			showTopKillers();
			return;
		}

		NumberFormat nf = NumberFormat.getIntegerInstance();
		boolean byLoot = topSort.getSelectedIndex() == 1;
		boolean byRecent = SORT_RECENT.equals(topSort.getSelectedItem());
		topTitle.setText(byRecent ? "Recently logged" : byLoot ? "Top loot" : "Top kills");

		Map<String, Integer> kills = lastKills;
		Map<String, Long> loot = lastLoot;
		Map<String, Long> done = lastDoneAt;
		List<String> names = new ArrayList<>();

		if (byRecent)
		{
			if (done != null)
			{
				names.addAll(done.keySet());
			}

			// The newest first.
			names.sort((a, b) ->
			{
				int c = Long.compare(valueOf(done, b), valueOf(done, a));
				return c != 0 ? c : a.compareToIgnoreCase(b);
			});
		}
		else if (byLoot)
		{
			if (loot != null)
			{
				for (Map.Entry<String, Long> e : loot.entrySet())
				{
					if (e.getValue() != null && e.getValue() > 0)
					{
						names.add(e.getKey());
					}
				}
			}

			names.sort((a, b) ->
			{
				int c = Long.compare(valueOf(loot, b), valueOf(loot, a));
				return c != 0 ? c : a.compareToIgnoreCase(b);
			});
		}
		else
		{
			if (kills != null)
			{
				names.addAll(kills.keySet());
			}

			names.sort((a, b) ->
			{
				int c = Integer.compare(kills.get(b), kills.get(a));
				return c != 0 ? c : a.compareToIgnoreCase(b);
			});
		}

		topRows.removeAll();

		if (names.isEmpty())
		{
			topRows.add(label(byRecent ? "Nothing logged yet." : byLoot ? "No loot yet." : "No kills yet.", 16f, Font.PLAIN,
				OsrsStyle.TEXT));
		}

		JPanel grid = boxGrid();

		for (int i = 0; i < Math.min(TOP, names.size()); i++)
		{
			String name = names.get(i);
			Integer killValue = kills == null ? null : kills.get(name);
			int killCount = killValue == null ? 0 : killValue;
			TopBox box = new TopBox(name, i + 1, killCount > 0);
			box.line(nf.format(killCount) + (killCount == 1 ? " kill" : " kills"), killCount > 0 ? OsrsStyle.TEXT : OsrsStyle.TEXT_OFF);

			if (byRecent)
			{
				box.line(LOGGED.format(Instant.ofEpochMilli(valueOf(done, name)).atZone(ZoneId.systemDefault())), OsrsStyle.TEXT);
			}
			else
			{
				long gp = valueOf(loot, name);
				box.line(MonsterLogPanel.gp(gp), gp > 0 ? LOOT_GOLD : OsrsStyle.TEXT_OFF);
			}

			grid.add(box);
		}

		if (grid.getComponentCount() > 0)
		{
			topRows.add(grid);
		}

		topRows.revalidate();
		topRows.repaint();
		fitHeight();
	}

	/**
	 * Fills the top 10 list with the monsters that killed you most, then Unknown (deaths that weren't put on a
	 * monster) in its own spot under them, always shown so it can be edited. Right-click a row to edit its death count.
	 */
	private void showTopKillers()
	{
		NumberFormat nf = NumberFormat.getIntegerInstance();
		topTitle.setText("Top killers");
		Map<String, Integer> kills = lastKills;
		Map<String, Integer> deaths = lastDeaths;
		List<String> names = new ArrayList<>();

		if (deaths != null)
		{
			for (Map.Entry<String, Integer> e : deaths.entrySet())
			{
				if (e.getValue() != null && e.getValue() > 0)
				{
					names.add(e.getKey());
				}
			}
		}

		names.sort((a, b) ->
		{
			int c = Integer.compare(deathsOf(b), deathsOf(a));

			return c != 0 ? c : a.compareToIgnoreCase(b);
		});

		topRows.removeAll();

		if (names.isEmpty())
		{
			topRows.add(label("No deaths yet.", 16f, Font.PLAIN, OsrsStyle.TEXT));
			topRows.add(Box.createVerticalStrut(8));
		}

		// The top 10 monsters, then Unknown (null) in its own spot under them.
		JPanel grid = boxGrid();
		List<String> shown = new ArrayList<>(names.subList(0, Math.min(TOP, names.size())));

		for (int i = 0; i < shown.size(); i++)
		{
			grid.add(killerBox(shown.get(i), i + 1, kills, nf));
		}

		if (grid.getComponentCount() > 0)
		{
			topRows.add(grid);
			topRows.add(Box.createVerticalStrut(12));
		}

		JPanel unknownRow = boxGrid();
		unknownRow.add(killerBox(null, 0, kills, nf));
		topRows.add(unknownRow);

		topRows.revalidate();
		topRows.repaint();
		fitHeight();
	}

	/** The boxes of a top 10 list, two across, each as tall as a box in Death's Monster Log. */
	private static JPanel boxGrid()
	{
		JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
		grid.setOpaque(false);
		grid.setAlignmentX(LEFT_ALIGNMENT);
		return grid;
	}

	/** A box for a monster that killed you, or for Unknown (null). Right-click it to edit the death count. */
	private TopBox killerBox(String name, int place, Map<String, Integer> kills, NumberFormat nf)
	{
		Integer killValue = kills == null || name == null ? null : kills.get(name);
		int killCount = killValue == null ? 0 : killValue;
		int times = deathsOf(name);
		TopBox box = new TopBox(name, place, name == null || killCount > 0);
		box.line(nf.format(times) + (times == 1 ? " death" : " deaths"), MonsterLogPanel.DEATHS_RED);

		if (name != null)
		{
			box.line(nf.format(killCount) + (killCount == 1 ? " kill" : " kills"), killCount > 0 ? OsrsStyle.TEXT : OsrsStyle.TEXT_OFF);
		}

		box.setToolTipText("Right-click to edit the death count");
		box.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				menu(e);
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				menu(e);
			}

			private void menu(MouseEvent e)
			{
				if (!e.isPopupTrigger() || editDeaths == null)
				{
					return;
				}

				JPopupMenu popup = new JPopupMenu();
				JMenuItem edit = new JMenuItem(name == null ? "Edit unknown death count..." : "Edit death count...");
				edit.addActionListener(ev -> editDeaths.accept(name, OverviewWindow.this));
				popup.add(edit);
				OsrsStyle.styleMenu(popup);
				popup.show(e.getComponent(), e.getX(), e.getY());
			}
		});
		return box;
	}

	/**
	 * One monster in a top 10 list, drawn like a box in Death's Monster Log: its name at the top left, its numbers under
	 * it, its picture on the right, and its place (#1 to #10) big and orange in the bottom right corner.
	 */
	private final class TopBox extends JComponent
	{
		private static final int HEIGHT = 92;
		private final String name;
		private final int place;
		private final boolean logged;
		private final List<String> lines = new ArrayList<>();
		private final List<Color> colors = new ArrayList<>();
		// The picture fitted to the box, and what it was fitted from, so it is only resized when something changes.
		private BufferedImage fittedFrom;
		private int fittedSize;
		private BufferedImage fitted;

		/** A null name is Unknown, with no picture and no place. */
		TopBox(String name, int place, boolean logged)
		{
			this.name = name;
			this.place = place;
			this.logged = logged;
			setFont(UIManager.getFont("Label.font"));
		}

		void line(String text, Color color)
		{
			lines.add(text);
			colors.add(color);
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(100, HEIGHT);
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			int w = getWidth();
			int h = getHeight();
			g.setColor(logged ? OsrsStyle.STONE : OsrsStyle.DARK);
			g.fillRect(0, 0, w, h);
			OsrsStyle.bevel(g, 0, 0, w, h, 1, true);

			Font base = getFont() != null ? getFont() : g.getFont();
			Font nameFont = base.deriveFont(Font.BOLD, 16f);
			Font lineFont = base.deriveFont(Font.PLAIN, 16f);
			Font placeFont = base.deriveFont(Font.BOLD, 20f);
			int textX = 10;
			int textRight = w - 8;

			// The picture on the right, only for monsters you have logged, like in Death's Monster Log.
			BufferedImage picture = logged && name != null && pictures != null ? picture((int) Math.round(w * 0.5), h - 10) : null;

			if (picture != null)
			{
				int px = w - 8 - picture.getWidth();
				g.drawImage(picture, px, (h - picture.getHeight()) / 2, null);
				textRight = px - 6;
			}

			g.setFont(nameFont);
			FontMetrics nameMetrics = g.getFontMetrics();
			g.setColor(logged ? OsrsStyle.WHITE : OsrsStyle.TEXT_OFF);
			List<String> nameLines = MonsterLogWindow.wrapName(name == null ? "Unknown Deaths" : name, nameMetrics,
				Math.max(40, textRight - textX));

			for (int i = 0; i < nameLines.size(); i++)
			{
				g.drawString(nameLines.get(i), textX, 20 + i * 16);
			}

			// The numbers sit at the bottom, the last one lowest.
			g.setFont(lineFont);

			for (int i = 0; i < lines.size(); i++)
			{
				g.setColor(colors.get(i));
				g.drawString(lines.get(i), textX, h - 10 - (lines.size() - 1 - i) * 17);
			}

			if (place > 0)
			{
				String text = "#" + place;
				g.setFont(placeFont);
				int x = w - 9 - g.getFontMetrics().stringWidth(text);
				g.setColor(Color.BLACK);
				g.drawString(text, x + 1, h - 9);
				g.setColor(OsrsStyle.ORANGE);
				g.drawString(text, x, h - 10);
			}

			g.dispose();
		}

		private BufferedImage picture(int w, int h)
		{
			BufferedImage source = pictures.apply(name, this::repaint);

			if (source == null)
			{
				return null;
			}

			if (source != fittedFrom || fittedSize != w * 10000 + h)
			{
				fittedFrom = source;
				fittedSize = w * 10000 + h;
				fitted = MonsterLogWindow.fitPicture(source, w, h);
			}

			return fitted;
		}
	}

	/** How many times a monster killed you, or the Unknown deaths for null. */
	private int deathsOf(String name)
	{
		if (name == null)
		{
			return lastUnknownDeaths;
		}

		Integer count = lastDeaths == null ? null : lastDeaths.get(name);
		return count == null ? 0 : count;
	}

	private static long valueOf(Map<String, Long> map, String name)
	{
		Long value = map == null ? null : map.get(name);
		return value == null ? 0 : value;
	}
}
