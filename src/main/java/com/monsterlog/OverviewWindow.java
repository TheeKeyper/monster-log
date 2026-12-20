package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GraphicsConfiguration;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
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

/**
 * A separate window opened from the book icon: how much of the list is done,
 * the done / to do / total kills numbers, the total loot value with deaths beside it, and your top 10 by kills, by loot or by deaths.
 * Doesn't block the game.
 */
final class OverviewWindow extends JDialog
{
	private static final Color DONE = new Color(120, 220, 120);
	private static final Color TODO = new Color(220, 100, 100);
	private static final Color LINE = new Color(70, 70, 70);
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
	private final JPanel doneCard = numberCard(doneNumber, "Done");
	private final JPanel todoCard = numberCard(todoNumber, "To do");
	private final JPanel killsCard = numberCard(killsNumber, "Total kills");
	private final JPanel deathsCard = numberCard(deathsNumber, "Deaths");
	private final JPanel numberBoxes = new JPanel();
	private boolean deathsShown = true;
	// Opens the box for editing a death count: the monster's name (null for Unknown) and the window to show it over.
	private final BiConsumer<String, Component> editDeaths;

	// The points and cards boxes, and the gap under them. Hidden along with the card collection.
	private final JPanel cardsRow = cardsRow();
	private final java.awt.Component cardsGap = Box.createVerticalStrut(8);

	OverviewWindow(Window owner, boolean cardsShown, boolean deathsShown, BiConsumer<String, Component> editDeaths)
	{
		super(owner, "Death's Monster Log overview", ModalityType.MODELESS);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		this.editDeaths = editDeaths;

		JPanel content = new Content();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

		content.add(header());
		content.add(Box.createVerticalStrut(12));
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

	private JPanel header()
	{
		JPanel row = new JPanel(new BorderLayout(10, 0));
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);

		JLabel logo = new JLabel();
		logo.setIcon(MonsterLogPanel.logoIcon(40, 50));

		JPanel words = new JPanel(new BorderLayout());
		words.setOpaque(false);
		words.add(label("Death's Monster Log", 32f, Font.BOLD, OsrsStyle.ORANGE), BorderLayout.CENTER);
		words.add(label("Overview", 16f, Font.PLAIN, OsrsStyle.TEXT), BorderLayout.SOUTH);

		row.add(logo, BorderLayout.WEST);
		row.add(words, BorderLayout.CENTER);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
		return row;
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
		big.add(label("Monsters done", 16f, Font.PLAIN, OsrsStyle.TEXT), BorderLayout.NORTH);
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

	private static JPanel numberCard(JLabel number, String caption)
	{
		JPanel p = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
		number.setHorizontalAlignment(SwingConstants.CENTER);
		JLabel c = label(caption, 16f, Font.PLAIN, OsrsStyle.TEXT);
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
		inner.add(label("Total loot value", 16f, Font.PLAIN, OsrsStyle.TEXT), BorderLayout.NORTH);
		JPanel line = new JPanel(new BorderLayout());
		line.setOpaque(false);
		line.add(lootNumber, BorderLayout.WEST);
		JPanel fromWrap = new JPanel(new BorderLayout());
		fromWrap.setOpaque(false);
		fromWrap.add(lootFrom, BorderLayout.SOUTH);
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
		int lootMonsters = 0;

		if (loot != null)
		{
			for (Long value : loot.values())
			{
				if (value != null && value > 0)
				{
					lootSum += value;
					lootMonsters++;
				}
			}
		}

		doneNumber.setText(nf.format(done));
		todoNumber.setText(nf.format(Math.max(0, total - done)));
		killsNumber.setText(nf.format(sum));
		lootNumber.setText(MonsterLogPanel.gp(lootSum));
		lootFrom.setText("from " + nf.format(lootMonsters) + (lootMonsters == 1 ? " monster" : " monsters"));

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

		for (int i = 0; i < Math.min(TOP, names.size()); i++)
		{
			String name = names.get(i);
			Integer killValue = kills == null ? null : kills.get(name);
			int killCount = killValue == null ? 0 : killValue;
			JPanel row = new JPanel(new BorderLayout(10, 0));
			row.setOpaque(false);
			row.setBorder(BorderFactory.createCompoundBorder(
				i == 0 ? BorderFactory.createEmptyBorder() : BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
				BorderFactory.createEmptyBorder(5, 0, 5, 0)));

			JLabel place = label(String.valueOf(i + 1), 16f, Font.BOLD, OsrsStyle.TEXT);
			place.setPreferredSize(new Dimension(26, 20));
			JPanel left = new JPanel(new BorderLayout(6, 0));
			left.setOpaque(false);
			left.add(place, BorderLayout.WEST);
			left.add(label(name, 16f, Font.PLAIN, killCount > 0 ? DONE : TODO), BorderLayout.CENTER);

			JPanel right = new JPanel(new BorderLayout(14, 0));
			right.setOpaque(false);
			String day = byRecent ? LOGGED.format(Instant.ofEpochMilli(valueOf(done, name)).atZone(ZoneId.systemDefault())) : null;
			right.add(byRecent ? label(day, 16f, Font.PLAIN, OsrsStyle.TEXT)
				: label(MonsterLogPanel.gp(valueOf(loot, name)), 16f, Font.PLAIN, OsrsStyle.ORANGE), BorderLayout.CENTER);
			right.add(label(nf.format(killCount) + (killCount == 1 ? " kill" : " kills"), 16f, Font.PLAIN,
				OsrsStyle.TEXT), BorderLayout.EAST);

			row.add(left, BorderLayout.CENTER);
			row.add(right, BorderLayout.EAST);
			row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
			topRows.add(row);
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
		}

		// The top 10 monsters, then Unknown (null) in its own spot under them.
		List<String> shown = new ArrayList<>(names.subList(0, Math.min(TOP, names.size())));
		shown.add(null);

		for (int i = 0; i < shown.size(); i++)
		{
			String name = shown.get(i);
			Integer killValue = kills == null || name == null ? null : kills.get(name);
			int killCount = killValue == null ? 0 : killValue;
			int times = deathsOf(name);
			JPanel row = new JPanel(new BorderLayout(10, 0));
			row.setOpaque(false);
			row.setBorder(BorderFactory.createCompoundBorder(
				name == null ? BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(names.isEmpty() ? 8 : 12, 0, 0, 0),
					BorderFactory.createMatteBorder(2, 0, 0, 0, LINE))
					: i == 0 ? BorderFactory.createEmptyBorder() : BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
				BorderFactory.createEmptyBorder(5, 0, 5, 0)));
			row.setToolTipText("Right-click to edit the death count");

			JLabel place = label(name == null ? "" : String.valueOf(i + 1), 16f, Font.BOLD, OsrsStyle.TEXT);
			place.setPreferredSize(new Dimension(26, 20));
			JPanel left = new JPanel(new BorderLayout(6, 0));
			left.setOpaque(false);
			left.add(place, BorderLayout.WEST);
			left.add(label(name == null ? "Unknown" : name, 16f, Font.PLAIN, name == null ? OsrsStyle.TEXT : killCount > 0 ? DONE : TODO),
				BorderLayout.CENTER);

			JPanel right = new JPanel(new BorderLayout(14, 0));
			right.setOpaque(false);
			right.add(label(nf.format(times) + (times == 1 ? " death" : " deaths"), 16f, Font.PLAIN, MonsterLogPanel.DEATHS_RED),
				BorderLayout.CENTER);
			right.add(label(name == null ? "" : nf.format(killCount) + (killCount == 1 ? " kill" : " kills"), 16f, Font.PLAIN,
				OsrsStyle.TEXT), BorderLayout.EAST);

			row.add(left, BorderLayout.CENTER);
			row.add(right, BorderLayout.EAST);
			row.setMaximumSize(new Dimension(Integer.MAX_VALUE, name == null ? 50 : 32));
			row.addMouseListener(new MouseAdapter()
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
					JMenuItem edit = new JMenuItem("Edit death count...");
					edit.addActionListener(ev -> editDeaths.accept(name, OverviewWindow.this));
					popup.add(edit);
					OsrsStyle.styleMenu(popup);
					popup.show(e.getComponent(), e.getX(), e.getY());
				}
			});
			topRows.add(row);
		}

		topRows.revalidate();
		topRows.repaint();
		fitHeight();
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
