package com.monsterlog;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The big Monster Log window, opened from the Monster Log button at the top of the side panel. It looks like the
 * game's collection log: the title at the top, tabs under it (A to Z, Done, To do, and the ranked Most kills, Most loot,
 * Deaths and Recent) with a search box, the letters down the left, and on the right a scrolling grid of monster boxes, 4
 * across. A box shows the monster's name and kill count, with its wiki picture and a green check once it is logged.
 * Right-click a box for the same actions as the side panel. The overall bar, loot value, deaths, Refresh list and
 * Add monster are along the bottom.
 */
final class MonsterLogWindow extends JDialog
{
	private static final Color DONE = new Color(120, 220, 120);
	private static final Color SOME = OsrsStyle.YELLOW;
	private static final Color LOOT_GOLD = new Color(255, 200, 60);
	// The ranked tabs (Most kills, Most loot, Recent) show at most this many.
	static final int RANKED_MAX = 100;

	/** The tabs across the top, in order. A to Z, Done and To do filter the letters; the others are one ranked list. */
	private enum Tab
	{
		A_TO_Z("A to Z", "Every monster/NPC, letter by letter"),
		DONE("Done", "Only the ones you have logged"),
		TODO("To do", "Only the ones you haven't logged yet"),
		MOST_KILLS("Most kills", "Your top " + RANKED_MAX + " by kills, most first"),
		MOST_LOOT("Most loot", "Your top " + RANKED_MAX + " by loot value, highest first"),
		DEATHS("Most deaths", "Your top " + RANKED_MAX + " by deaths, most first"),
		RECENT("Most recent", "The " + RANKED_MAX + " most recently logged");

		final String label;
		final String tip;

		Tab(String label, String tip)
		{
			this.label = label;
			this.tip = tip;
		}

		boolean ranked()
		{
			return this == MOST_KILLS || this == MOST_LOOT || this == DEATHS || this == RECENT;
		}
	}

	/** A letter on the left (or All, at the top): its name, how many are done, and whether the current tab has nothing to show for it. */
	static final class Letter
	{
		final String label;
		final int done;
		final int total;
		final boolean dim;

		Letter(String label, int done, int total, boolean dim)
		{
			this.label = label;
			this.done = done;
			this.total = total;
			this.dim = dim;
		}
	}

	/** A monster: its kill count, whether it is logged, its loot value, how many times it has killed you, and when it was logged (0 if not). */
	private static final class Row
	{
		final String name;
		final int count;
		final boolean logged;
		final long loot;
		final int deaths;
		final long doneAt;

		Row(String name, int count, boolean logged, long loot, int deaths, long doneAt)
		{
			this.name = name;
			this.count = count;
			this.logged = logged;
			this.loot = loot;
			this.deaths = deaths;
			this.doneAt = doneAt;
		}
	}

	/** One box in the grid: the monster, and its place in a ranked list (0 when not ranked). */
	private static final class Box
	{
		final Row row;
		final int rank;
		// The deaths that weren't put on a monster, at the end of Most deaths. It has no picture, check or place.
		final boolean unknown;

		Box(Row row, int rank)
		{
			this.row = row;
			this.rank = rank;
			this.unknown = false;
		}

		/** The Unknown Deaths box. */
		Box(int unknownDeaths)
		{
			this.row = new Row("Unknown Deaths", 0, true, 0, unknownDeaths, 0);
			this.rank = 0;
			this.unknown = true;
		}
	}

	private final MonsterLogPanel panel;

	private final DefaultListModel<Letter> letterModel = new DefaultListModel<>();
	private final JList<Letter> letters = new JList<>(letterModel);
	private final List<TabButton> tabButtons = new ArrayList<>();
	private Tab tab = Tab.A_TO_Z;

	// Which numbers the boxes show under each name, picked with the tick boxes in the heading. Saved.
	private final JCheckBox showKills = new JCheckBox("Kills");
	private final JCheckBox showLoot = new JCheckBox("Loot");
	private final JCheckBox showDeaths = new JCheckBox("Deaths");
	private final Heading heading = new Heading();
	private final Grid grid = new Grid();
	private final JScrollPane gridScroll;

	// The total loot value and the deaths sit in two sunken boxes beside the bottom bar, each a name on the left and
	// its number on the right. When the window is too narrow, fitCounts() makes their text smaller so they still fit.
	private final JLabel lootSummary = new JLabel();
	private final JLabel deathsSummary = new JLabel();
	private final JLabel lootCaption = new JLabel("Loot");
	private final JLabel deathsCaption = new JLabel("Deaths");
	private final JPanel lootBox = countBox(lootCaption, lootSummary, 196);
	private final JPanel deathsBox = countBox(deathsCaption, deathsSummary, 110);
	private boolean deathsShown = true;
	private static final int COUNTS_GAP = 8;
	private static final float COUNTS_SIZE = 16f;
	// The bottom bar's width.
	static final int BAR_WIDTH = 460;
	private final JPanel counts = new JPanel();
	private Font captionFont;
	private Font valueFont;
	private final MonsterLogPanel.ProgressBar totalBar = new MonsterLogPanel.ProgressBar(true);
	private final JButton addButton = new JButton("Add monster");
	private final JButton refreshButton = new JButton("Refresh list");
	private final JCheckBox skipBox = new JCheckBox("Skip book opening");
	private final BookIntro intro = new BookIntro();

	private boolean searchFocused = false;
	private final JTextField filterField = new JTextField()
	{
		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);

			if (!getText().isEmpty() || searchFocused)
			{
				return;
			}

			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setColor(new Color(190, 190, 190));
			g2.setFont(getFont());
			FontMetrics metrics = g2.getFontMetrics();
			int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
			g2.drawString("Search Name Here", getInsets().left + 2, y);
			g2.dispose();
		}
	};

	// Every monster by letter (A to Z, then #), whatever the tab and search.
	private final List<List<Row>> groups = new ArrayList<>();
	private int selectedGroup = -1;
	private boolean updating = false;
	// What the grid showed last time, so it only jumps back to the top when something else is shown.
	private String shownKey = "";

	private Set<String> masterList;
	private Map<String, Integer> killCounts;
	private Map<String, Long> doneAt;
	private Map<String, Long> loot;
	private Map<String, Integer> deaths;
	private int unknownDeaths;
	private boolean loggedIn = false;

	MonsterLogWindow(Window owner, MonsterLogPanel panel)
	{
		super(owner, "Death's Monster Log", ModalityType.MODELESS);
		this.panel = panel;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		for (int i = 0; i < MonsterLogPanel.GROUP_KEYS.size(); i++)
		{
			groups.add(new ArrayList<>());
		}

		JPanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 10));
		content.setBorder(BorderFactory.createEmptyBorder(10, 16, 14, 16));

		// The title and the tagline on the left, over the A to Z tab, with the X on the right.
		TitleBar title = new TitleBar("Death's Monster Log", 28f, null, 23);
		CloseButton close = new CloseButton();
		close.addActionListener(e -> dispose());
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setOpaque(false);
		titleRow.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
		titleRow.add(title, BorderLayout.CENTER);
		titleRow.add(close, BorderLayout.EAST);

		// The tabs, with the search box on the right.
		JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		tabRow.setOpaque(false);

		for (Tab t : Tab.values())
		{
			TabButton button = new TabButton(t);
			tabButtons.add(button);
			tabRow.add(button);
		}

		filterField.setToolTipText("Find a monster/NPC by name");
		filterField.setFont(filterField.getFont().deriveFont(Font.PLAIN, 16f));
		OsrsStyle.styleField(filterField);
		filterField.setPreferredSize(new Dimension(240, 32));
		filterField.addFocusListener(new FocusAdapter()
		{
			@Override
			public void focusGained(FocusEvent e)
			{
				searchFocused = true;
				filterField.repaint();
			}

			@Override
			public void focusLost(FocusEvent e)
			{
				searchFocused = false;
				filterField.repaint();
			}
		});
		filterField.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				refresh();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				refresh();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				refresh();
			}
		});

		JPanel controls = new JPanel(new BorderLayout(10, 0));
		controls.setOpaque(false);
		controls.add(tabRow, BorderLayout.CENTER);
		controls.add(filterField, BorderLayout.EAST);

		JPanel top = new JPanel(new BorderLayout(0, 8));
		top.setOpaque(false);
		top.add(titleRow, BorderLayout.NORTH);
		top.add(controls, BorderLayout.SOUTH);
		content.add(top, BorderLayout.NORTH);

		// Letters down the left.
		letters.setCellRenderer(new LetterRenderer());
		letters.setFixedCellHeight(32);
		letters.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		letters.setBackground(OsrsStyle.WELL);
		letters.addListSelectionListener(e ->
		{
			if (!e.getValueIsAdjusting() && !updating && letters.getSelectedIndex() >= 0)
			{
				letterPicked(groupAt(letters.getSelectedIndex()));
			}
		});
		// Clicking the letter that is already picked still goes back to it from a search or a ranked tab.
		letters.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				int index = letters.locationToIndex(e.getPoint());

				if (index >= 0 && index == letters.getSelectedIndex() && letters.getCellBounds(index, index).contains(e.getPoint()))
				{
					letterPicked(groupAt(index));
				}
			}
		});
		JScrollPane letterScroll = new JScrollPane(letters,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		letterScroll.setBorder(OsrsStyle.sunken());
		letterScroll.getViewport().setBackground(OsrsStyle.WELL);
		letterScroll.setPreferredSize(new Dimension(230, 100));

		// On the right: the heading stays put while the grid under it scrolls.
		gridScroll = new JScrollPane(grid,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		gridScroll.setBorder(BorderFactory.createEmptyBorder());
		gridScroll.setOpaque(false);
		gridScroll.getViewport().setOpaque(false);
		gridScroll.getVerticalScrollBar().setUnitIncrement(Grid.SCROLL_STEP);

		JPanel page = new JPanel(new BorderLayout());
		page.setBackground(OsrsStyle.WELL);
		page.setBorder(OsrsStyle.sunken());
		page.add(heading, BorderLayout.NORTH);
		page.add(gridScroll, BorderLayout.CENTER);

		JPanel middle = new JPanel(new BorderLayout(12, 0));
		middle.setOpaque(false);
		middle.add(letterScroll, BorderLayout.WEST);
		middle.add(page, BorderLayout.CENTER);
		content.add(middle, BorderLayout.CENTER);

		// Along the bottom: the overall bar, the total loot value and deaths, and the Refresh list and Add buttons.
		captionFont = lootCaption.getFont().deriveFont(Font.PLAIN, COUNTS_SIZE);
		valueFont = lootSummary.getFont().deriveFont(Font.BOLD, COUNTS_SIZE);
		lootCaption.setForeground(OsrsStyle.TEXT);
		deathsCaption.setForeground(OsrsStyle.TEXT);
		lootSummary.setForeground(OsrsStyle.ORANGE);
		deathsSummary.setForeground(MonsterLogPanel.DEATHS_RED);

		for (JLabel l : new JLabel[]{lootCaption, deathsCaption})
		{
			l.setFont(captionFont);
		}

		for (JLabel l : new JLabel[]{lootSummary, deathsSummary})
		{
			l.setFont(valueFont);
		}

		JPanel barBox = new JPanel(new BorderLayout())
		{
			@Override
			public Dimension getPreferredSize()
			{
				return new Dimension(BAR_WIDTH, BOX_HEIGHT);
			}
		};
		barBox.setOpaque(false);
		totalBar.setFaded(true);
		barBox.add(totalBar, BorderLayout.CENTER);
		JPanel barHolder = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		barHolder.setOpaque(false);
		barHolder.add(barBox);

		counts.setLayout(new FlowLayout(FlowLayout.LEFT, COUNTS_GAP, 0));
		counts.setBorder(BorderFactory.createEmptyBorder(0, COUNTS_GAP, 0, 0));
		counts.setOpaque(false);
		counts.addComponentListener(new ComponentAdapter()
		{
			@Override
			public void componentResized(ComponentEvent e)
			{
				fitCounts();
			}
		});
		counts.add(lootBox);
		counts.add(deathsBox);

		addButton.setToolTipText("Add a monster or NPC that isn't on the list");
		addButton.addActionListener(e -> panel.promptAdd());
		addButton.setFont(addButton.getFont().deriveFont(Font.PLAIN, 16f));
		refreshButton.setToolTipText("Check the monster list sources for new entries. Never removes anything.");
		refreshButton.addActionListener(e -> panel.refreshList());
		refreshButton.setFont(refreshButton.getFont().deriveFont(Font.PLAIN, 16f));
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		buttons.setOpaque(false);
		// Order: refresh, add.
		buttons.add(refreshButton);
		buttons.add(addButton);
		OsrsStyle.styleButtons(buttons, null, 4, 16);

		// The box that turns off the book opening, left of the buttons. It is saved, so it stays ticked.
		skipBox.setOpaque(false);
		skipBox.setFocusPainted(false);
		skipBox.setForeground(OsrsStyle.TEXT);
		skipBox.setFont(skipBox.getFont().deriveFont(Font.PLAIN, 16f));
		skipBox.setIcon(new TickIcon(false));
		skipBox.setSelectedIcon(new TickIcon(true));
		skipBox.setIconTextGap(8);
		skipBox.setToolTipText("Open straight to the log, without the book opening");
		skipBox.setSelected(panel.skipBookOpening());
		skipBox.addActionListener(e -> panel.setSkipBookOpening(skipBox.isSelected()));
		buttons.add(skipBox, 0);

		JPanel bottom = new JPanel(new BorderLayout(0, 0));
		bottom.setOpaque(false);
		bottom.add(barHolder, BorderLayout.WEST);
		bottom.add(counts, BorderLayout.CENTER);
		bottom.add(buttons, BorderLayout.EAST);
		content.add(bottom, BorderLayout.SOUTH);

		setContentPane(content);
		setGlassPane(intro);

		int screenHeight = java.awt.Toolkit.getDefaultToolkit().getScreenSize().height;
		int screenWidth = java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
		setSize(Math.min(1250, screenWidth - 40), Math.min(920, screenHeight - 60));
		setMinimumSize(new Dimension(Math.min(900, screenWidth - 40), Math.min(520, screenHeight - 60)));
	}

	/**
	 * Every time the window is opened it starts on All, with the list on the left scrolled to the top, and plays the
	 * book opening first unless Skip book opening is ticked.
	 */
	@Override
	public void setVisible(boolean visible)
	{
		boolean opening = visible && !isVisible();

		if (opening)
		{
			boolean[] shows = panel.boxShows();
			showKills.setSelected(shows[0]);
			showLoot.setSelected(shows[1]);
			showDeaths.setSelected(shows[2]);
			selectedGroup = groups.size();
			refresh();
			letters.ensureIndexIsVisible(0);
			skipBox.setSelected(panel.skipBookOpening());
		}

		if (!visible)
		{
			intro.finish();
		}

		super.setVisible(visible);

		// Every time it opens, the book opens first, unless the box says to skip it.
		if (opening && !skipBox.isSelected())
		{
			intro.play();
		}
	}

	/** A Show in boxes tick changed: save it and resize the boxes to fit. */
	private void showChanged()
	{
		panel.setBoxShows(showKills.isSelected(), showLoot.isSelected(), showDeaths.isSelected());
		grid.revalidate();
		grid.repaint();
	}

	/** A letter was clicked: show it. From a ranked tab this goes back to A to Z, and a search is cleared. */
	private void letterPicked(int group)
	{
		selectedGroup = group;

		if (tab.ranked())
		{
			tab = Tab.A_TO_Z;
		}

		if (!searchText().isEmpty())
		{
			// Clearing the box refreshes by itself.
			filterField.setText("");
			return;
		}

		refresh();
	}

	/** The list on the left starts with All, then the letters: list place 0 is all of them, 1 is A, and so on. */
	private int groupAt(int listIndex)
	{
		return listIndex == 0 ? groups.size() : listIndex - 1;
	}

	private int listIndexOf(int group)
	{
		return group == groups.size() ? 0 : group + 1;
	}

	private void tabPicked(Tab picked)
	{
		tab = picked;
		refresh();
	}

	/** Same as the side panel's button: greyed out while the list is being checked. */
	void setRefreshing(boolean refreshing)
	{
		refreshButton.setEnabled(!refreshing);
		refreshButton.setText(refreshing ? "Refreshing..." : "Refresh list");
	}

	/** Refreshes everything from the current list and kill counts. Call on the Swing thread. */
	void setData(Set<String> masterList, Map<String, Integer> killCounts, boolean loggedIn, Map<String, Long> doneAt,
		Map<String, Long> loot, Map<String, Integer> deaths, int unknownDeaths)
	{
		this.masterList = masterList;
		this.killCounts = killCounts;
		this.loggedIn = loggedIn;
		this.doneAt = doneAt;
		this.loot = loot;
		this.deaths = deaths;
		this.unknownDeaths = unknownDeaths;
		refresh();
	}

	/** Shows or hides the deaths (the Deaths tab, the bottom box and the letter heading's count), to match the Show deaths setting. */
	void setDeathsShown(boolean shown)
	{
		deathsShown = shown;

		if (!shown && tab == Tab.DEATHS)
		{
			tab = Tab.A_TO_Z;
		}

		refresh();
	}

	/** Ticks the Skip book opening box to match the setting, after it was changed in the Settings window. */
	void skipChanged()
	{
		skipBox.setSelected(panel.skipBookOpening());
	}

	static final int BOX_HEIGHT = 26;
	// The room in a box besides its two words: the border on each side and the gap between the words.
	private static final int BOX_PADDING = 10 + 16;

	/** A sunken box with a name on the left and its number on the right, at least this wide at full text size. */
	static JPanel countBox(JLabel caption, JLabel value, int minWidth)
	{
		JPanel box = new JPanel(new BorderLayout(16, 0))
		{
			@Override
			public Dimension getPreferredSize()
			{
				float scale = value.getFont().getSize2D() / COUNTS_SIZE;
				int words = caption.getPreferredSize().width + value.getPreferredSize().width + BOX_PADDING;
				return new Dimension(Math.max(Math.round(minWidth * scale), words), BOX_HEIGHT);
			}
		};
		box.setBackground(OsrsStyle.WELL);
		box.setBorder(OsrsStyle.sunken());
		box.add(caption, BorderLayout.WEST);
		box.add(value, BorderLayout.EAST);
		return box;
	}

	/** Makes the bottom boxes and their text smaller, down to half size, until they fit on their line. Full size when they fit. */
	private void fitCounts()
	{
		int room = counts.getWidth();

		if (room <= 0)
		{
			return;
		}

		float scale = 1f;
		setCountsScale(scale);

		while (scale > 0.5f && countsWidth() > room)
		{
			scale -= 0.05f;
			setCountsScale(scale);
		}

		counts.revalidate();
	}

	private void setCountsScale(float scale)
	{
		float size = COUNTS_SIZE * scale;

		if (lootSummary.getFont().getSize2D() == size)
		{
			return;
		}

		for (JLabel l : new JLabel[]{lootCaption, deathsCaption})
		{
			l.setFont(captionFont.deriveFont(size));
		}

		for (JLabel l : new JLabel[]{lootSummary, deathsSummary})
		{
			l.setFont(valueFont.deriveFont(size));
		}
	}

	/** How wide the bottom boxes are at their current text size, gaps included. */
	private int countsWidth()
	{
		int width = COUNTS_GAP;

		for (JPanel box : new JPanel[]{lootBox, deathsBox})
		{
			if (box.isVisible())
			{
				width += box.getPreferredSize().width + COUNTS_GAP;
			}
		}

		return width;
	}

	private String searchText()
	{
		return filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase();
	}

	/** Whether a monster belongs on one of the letter tabs. */
	private boolean passes(Row row, Tab t)
	{
		switch (t)
		{
			case DONE:
				return row.logged;
			case TODO:
				return !row.logged;
			default:
				return true;
		}
	}

	/** The letter as shown in the window: A to Z, and # for names that don't start with a letter. */
	private static String letterLabel(int group)
	{
		return group == MonsterLogPanel.GROUP_KEYS.size() - 1 ? "#" : MonsterLogPanel.GROUP_KEYS.get(group);
	}

	private void refresh()
	{
		int n = groups.size();
		long allLoot = 0;
		int allDeaths = Math.max(0, unknownDeaths);
		int done = 0;
		int total = 0;

		if (deaths != null)
		{
			for (Integer times : deaths.values())
			{
				allDeaths += times == null ? 0 : times;
			}
		}

		for (List<Row> group : groups)
		{
			group.clear();
		}

		if (loggedIn && killCounts != null)
		{
			// The saved list plus anything killed that isn't on it (new content).
			Set<String> all = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

			if (masterList != null)
			{
				all.addAll(masterList);
			}

			all.addAll(killCounts.keySet());

			for (String name : all)
			{
				Integer count = killCounts.get(name);
				Long gpValue = loot == null ? null : loot.get(name);
				Integer times = deaths == null ? null : deaths.get(name);
				Long when = doneAt == null ? null : doneAt.get(name);
				Row row = new Row(name, count == null ? 0 : count, count != null, gpValue == null ? 0 : gpValue,
					times == null ? 0 : times, when == null ? 0 : when);
				groups.get(MonsterLogPanel.groupIndex(name)).add(row);
				allLoot += row.loot;
				total++;

				if (row.logged)
				{
					done++;
				}
			}
		}

		NumberFormat nf = NumberFormat.getIntegerInstance();
		if (loggedIn)
		{
			totalBar.setText(MonsterLogPanel.ProgressBar.percent(done, total), nf.format(done) + " / " + nf.format(total) + " done");
		}
		else
		{
			totalBar.setText("Log in to use your Monster Log");
		}

		totalBar.setFraction(total == 0 ? 0 : (double) done / total);
		lootSummary.setText(MonsterLogPanel.gp(allLoot));
		deathsSummary.setText(nf.format(allDeaths));
		lootBox.setVisible(loggedIn);
		deathsBox.setVisible(loggedIn && deathsShown);
		fitCounts();

		for (TabButton button : tabButtons)
		{
			button.setVisible(button.tab != Tab.DEATHS || deathsShown);
			button.repaint();
		}

		String text = searchText();
		boolean letterView = !tab.ranked() && text.isEmpty();

		// The letters: their counts are always for everything; a letter is dim when the current tab has nothing in it.
		updating = true;
		letterModel.clear();
		int allDone = 0;
		int allMatching = 0;

		for (List<Row> group : groups)
		{
			for (Row row : group)
			{
				allDone += row.logged ? 1 : 0;
				allMatching += passes(row, tab) ? 1 : 0;
			}
		}

		letterModel.addElement(new Letter("Monsters: All", allDone, total, total == 0 || (!tab.ranked() && allMatching == 0)));

		for (int i = 0; i < n; i++)
		{
			int letterDone = 0;
			int matching = 0;

			for (Row row : groups.get(i))
			{
				letterDone += row.logged ? 1 : 0;
				matching += passes(row, tab) ? 1 : 0;
			}

			int letterTotal = groups.get(i).size();
			boolean dim = letterTotal == 0 || (!tab.ranked() && matching == 0);
			letterModel.addElement(new Letter("Monsters: " + letterLabel(i), letterDone, letterTotal, dim));
		}

		if (selectedGroup < 0 || selectedGroup > n)
		{
			selectedGroup = n;
		}

		if (letterView)
		{
			letters.setSelectedIndex(listIndexOf(selectedGroup));
			letters.ensureIndexIsVisible(listIndexOf(selectedGroup));
		}
		else
		{
			letters.clearSelection();
		}

		updating = false;

		// What goes in the grid, and the heading over it.
		List<Box> boxes = new ArrayList<>();
		String key;

		if (!loggedIn)
		{
			heading.show("Log in", null, null);
			grid.setBoxes(boxes, "Log in to use your Monster Log");
			key = "login";
		}
		else if (tab.ranked())
		{
			List<Row> ranked = ranked();

			for (int i = 0; i < ranked.size(); i++)
			{
				if (text.isEmpty() || ranked.get(i).name.toLowerCase().contains(text))
				{
					boxes.add(new Box(ranked.get(i), i + 1));
				}
			}

			// Always there, even at 0, so it can be edited.
			if (tab == Tab.DEATHS && "unknown deaths".contains(text))
			{
				boxes.add(new Box(Math.max(0, unknownDeaths)));
			}

			heading.show(tab.label, null, text.isEmpty() ? tab.tip : boxes.size() + " found for \"" + filterField.getText().trim() + "\"");
			grid.setBoxes(boxes, text.isEmpty() ? "Nothing here yet" : "Nothing found");
			key = tab + "|" + text;
		}
		else if (!text.isEmpty())
		{
			for (List<Row> group : groups)
			{
				for (Row row : group)
				{
					if (passes(row, tab) && row.name.toLowerCase().contains(text))
					{
						boxes.add(new Box(row, 0));
					}
				}
			}

			heading.show("Search: " + filterField.getText().trim(), null,
				boxes.size() + " found" + (tab == Tab.A_TO_Z ? "" : " in " + tab.label));
			grid.setBoxes(boxes, "Nothing found");
			key = tab + "|" + text;
		}
		else
		{
			// One letter, or every letter when All is picked.
			List<Row> group = new ArrayList<>();

			if (selectedGroup == n)
			{
				for (List<Row> each : groups)
				{
					group.addAll(each);
				}
			}
			else
			{
				group = groups.get(selectedGroup);
			}

			int letterDone = 0;
			long letterKills = 0;
			long letterLoot = 0;
			int letterDeaths = 0;

			for (Row row : group)
			{
				if (passes(row, tab))
				{
					boxes.add(new Box(row, 0));
				}

				letterDone += row.logged ? 1 : 0;
				letterKills += row.count;
				letterLoot += row.loot;
				letterDeaths += row.deaths;
			}

			heading.show("Monsters: " + (selectedGroup == n ? "All" : letterLabel(selectedGroup)),
				new long[]{letterDone, group.size(), letterKills, letterLoot, letterDeaths}, null);
			grid.setBoxes(boxes, group.isEmpty() ? "No monsters/NPCs here" : "Nothing here yet");
			key = tab + "|" + selectedGroup;
		}

		heading.setTicksShown(loggedIn && !tab.ranked());
		grid.setRankedTab(tab.ranked());
		grid.setDeathsTab(tab == Tab.DEATHS);
		grid.setLootTab(tab == Tab.MOST_LOOT);

		if (!key.equals(shownKey))
		{
			shownKey = key;
			gridScroll.getViewport().setViewPosition(new java.awt.Point(0, 0));
		}
	}

	/** The ranked list for the current ranked tab, across all letters. */
	private List<Row> ranked()
	{
		List<Row> list = new ArrayList<>();

		for (List<Row> group : groups)
		{
			for (Row row : group)
			{
				if (tab == Tab.MOST_KILLS ? row.logged : tab == Tab.MOST_LOOT ? row.loot > 0 : tab == Tab.DEATHS ? row.deaths > 0 : row.doneAt > 0)
				{
					list.add(row);
				}
			}
		}

		if (tab == Tab.MOST_KILLS)
		{
			list.sort((a, b) -> a.count != b.count ? Integer.compare(b.count, a.count) : a.name.compareToIgnoreCase(b.name));
		}
		else if (tab == Tab.MOST_LOOT)
		{
			list.sort((a, b) -> a.loot != b.loot ? Long.compare(b.loot, a.loot) : a.name.compareToIgnoreCase(b.name));
		}
		else if (tab == Tab.DEATHS)
		{
			list.sort((a, b) -> a.deaths != b.deaths ? Integer.compare(b.deaths, a.deaths) : a.name.compareToIgnoreCase(b.name));
		}
		else
		{
			list.sort((a, b) -> a.doneAt != b.doneAt ? Long.compare(b.doneAt, a.doneAt) : a.name.compareToIgnoreCase(b.name));
		}

		return list.size() > RANKED_MAX ? new ArrayList<>(list.subList(0, RANKED_MAX)) : list;
	}

	/** The color for a done count, like the collection log: white for none, yellow for some, green for all. */
	static Color progressColor(long done, long total)
	{
		return total > 0 && done >= total ? DONE : done > 0 ? SOME : OsrsStyle.WHITE;
	}

	/** Text with the game's black shadow under it. */
	static void shadowed(Graphics2D g, String text, int x, int y, Color color)
	{
		g.setColor(Color.BLACK);
		g.drawString(text, x + 1, y + 1);
		g.setColor(color);
		g.drawString(text, x, y);
	}

	/**
	 * The heading over the grid, which stays put while the grid scrolls: the letter (or the tab's name) and under
	 * it "Logged: 7/85  Kills: ...  Loot: ...  Deaths: ..." for that letter, or a line of text.
	 */
	private final class Heading extends JComponent
	{
		private String title = "";
		private long[] numbers;
		private String line;
		// "Show in boxes:" with a tick box each for kills, loot and deaths, on the right of the second line.
		private final JPanel showRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));

		Heading()
		{
			setFont(new JLabel().getFont());
			setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
			setLayout(null);
			showRow.setOpaque(false);
			JLabel label = new JLabel("Show in boxes:");
			label.setForeground(OsrsStyle.TEXT);
			label.setFont(label.getFont().deriveFont(Font.PLAIN, 16f));
			label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
			showRow.add(label);

			for (JCheckBox box : new JCheckBox[]{showKills, showLoot, showDeaths})
			{
				box.setOpaque(false);
				box.setFocusPainted(false);
				box.setForeground(OsrsStyle.TEXT);
				box.setFont(box.getFont().deriveFont(Font.PLAIN, 16f));
				box.setIcon(new TickIcon(false));
				box.setSelectedIcon(new TickIcon(true));
				box.setIconTextGap(6);
				box.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 14));
				box.addActionListener(e -> showChanged());
				showRow.add(box);
			}

			showKills.setToolTipText("Show each monster's kill count in its box");
			showLoot.setToolTipText("Show each monster's loot value in its box");
			showDeaths.setToolTipText("Show how many times each monster has killed you in its box");
			add(showRow);
		}

		void setTicksShown(boolean shown)
		{
			showRow.setVisible(shown);
			showDeaths.setVisible(deathsShown);
			doLayout();
		}

		@Override
		public void doLayout()
		{
			Dimension d = showRow.getPreferredSize();
			showRow.setBounds(getWidth() - d.width, 36, d.width, d.height);
		}

		void show(String title, long[] numbers, String line)
		{
			this.title = title;
			this.numbers = numbers;
			this.line = line;
			repaint();
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(100, 66);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			int x = 14;
			Font big = getFont().deriveFont(Font.BOLD, 22f);
			Font small = getFont().deriveFont(Font.PLAIN, 16f);
			Font smallBold = getFont().deriveFont(Font.BOLD, 16f);
			g2.setFont(big);
			shadowed(g2, title, x, 8 + g2.getFontMetrics().getAscent(), OsrsStyle.ORANGE);
			int y = 38 + g2.getFontMetrics(small).getAscent();

			if (numbers != null)
			{
				NumberFormat nf = NumberFormat.getIntegerInstance();
				x = part(g2, x, y, "Logged: ", nf.format(numbers[0]) + "/" + nf.format(numbers[1]),
					progressColor(numbers[0], numbers[1]), small, smallBold);
				x = part(g2, x + 22, y, "Kills: ", nf.format(numbers[2]), OsrsStyle.WHITE, small, smallBold);
				x = part(g2, x + 22, y, "Loot: ", MonsterLogPanel.gp(numbers[3]), OsrsStyle.ORANGE, small, smallBold);

				if (deathsShown)
				{
					part(g2, x + 22, y, "Deaths: ", nf.format(numbers[4]), MonsterLogPanel.DEATHS_RED, small, smallBold);
				}
			}
			else if (line != null)
			{
				g2.setFont(small);
				shadowed(g2, line, x, y, OsrsStyle.TEXT);
			}

			// A line under the heading, like the collection log's.
			g2.setColor(OsrsStyle.OUTLINE);
			g2.fillRect(0, getHeight() - 2, getWidth(), 1);
			g2.setColor(OsrsStyle.LIGHT);
			g2.fillRect(0, getHeight() - 1, getWidth(), 1);
			g2.dispose();
		}

		/** "Name: value", the name in plain text and the value in its color. Returns where the next part can start. */
		private int part(Graphics2D g, int x, int y, String name, String value, Color color, Font plain, Font bold)
		{
			g.setFont(plain);
			shadowed(g, name, x, y, OsrsStyle.TEXT);
			x += g.getFontMetrics().stringWidth(name);
			g.setFont(bold);
			shadowed(g, value, x, y, color);
			return x + g.getFontMetrics().stringWidth(value);
		}
	}

	/**
	 * The grid of monster boxes, 4 across, as tall as it needs to be (the scroll pane around it scrolls). A logged
	 * box has a white bold name, its kill count, its wiki picture and a green check; one not logged yet has a grey
	 * name and "0 kills". Right-click a box for the side panel's menu.
	 */
	private final class Grid extends JComponent implements Scrollable
	{
		static final int COLUMNS = 4;
		static final int GAP = 8;
		// A box with one number under the name; each extra number makes it taller by a line.
		static final int TILE_HEIGHT = 76;
		static final int EXTRA_LINE = 19;
		static final int SCROLL_STEP = 38;
		private static final int CHECK_ROOM = 26;
		private static final int MIN_PICTURE_BOX = 190;
		// The narrowest a picture gets when a long name needs the room.
		private static final int MIN_PICTURE = 24;

		private List<Box> boxes = new ArrayList<>();
		private String emptyText = "";
		private boolean deathsTab;
		private boolean lootTab;
		private boolean rankedTab;
		// Pictures cut and shrunk for their box: name -> {the picture they were made from, the box size, the result}.
		// Only the most recently shown are kept, so scrolling past every logged monster doesn't fill RuneLite's memory;
		// one that is dropped is simply cut again.
		private final Map<String, Object[]> fitted = new LinkedHashMap<String, Object[]>(256, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest)
			{
				return size() > 200;
			}
		};

		Grid()
		{
			setFont(new JLabel().getFont());
			addMouseListener(new MouseAdapter()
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
			});
			// Turns on the hover text (the full name, see getToolTipText).
			setToolTipText("");
		}

		@Override
		public String getToolTipText(MouseEvent e)
		{
			int index = boxAt(e.getX(), e.getY());
			return index < 0 ? null : boxes.get(index).row.name;
		}

		void setRankedTab(boolean rankedTab)
		{
			this.rankedTab = rankedTab;
		}

		/** The numbers each box shows under its name: kills, loot, deaths. The ranked tabs show only their own. */
		private boolean[] shows()
		{
			if (rankedTab)
			{
				return new boolean[]{true, false, false};
			}

			return new boolean[]{showKills.isSelected(), showLoot.isSelected(), showDeaths.isSelected() && deathsShown};
		}

		/** How tall the boxes are for the numbers being shown. With all three, a little extra so two-line names get a gap. */
		private int tileHeight()
		{
			boolean[] shows = shows();
			int lines = (shows[0] ? 1 : 0) + (shows[1] ? 1 : 0) + (shows[2] ? 1 : 0);
			return TILE_HEIGHT + EXTRA_LINE * Math.max(0, lines - 1) + (lines == 3 ? 8 : 0);
		}

		void setBoxes(List<Box> boxes, String emptyText)
		{
			this.boxes = boxes;
			this.emptyText = emptyText;
			revalidate();
			repaint();
		}

		void setDeathsTab(boolean deathsTab)
		{
			this.deathsTab = deathsTab;
			repaint();
		}

		void setLootTab(boolean lootTab)
		{
			this.lootTab = lootTab;
			repaint();
		}

		private void menu(MouseEvent e)
		{
			if (!e.isPopupTrigger())
			{
				return;
			}

			int index = boxAt(e.getX(), e.getY());

			if (index >= 0 && boxes.get(index).unknown)
			{
				JPopupMenu popup = new JPopupMenu();
				JMenuItem edit = new JMenuItem("Edit unknown death count...");
				edit.addActionListener(ev -> panel.promptDeathCount(null, MonsterLogWindow.this));
				popup.add(edit);
				OsrsStyle.styleMenu(popup);
				popup.show(this, e.getX(), e.getY());
			}
			else if (index >= 0)
			{
				panel.showRowMenu(this, e.getX(), e.getY(), boxes.get(index).row.name);
			}
		}

		private int boxWidth()
		{
			return Math.max(60, (getWidth() - GAP * (COLUMNS + 1)) / COLUMNS);
		}

		private Rectangle boxRect(int index)
		{
			int w = boxWidth();
			int h = tileHeight();
			int col = index % COLUMNS;
			int row = index / COLUMNS;
			return new Rectangle(GAP + col * (w + GAP), GAP + row * (h + GAP), w, h);
		}

		private int boxAt(int x, int y)
		{
			int w = boxWidth();
			int col = (x - GAP) / (w + GAP);
			int row = (y - GAP) / (tileHeight() + GAP);

			if (x < GAP || y < GAP || col >= COLUMNS)
			{
				return -1;
			}

			int index = row * COLUMNS + col;
			return index < boxes.size() && boxRect(index).contains(x, y) ? index : -1;
		}

		@Override
		public Dimension getPreferredSize()
		{
			int rows = (boxes.size() + COLUMNS - 1) / COLUMNS;
			int h = tileHeight();
			return new Dimension(400, Math.max(h, GAP + rows * (h + GAP)));
		}

		@Override
		public Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction)
		{
			return SCROLL_STEP;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction)
		{
			return Math.max(tileHeight(), visible.height - tileHeight() / 2);
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return false;
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

			if (boxes.isEmpty())
			{
				g2.setFont(getFont().deriveFont(Font.PLAIN, 16f));
				FontMetrics fm = g2.getFontMetrics();
				shadowed(g2, emptyText, (getWidth() - fm.stringWidth(emptyText)) / 2, 40, OsrsStyle.TEXT);
				g2.dispose();
				return;
			}

			Rectangle clip = g2.getClipBounds();

			for (int i = 0; i < boxes.size(); i++)
			{
				Rectangle r = boxRect(i);

				if (clip == null || clip.intersects(r))
				{
					paintBox(g2, boxes.get(i), r);
				}
			}

			g2.dispose();
		}

		private void paintBox(Graphics2D g, Box box, Rectangle r)
		{
			Row row = box.row;
			g.setColor(row.logged ? OsrsStyle.STONE : OsrsStyle.DARK);
			g.fillRect(r.x, r.y, r.width, r.height);
			OsrsStyle.bevel(g, r.x, r.y, r.width, r.height, 1, true);

			int textRight = r.x + r.width - 8;
			int textX = r.x + 10;
			Font nameFont = getFont().deriveFont(Font.BOLD, 16f);
			Font lineFont = getFont().deriveFont(Font.PLAIN, 16f);
			// The place in a ranked list is a little bigger than the number after it.
			Font placeFont = getFont().deriveFont(Font.BOLD, 20f);
			FontMetrics nameMetrics = g.getFontMetrics(nameFont);
			FontMetrics lineMetrics = g.getFontMetrics(lineFont);
			FontMetrics placeMetrics = g.getFontMetrics(placeFont);

			String value;
			Color valueColor;
			NumberFormat nf = NumberFormat.getIntegerInstance();

			if (deathsTab)
			{
				value = nf.format(row.deaths) + (row.deaths == 1 ? " death" : " deaths");
				valueColor = MonsterLogPanel.DEATHS_RED;
			}
			else if (lootTab)
			{
				value = shortGp(row.loot);
				valueColor = LOOT_GOLD;
			}
			else if (row.logged)
			{
				value = nf.format(row.count) + (row.count == 1 ? " kill" : " kills");
				valueColor = OsrsStyle.TEXT;
			}
			else
			{
				value = "0 kills";
				valueColor = OsrsStyle.TEXT_OFF;
			}

			String place = box.rank > 0 ? "#" + box.rank + " " : "";
			// The numbers under the name, top to bottom. The ranked tabs show only their own number.
			List<String> numbers = new ArrayList<>();
			List<Color> numberColors = new ArrayList<>();
			boolean[] shows = shows();

			if (rankedTab)
			{
				numbers.add(value);
				numberColors.add(valueColor);
			}
			else
			{
				if (shows[0])
				{
					numbers.add(value);
					numberColors.add(valueColor);
				}

				if (shows[1])
				{
					numbers.add(shortGp(row.loot));
					numberColors.add(row.loot > 0 ? LOOT_GOLD : OsrsStyle.TEXT_OFF);
				}

				if (shows[2])
				{
					numbers.add(nf.format(row.deaths) + (row.deaths == 1 ? " death" : " deaths"));
					numberColors.add(row.deaths > 0 ? MonsterLogPanel.DEATHS_RED : OsrsStyle.TEXT_OFF);
				}
			}

			int valueWidth = 0;

			for (String number : numbers)
			{
				valueWidth = Math.max(valueWidth, lineMetrics.stringWidth(number));
			}

			valueWidth += placeMetrics.stringWidth(place);

			if (row.logged && !box.unknown)
			{
				// The green check on the right, and the picture just left of it.
				int checkX = r.x + r.width - CHECK_ROOM + 4;
				int checkY = r.y + 10;
				Graphics2D cg = (Graphics2D) g.create();
				cg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				cg.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				cg.setColor(Color.BLACK);
				cg.drawPolyline(new int[]{checkX + 2, checkX + 6, checkX + 15}, new int[]{checkY + 9, checkY + 13, checkY + 3}, 3);
				cg.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				cg.setColor(DONE);
				cg.drawPolyline(new int[]{checkX + 1, checkX + 5, checkX + 14}, new int[]{checkY + 8, checkY + 12, checkY + 2}, 3);
				cg.dispose();

				// The picture gets the room the words don't need: wide monsters can spread out beside a short name.
				int picRight = r.x + r.width - CHECK_ROOM;
				int room = picRight - textX - 8;
				int words = Math.max(valueWidth + 8, Math.min(nameMetrics.stringWidth(row.name), (int) Math.round(r.width * 0.45)));
				int picW = Math.max((int) Math.round(r.width * 0.3), Math.min((int) Math.round(r.width * 0.55), room - words));
				// A long name comes first: the picture gets smaller so the name can finish on two lines.
				picW = Math.max(MIN_PICTURE, Math.min(picW, room - Math.max(nameNeeds(row.name, nameMetrics), valueWidth + 8)));
				int picH = r.height - 10;
				// Boxes too narrow for a picture beside the words (a small window) leave it out.
				BufferedImage picture = r.width < MIN_PICTURE_BOX ? null : picture(row.name, picW, picH);

				if (picture != null)
				{
					int px = picRight - picture.getWidth();
					int py = r.y + (r.height - picture.getHeight()) / 2;
					g.drawImage(picture, px, py, null);
					textRight = px - 6;
				}
				else
				{
					textRight = picRight - 6;
				}
			}

			g.setFont(nameFont);
			int width = Math.max(20, textRight - textX);
			List<String> lines = wrapName(row.name, nameMetrics, width);
			int lineHeight = nameMetrics.getHeight() - 2;
			int y = r.y + 6 + nameMetrics.getAscent();
			Color nameColor = row.logged ? OsrsStyle.WHITE : OsrsStyle.TEXT_OFF;

			for (String line : lines)
			{
				shadowed(g, line, textX, y, nameColor);
				y += lineHeight;
			}

			// The numbers sit at the bottom of the box, the last one on the bottom line.
			int numberHeight = lineMetrics.getHeight() - 1;
			int baseline = r.y + r.height - 9 - numberHeight * (numbers.size() - 1);

			for (int i = 0; i < numbers.size(); i++)
			{
				int valueX = textX;

				if (i == 0 && !place.isEmpty())
				{
					// Its place in the ranked list, before the number.
					g.setFont(placeFont);
					shadowed(g, place, valueX, baseline, OsrsStyle.ORANGE);
					valueX += placeMetrics.stringWidth(place) + 4;
				}

				g.setFont(lineFont);
				shadowed(g, fit(numbers.get(i), lineMetrics, Math.max(10, textX + width - valueX)), valueX, baseline, numberColors.get(i));
				baseline += numberHeight;
			}
		}

		/** The least width a name needs to fit on one line or two, split between words. */
		private int nameNeeds(String name, FontMetrics fm)
		{
			String[] words = name.split(" ");
			int best = fm.stringWidth(name);

			for (int k = 1; k < words.length; k++)
			{
				String first = String.join(" ", java.util.Arrays.copyOfRange(words, 0, k));
				String rest = String.join(" ", java.util.Arrays.copyOfRange(words, k, words.length));
				best = Math.min(best, Math.max(fm.stringWidth(first), fm.stringWidth(rest)));
			}

			return best;
		}

		/** The monster's picture cut and shrunk for its box, or null while it loads or when there is none. */
		private BufferedImage picture(String name, int w, int h)
		{
			BufferedImage source = panel.monsterPicture(name, this::repaint);

			if (source == null)
			{
				return null;
			}

			Object[] cached = fitted.get(name);

			if (cached != null && cached[0] == source && (int) cached[1] == w * 10000 + h)
			{
				return (BufferedImage) cached[2];
			}

			BufferedImage result = fitPicture(source, w, h);
			fitted.put(name, new Object[]{source, w * 10000 + h, result});
			return result;
		}
	}

	/** Splits a name into at most two lines that fit the width; the second ends in "..." if it is still too long. */
	static List<String> wrapName(String name, FontMetrics fm, int width)
	{
		List<String> lines = new ArrayList<>();

		if (fm.stringWidth(name) <= width)
		{
			lines.add(name);
			return lines;
		}

		String[] words = name.split(" ");
		StringBuilder first = new StringBuilder();
		int i = 0;

		while (i < words.length)
		{
			String next = first.length() == 0 ? words[i] : first + " " + words[i];

			if (fm.stringWidth(next) > width && first.length() > 0)
			{
				break;
			}

			first.setLength(0);
			first.append(next);
			i++;
		}

		lines.add(fit(first.toString(), fm, width));
		StringBuilder rest = new StringBuilder();

		for (; i < words.length; i++)
		{
			rest.append(rest.length() == 0 ? "" : " ").append(words[i]);
		}

		if (rest.length() > 0)
		{
			lines.add(fit(rest.toString(), fm, width));
		}

		return lines;
	}

	/** A loot value written short, like the game's: 4.8M gp, 912K gp. */
	static String shortGp(long value)
	{
		if (value >= 1_000_000_000L)
		{
			return String.format("%.1fB gp", value / 1_000_000_000.0);
		}

		if (value >= 1_000_000L)
		{
			return String.format("%.1fM gp", value / 1_000_000.0);
		}

		if (value >= 10_000L)
		{
			return (value / 1000) + "K gp";
		}

		return MonsterLogPanel.gp(value);
	}

	/** Shortens text with "..." when it doesn't fit. */
	private static String fit(String text, FontMetrics fm, int width)
	{
		if (fm.stringWidth(text) <= width)
		{
			return text;
		}

		String dots = "...";

		for (int end = text.length() - 1; end > 0; end--)
		{
			String shorter = text.substring(0, end).trim() + dots;

			if (fm.stringWidth(shorter) <= width)
			{
				return shorter;
			}
		}

		return dots;
	}

	// A picture is never taller than this many times its width: a taller monster is cut off lower down, so it isn't
	// shrunk to a thin sliver. Most monsters show whole; very tall ones show from the head down to about the knees.
	private static final double TALLEST = 2.5;

	/**
	 * Fits a monster picture inside a w by h space, showing as much of the monster as fits well. Thin bits at the
	 * very top, such as a staff tip, are skipped so it starts at the head, unless the monster is wider than it is tall:
	 * then they are more likely a fin or a wing, and it shows whole. A monster much taller than it is wide is cut off
	 * from the bottom up, only as far as needed.
	 */
	static BufferedImage fitPicture(BufferedImage src, int w, int h)
	{
		int sw = src.getWidth();
		int sh = src.getHeight();
		int[] rowWidth = new int[sh];
		int[] rowLeft = new int[sh];
		int[] rowRight = new int[sh];
		int top = -1;
		int bottom = -1;
		int widest = 0;
		int leftmost = sw;
		int rightmost = -1;

		for (int y = 0; y < sh; y++)
		{
			rowLeft[y] = sw;
			rowRight[y] = -1;

			for (int x = 0; x < sw; x++)
			{
				if ((src.getRGB(x, y) >>> 24) > 24)
				{
					rowWidth[y]++;
					rowLeft[y] = Math.min(rowLeft[y], x);
					rowRight[y] = Math.max(rowRight[y], x);
					top = top < 0 ? y : top;
					bottom = y;
				}
			}

			widest = Math.max(widest, rowWidth[y]);
			leftmost = Math.min(leftmost, rowLeft[y]);
			rightmost = Math.max(rightmost, rowRight[y]);
		}

		if (bottom < 0)
		{
			return null;
		}

		// Skip thin bits at the very top: the picture starts where a row is at least a fifth as wide as the widest.
		int start = top;
		boolean wide = rightmost - leftmost > bottom - top;

		while (!wide && start < bottom && rowWidth[start] < Math.max(3, widest / 5))
		{
			start++;
		}

		// Go down from the head as far as the picture can go without getting too tall for its width.
		int left = sw;
		int right = -1;
		int end = start;
		int cutLeft = sw;
		int cutRight = -1;

		for (int y = start; y <= bottom; y++)
		{
			left = Math.min(left, rowLeft[y]);
			right = Math.max(right, rowRight[y]);

			if (right >= left && y - start + 1 <= TALLEST * (right - left + 1))
			{
				end = y;
				cutLeft = left;
				cutRight = right;
			}
		}

		if (cutRight < 0)
		{
			return null;
		}

		int cw = cutRight - cutLeft + 1;
		int ch = end - start + 1;
		double scale = Math.min(2.0, Math.min((double) w / cw, (double) h / ch));
		int outW = Math.max(1, (int) Math.round(cw * scale));
		int outH = Math.max(1, (int) Math.round(ch * scale));

		// Shrink in halves first so small pictures stay smooth.
		BufferedImage current = src.getSubimage(cutLeft, start, cw, ch);
		int curW = cw;
		int curH = ch;

		while (curW / 2 >= outW && curH / 2 >= outH)
		{
			curW /= 2;
			curH /= 2;
			current = scaled(current, curW, curH);
		}

		return scaled(current, outW, outH);
	}

	private static BufferedImage scaled(BufferedImage src, int w, int h)
	{
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	/** A tab across the top: stone, brighter when picked, with orange words. */
	private final class TabButton extends JComponent
	{
		final Tab tab;

		TabButton(Tab tab)
		{
			this.tab = tab;
			setFont(new JLabel().getFont().deriveFont(Font.BOLD, 16f));
			setToolTipText(tab.tip);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			addMouseListener(new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					if (javax.swing.SwingUtilities.isLeftMouseButton(e))
					{
						tabPicked(TabButton.this.tab);
					}
				}
			});
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(getFontMetrics(getFont()).stringWidth(tab.label) + 28, 32);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			boolean picked = MonsterLogWindow.this.tab == tab;
			g2.setColor(picked ? OsrsStyle.BUTTON_HOVER : OsrsStyle.BUTTON_OFF);
			g2.fillRect(0, 0, getWidth(), getHeight());
			OsrsStyle.bevel(g2, 0, 0, getWidth(), getHeight(), 2, false);
			g2.setFont(getFont());
			FontMetrics fm = g2.getFontMetrics();
			int x = (getWidth() - fm.stringWidth(tab.label)) / 2;
			int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
			shadowed(g2, tab.label, x, y, picked ? OsrsStyle.WHITE : OsrsStyle.ORANGE);
			g2.dispose();
		}
	}

	/** The Skip book opening box: a sunken square, with a green tick when it is on. */
	static final class TickIcon implements javax.swing.Icon
	{
		private final boolean ticked;

		TickIcon(boolean ticked)
		{
			this.ticked = ticked;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setColor(OsrsStyle.WELL);
			g2.fillRect(x, y, 18, 18);
			OsrsStyle.bevel(g2, x, y, 18, 18, 1, true);

			if (ticked)
			{
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g2.setColor(DONE);
				g2.drawPolyline(new int[]{x + 4, x + 8, x + 14}, new int[]{y + 9, y + 13, y + 5}, 3);
			}

			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 18;
		}

		@Override
		public int getIconHeight()
		{
			return 18;
		}
	}

	/** The X in the top right corner that closes the window, like the game's. */
	static final class CloseButton extends JButton
	{
		CloseButton()
		{
			setToolTipText("Close");
			setContentAreaFilled(false);
			setBorderPainted(false);
			setFocusPainted(false);
			setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(30, 30);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int s = Math.min(getWidth(), getHeight());
			int x = (getWidth() - s) / 2;
			int y = (getHeight() - s) / 2;
			boolean over = getModel().isRollover();
			g2.setColor(over ? OsrsStyle.BUTTON_HOVER : OsrsStyle.BUTTON);
			g2.fillRect(x, y, s, s);
			OsrsStyle.bevel(g2, x, y, s, s, 2, getModel().isPressed());
			int pad = 9;
			g2.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g2.setColor(Color.BLACK);
			g2.drawLine(x + pad + 1, y + pad + 1, x + s - pad + 1, y + s - pad + 1);
			g2.drawLine(x + s - pad + 1, y + pad + 1, x + pad + 1, y + s - pad + 1);
			g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g2.setColor(over ? OsrsStyle.YELLOW : OsrsStyle.ORANGE);
			g2.drawLine(x + pad, y + pad, x + s - pad, y + s - pad);
			g2.drawLine(x + s - pad, y + pad, x + pad, y + s - pad);
			g2.dispose();
		}
	}

	/** A letter on the left: "Monsters: A" and its done/total, white for none, yellow for some, green for all. */
	static final class LetterRenderer extends JPanel implements ListCellRenderer<Letter>
	{
		private final JLabel keyLabel = new JLabel();
		private final JLabel countLabel = new JLabel();

		LetterRenderer()
		{
			super(new BorderLayout());
			setOpaque(true);
			setBorder(BorderFactory.createCompoundBorder(
				BorderFactory.createMatteBorder(0, 0, 1, 0, OsrsStyle.OUTLINE),
				BorderFactory.createEmptyBorder(2, 12, 2, 12)));
			keyLabel.setFont(keyLabel.getFont().deriveFont(Font.PLAIN, 16f));
			countLabel.setFont(countLabel.getFont().deriveFont(Font.PLAIN, 16f));
			add(keyLabel, BorderLayout.WEST);
			add(countLabel, BorderLayout.EAST);
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Letter> list, Letter letter, int index,
			boolean selected, boolean focus)
		{
			setBackground(selected ? OsrsStyle.BUTTON_HOVER : OsrsStyle.WELL);
			Color color = letter.dim ? OsrsStyle.TEXT_OFF : progressColor(letter.done, letter.total);
			keyLabel.setText(letter.label);
			keyLabel.setForeground(color);
			countLabel.setText(letter.total == 0 ? "" : letter.done + "/" + letter.total);
			countLabel.setForeground(color);
			return this;
		}
	}
}
