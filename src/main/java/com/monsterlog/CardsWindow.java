package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Death's Card Collection, in the same frame as Death's Monster Log: the title at the top with a Quick Guide and Tips
 * button and an X, tabs under it (All, Collected, Not collected, Graded, then one per card tier with its combat levels)
 * with a search box, the letters down
 * the left, and in the middle the card binder showing the picked letter's cards. Cards you don't have yet sit in
 * their slots greyed out. Back and Next turn the pages. Along the bottom: the overall bar, points, graded cards, the
 * Skip book opening box and Grade a card. Every time it opens, the binder's cover swings open first.
 */
final class CardsWindow extends JDialog
{
	private static final Color GOLD = new Color(226, 180, 60);
	private static final String[] TIER_COLORS = {"#c8925a", "#b07ee0", "#ee6a6a", "#f0c040", "#7fd8ff"};

	/** The tabs across the top, in order: four that pick by what you have, then one per card tier. */
	private enum Tab
	{
		ALL("All", -1, "Every card, collected or not"),
		COLLECTED("Collected", -1, "Only the cards you have"),
		NOT_YET("Not collected", -1, "Only the cards you don't have yet"),
		GRADED("Graded", -1, "Only your graded cards"),
		BRONZE("Bronze", 0, "0-49"),
		AMETHYST("Amethyst", 1, "50-99"),
		RUBY("Ruby", 2, "100-199"),
		GOLD("Gold", 3, "200-350"),
		RAINBOW("Rainbow", 4, "351+");

		final String label;
		// The card tier (as CardTile.tier numbers them) for a tier tab, -1 for the others.
		final int tier;
		// The hover text, or for a tier tab its combat levels.
		final String tip;

		Tab(String label, int tier, String tip)
		{
			this.label = label;
			this.tier = tier;
			this.tip = tip;
		}

		/** What the tab says: its name, and for a tier tab its combat levels too, like "Bronze 0-49". */
		String text()
		{
			return tier >= 0 ? label + " " + tip : label;
		}
	}

	private static final String[] SORTS = {
		"Name (A to Z)", "Name (Z to A)", "Combat level (high to low)", "Combat level (low to high)",
		"Kills (most first)", "Hitpoints (high to low)", "Max hit (high to low)", "Graded cards first"
	};

	private final MonsterLogPlugin plugin;

	private final DefaultListModel<MonsterLogWindow.Letter> letterModel = new DefaultListModel<>();
	private final JList<MonsterLogWindow.Letter> letters = new JList<>(letterModel);
	private final List<TabButton> tabButtons = new ArrayList<>();
	private Tab tab = Tab.ALL;

	private final JComboBox<String> sortBox = new JComboBox<>(SORTS);
	private final Heading heading = new Heading();
	private final CardBookPanel book;
	private final JButton prevButton = new JButton("\u2039 Back");
	private final JButton nextButton = new JButton("Next \u203A");
	private final JLabel pageLabel = new JLabel("", SwingConstants.CENTER);

	// Shown while choosing a card to grade, under the heading.
	private final JPanel gradeBar = new JPanel(new BorderLayout(8, 0));
	private final JLabel gradeText = new JLabel();
	private final JButton confirmButton = new JButton("Grade it");
	private final JButton cancelButton = new JButton("Cancel");

	private final MonsterLogPanel.ProgressBar totalBar = new MonsterLogPanel.ProgressBar(true);
	private final JLabel pointsValue = new JLabel();
	private final JLabel gradedValue = new JLabel();
	private final JLabel pointsCaption = new JLabel("Points");
	private final JLabel gradedCaption = new JLabel("Graded");
	private final JPanel pointsBox = MonsterLogWindow.countBox(pointsCaption, pointsValue, 120);
	private final JPanel gradedBox = MonsterLogWindow.countBox(gradedCaption, gradedValue, 120);
	private final JCheckBox skipBox = new JCheckBox("Skip book opening");
	private final JButton gradeButton = new JButton("Grade a card");
	private final BookIntro intro = new BookIntro(CardBookPanel::paintShutBinder, CardBookPanel::paintOpenBinder);

	// The tabs' padding and text size and the search box's width, made smaller by fitTabs() on a narrow window.
	private int tabPad = 28;
	private float tabFontSize = 16f;
	private final JPanel controls = new JPanel(new BorderLayout(10, 0));
	private final JPanel bottom = new JPanel(new BorderLayout(0, 0));
	private final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));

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

	// Every card by letter (A to Z, then #). The last place, groups.size(), means All.
	private final List<List<String>> groups = new ArrayList<>();
	private int selectedGroup = -1;
	private boolean updating = false;
	// What the binder showed last time, so it only goes back to the first page when something else is shown.
	private String shownKey = "";
	private int refreshes = 0;

	// True while the player is choosing a card to grade, and the card picked so far.
	private boolean grading = false;
	private String selected = null;

	CardsWindow(Window owner, MonsterLogPlugin plugin)
	{
		super(owner, "Death's Card Collection", ModalityType.MODELESS);
		this.plugin = plugin;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		for (int i = 0; i < MonsterLogPanel.GROUP_KEYS.size(); i++)
		{
			groups.add(new ArrayList<>());
		}

		book = new CardBookPanel(plugin, new CardBookPanel.Listener()
		{
			@Override
			public void cardClicked(String name, boolean owned)
			{
				if (grading)
				{
					pick(name, owned);
				}
				else if (owned)
				{
					showBig(name);
				}
				else
				{
					showPreview(name);
				}
			}

			@Override
			public void pageChanged()
			{
				refreshNav();
			}
		});

		JPanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 10));
		content.setBorder(BorderFactory.createEmptyBorder(10, 16, 14, 16));

		// The title in the middle, the Quick Guide and Tips button on the left and the X on the right.
		JLabel title = new JLabel("Death's Card Collection", SwingConstants.CENTER);
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 28f));
		MonsterLogWindow.CloseButton close = new MonsterLogWindow.CloseButton();
		close.addActionListener(e -> dispose());
		JButton help = new JButton("Quick Guide and Tips");
		help.setFont(help.getFont().deriveFont(Font.PLAIN, 16f));
		help.setToolTipText("How the card collection works");
		help.addActionListener(e -> OsrsStyle.info(this, "Quick Guide and Tips", new JLabel(rulesText())));
		JPanel helpHolder = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		helpHolder.setOpaque(false);
		helpHolder.add(help);
		OsrsStyle.styleButtons(helpHolder, null, 4, 16);
		// The X sits in a space as wide as the button on the left, so the title stays in the middle.
		JPanel closeHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0))
		{
			@Override
			public Dimension getPreferredSize()
			{
				return new Dimension(helpHolder.getPreferredSize().width, close.getPreferredSize().height);
			}
		};
		closeHolder.setOpaque(false);
		closeHolder.add(close);
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setOpaque(false);
		titleRow.add(helpHolder, BorderLayout.WEST);
		titleRow.add(title, BorderLayout.CENTER);
		titleRow.add(closeHolder, BorderLayout.EAST);

		// The tabs in two groups, with the search box on the right.
		JPanel tabRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		tabRow.setOpaque(false);

		for (Tab t : Tab.values())
		{
			if (t == Tab.BRONZE)
			{
				tabRow.add(javax.swing.Box.createHorizontalStrut(12));
			}

			TabButton button = new TabButton(t);
			tabButtons.add(button);
			tabRow.add(button);
		}

		filterField.setToolTipText("Find a card by name");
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

		controls.setOpaque(false);
		controls.addComponentListener(new java.awt.event.ComponentAdapter()
		{
			@Override
			public void componentResized(java.awt.event.ComponentEvent e)
			{
				fitTabs();
			}
		});
		controls.add(tabRow, BorderLayout.CENTER);
		controls.add(filterField, BorderLayout.EAST);

		JPanel top = new JPanel(new BorderLayout(0, 8));
		top.setOpaque(false);
		top.add(titleRow, BorderLayout.NORTH);
		top.add(controls, BorderLayout.SOUTH);
		content.add(top, BorderLayout.NORTH);

		// Letters down the left.
		letters.setCellRenderer(new MonsterLogWindow.LetterRenderer());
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
		// Clicking the letter that is already picked still goes back to it from a search.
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

		// The grading bar under the heading.
		gradeBar.setBackground(new Color(60, 50, 30));
		gradeBar.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 8));
		gradeText.setForeground(Color.WHITE);
		gradeText.setFont(gradeText.getFont().deriveFont(Font.PLAIN, 16f));
		JPanel gradeButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
		gradeButtons.setOpaque(false);
		gradeButtons.add(confirmButton);
		gradeButtons.add(cancelButton);
		gradeBar.add(gradeText, BorderLayout.CENTER);
		gradeBar.add(gradeButtons, BorderLayout.EAST);
		gradeBar.setVisible(false);

		JPanel pageTop = new JPanel(new BorderLayout());
		pageTop.setOpaque(false);
		pageTop.add(heading, BorderLayout.NORTH);
		pageTop.add(gradeBar, BorderLayout.SOUTH);

		// Under the binder: Back, the page numbers and Next.
		pageLabel.setForeground(OsrsStyle.WHITE);
		pageLabel.setFont(pageLabel.getFont().deriveFont(Font.BOLD, 16f));
		pageLabel.setPreferredSize(new Dimension(190, 30));
		JPanel nav = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
		nav.setOpaque(false);
		nav.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
		nav.add(prevButton);
		nav.add(pageLabel);
		nav.add(nextButton);

		book.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		JPanel page = new JPanel(new BorderLayout());
		page.setBackground(OsrsStyle.WELL);
		page.setBorder(OsrsStyle.sunken());
		page.add(pageTop, BorderLayout.NORTH);
		page.add(book, BorderLayout.CENTER);
		page.add(nav, BorderLayout.SOUTH);

		JPanel middle = new JPanel(new BorderLayout(12, 0));
		middle.setOpaque(false);
		middle.add(letterScroll, BorderLayout.WEST);
		middle.add(page, BorderLayout.CENTER);
		content.add(middle, BorderLayout.CENTER);

		// Along the bottom: the overall bar, points and graded, then Skip book opening and Grade a card.
		Font captionFont = pointsCaption.getFont().deriveFont(Font.PLAIN, 16f);
		Font valueFont = pointsValue.getFont().deriveFont(Font.BOLD, 16f);
		pointsCaption.setFont(captionFont);
		gradedCaption.setFont(captionFont);
		pointsCaption.setForeground(OsrsStyle.TEXT);
		gradedCaption.setForeground(OsrsStyle.TEXT);
		pointsValue.setFont(valueFont);
		gradedValue.setFont(valueFont);
		pointsValue.setForeground(OsrsStyle.YELLOW);
		gradedValue.setForeground(GOLD);

		JPanel barBox = new JPanel(new BorderLayout())
		{
			@Override
			public Dimension getPreferredSize()
			{
				// Narrower on a small window, so the boxes and buttons beside it still fit.
				int others = buttons.getPreferredSize().width + pointsBox.getPreferredSize().width
					+ gradedBox.getPreferredSize().width + 40;
				int room = bottom.getWidth() <= 0 ? MonsterLogWindow.BAR_WIDTH : bottom.getWidth() - others;
				return new Dimension(Math.max(220, Math.min(MonsterLogWindow.BAR_WIDTH, room)), MonsterLogWindow.BOX_HEIGHT);
			}
		};
		barBox.setOpaque(false);
		totalBar.setFaded(true);
		barBox.add(totalBar, BorderLayout.CENTER);

		JPanel counts = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
		counts.setOpaque(false);
		counts.add(barBox);
		counts.add(pointsBox);
		counts.add(gradedBox);

		skipBox.setOpaque(false);
		skipBox.setFocusPainted(false);
		skipBox.setForeground(OsrsStyle.TEXT);
		skipBox.setFont(skipBox.getFont().deriveFont(Font.PLAIN, 16f));
		skipBox.setIcon(new MonsterLogWindow.TickIcon(false));
		skipBox.setSelectedIcon(new MonsterLogWindow.TickIcon(true));
		skipBox.setIconTextGap(8);
		skipBox.setToolTipText("Open straight to the cards, without the binder opening");
		skipBox.setSelected(plugin.skipCardOpening());
		skipBox.addActionListener(e -> plugin.setSkipCardOpening(skipBox.isSelected()));

		gradeButton.setFont(gradeButton.getFont().deriveFont(Font.PLAIN, 16f));
		buttons.setOpaque(false);
		buttons.add(skipBox);
		buttons.add(gradeButton);

		bottom.setOpaque(false);
		bottom.addComponentListener(new java.awt.event.ComponentAdapter()
		{
			@Override
			public void componentResized(java.awt.event.ComponentEvent e)
			{
				bottom.revalidate();
			}
		});
		bottom.add(counts, BorderLayout.WEST);
		bottom.add(buttons, BorderLayout.EAST);
		content.add(bottom, BorderLayout.SOUTH);

		for (JButton b : new JButton[]{prevButton, nextButton, confirmButton, cancelButton})
		{
			b.setFont(b.getFont().deriveFont(Font.PLAIN, 16f));
		}

		OsrsStyle.styleButtons(nav, null, 4, 16);
		OsrsStyle.styleButtons(gradeButtons, null, 4, 16);
		OsrsStyle.styleButtons(buttons, null, 4, 16);
		OsrsStyle.styleCombo(sortBox);
		setContentPane(content);
		setGlassPane(intro);

		sortBox.addActionListener(e ->
		{
			refreshes = 0;
			refresh();
		});
		prevButton.addActionListener(e -> book.previous());
		nextButton.addActionListener(e -> book.next());
		bindKey("LEFT", book::previous);
		bindKey("RIGHT", book::next);
		gradeButton.addActionListener(e -> startGrading());
		confirmButton.addActionListener(e -> confirmGrading());
		cancelButton.addActionListener(e -> stopGrading());

		int screenHeight = java.awt.Toolkit.getDefaultToolkit().getScreenSize().height;
		int screenWidth = java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
		setSize(Math.min(1250, screenWidth - 40), Math.min(920, screenHeight - 60));
		setMinimumSize(new Dimension(Math.min(1000, screenWidth - 40), Math.min(560, screenHeight - 60)));

		update();
	}

	/**
	 * Makes the tabs and the search box smaller, step by step, until they fit on their row. Full size when they fit.
	 * Each step: padding around the tab names, search box width, text size.
	 */
	private void fitTabs()
	{
		int room = controls.getWidth() - 10;

		if (room <= 0)
		{
			return;
		}

		int[][] steps = {{28, 240, 16}, {18, 240, 16}, {18, 180, 16}, {14, 160, 15}, {10, 150, 14}, {8, 140, 13}, {6, 120, 12}};
		int[] chosen = steps[steps.length - 1];

		for (int[] step : steps)
		{
			if (tabsWidth(step[0], step[2]) + step[1] <= room)
			{
				chosen = step;
				break;
			}
		}

		if (tabPad == chosen[0] && tabFontSize == chosen[2] && filterField.getPreferredSize().width == chosen[1])
		{
			return;
		}

		tabPad = chosen[0];
		tabFontSize = chosen[2];
		filterField.setPreferredSize(new Dimension(chosen[1], 32));

		for (TabButton button : tabButtons)
		{
			button.setFont(button.getFont().deriveFont(tabFontSize));
		}

		controls.revalidate();
		controls.repaint();
	}

	/** How wide the row of tabs is with this padding and text size, gaps and the space between the groups included. */
	private int tabsWidth(int pad, float size)
	{
		FontMetrics fm = getFontMetrics(new JLabel().getFont().deriveFont(Font.BOLD, size));
		int width = 4 + 12 + 4;

		for (TabButton button : tabButtons)
		{
			width += fm.stringWidth(button.tab.text()) + pad + 4;
		}

		return width;
	}

	/** The rules, shown by the Quick Guide and Tips button at the top left. */
	private static String rulesText()
	{
		List<String> levels = new ArrayList<>();

		for (Tab t : Tab.values())
		{
			if (t.tier >= 0)
			{
				levels.add(inTierColor(t.tier, t.label + " " + t.tip));
			}
		}

		return "<html>Every new monster/NPC you green log gives you its card and 1 point.<br>"
			+ "Pay " + CardBook.POINTS_PER_GRADE + " points to have any card graded. It comes back as a "
			+ "<font color='#f0c040'>Gem Mint 10</font> in a protective case.<br>"
			+ "Card tiers by combat level: " + String.join(", ", levels) + ".<br>"
			+ "Click a card to examine it. Greyed out cards are ones you haven't collected yet.</html>";
	}

	private static String inTierColor(int tier, String text)
	{
		return "<font color='" + TIER_COLORS[tier] + "'>" + text + "</font>";
	}

	/** Re-reads points and cards from the plugin. */
	void update()
	{
		refresh();
	}

	/**
	 * Every time the window is opened it starts on All, on the first page, and the binder's cover swings open first
	 * unless Skip book opening is ticked.
	 */
	@Override
	public void setVisible(boolean visible)
	{
		boolean opening = visible && !isVisible();

		if (opening)
		{
			refreshes = 0;
			grading = false;
			selected = null;
			gradeBar.setVisible(false);
			selectedGroup = groups.size();
			refresh();
			book.showFirstPage();
			letters.ensureIndexIsVisible(0);
			skipBox.setSelected(plugin.skipCardOpening());
		}

		if (!visible)
		{
			intro.finish();
		}

		super.setVisible(visible);

		if (opening && !skipBox.isSelected())
		{
			intro.play();
		}
	}

	/** A letter was clicked: show it. A search is cleared. */
	private void letterPicked(int group)
	{
		selectedGroup = group;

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

	private String searchText()
	{
		return filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase();
	}

	/** The letter as shown in the window: A to Z, and # for names that don't start with a letter. */
	private static String letterLabel(int group)
	{
		return group == MonsterLogPanel.GROUP_KEYS.size() - 1 ? "#" : MonsterLogPanel.GROUP_KEYS.get(group);
	}

	/** Whether a card belongs on a tab. */
	private boolean passes(String name, Tab t, Set<String> owned)
	{
		switch (t)
		{
			case ALL:
				return true;
			case COLLECTED:
				return owned.contains(name);
			case NOT_YET:
				return !owned.contains(name);
			case GRADED:
				return plugin.cardGrade(name) != null;
			default:
				return CardTile.tier(plugin.cardStat(name, 0)) == t.tier;
		}
	}

	/** Whether a card counts toward the heading's and letters' numbers: all cards, or only the tier's on a tier tab. */
	private boolean counted(String name, Tab t)
	{
		return t.tier < 0 || CardTile.tier(plugin.cardStat(name, 0)) == t.tier;
	}

	private void refresh()
	{
		int n = groups.size();
		Set<String> owned = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		owned.addAll(plugin.cardNames());
		boolean loggedIn = !owned.isEmpty();
		List<String> all = loggedIn ? plugin.cardAllNames() : new ArrayList<>();

		for (List<String> group : groups)
		{
			group.clear();
		}

		for (String name : all)
		{
			groups.get(MonsterLogPanel.groupIndex(name)).add(name);
		}

		int cost = CardBook.POINTS_PER_GRADE;
		int points = plugin.cardPoints();
		int graded = plugin.cardsGraded();
		int ungraded = owned.size() - graded;
		boolean canGrade = plugin.canGradeCard();

		// The points or the picked card are gone, for example after logging out or switching accounts.
		if (grading && (!canGrade || (selected != null && !owned.contains(selected))))
		{
			grading = false;
			selected = null;
			gradeBar.setVisible(false);
		}

		// Along the bottom.
		NumberFormat nf = NumberFormat.getIntegerInstance();
		int total = Math.max(all.size(), owned.size());
		if (loggedIn)
		{
			totalBar.setText(MonsterLogPanel.ProgressBar.percent(owned.size(), total), nf.format(owned.size()) + " / " + nf.format(total) + " cards");
		}
		else
		{
			totalBar.setText("Log in to see your cards");
		}

		totalBar.setFraction(total == 0 ? 0 : (double) owned.size() / total);
		pointsValue.setText(nf.format(points));
		gradedValue.setText(nf.format(graded));
		pointsBox.setVisible(loggedIn);
		gradedBox.setVisible(loggedIn);

		String note;

		if (!loggedIn)
		{
			note = "Log in to see your cards";
		}
		else if (ungraded == 0)
		{
			note = "Every card you have is graded";
		}
		else if (canGrade)
		{
			int enoughFor = Math.min(points / cost, ungraded);
			note = "Enough to grade " + enoughFor + (enoughFor == 1 ? " card" : " cards");
		}
		else
		{
			int needed = cost - points;
			note = needed + (needed == 1 ? " more point" : " more points") + " to grade a card";
		}

		pointsBox.setToolTipText(note);
		pointsCaption.setToolTipText(note);
		pointsValue.setToolTipText(note);
		gradeButton.setEnabled(canGrade && !grading);
		gradeButton.setToolTipText(canGrade ? "Pay " + cost + " points to turn a card into a Gem Mint 10 in a protective case."
			: points < cost ? "You need " + cost + " points to grade a card." : "Every card you have is graded.");

		// The tier tabs' hover text: the combat levels and how many of that tier you have.
		int[] tierOwned = new int[5];
		int[] tierTotal = new int[5];
		boolean missingStats = false;

		for (String name : all)
		{
			int tier = CardTile.tier(plugin.cardStat(name, 0));
			tierTotal[tier]++;

			if (owned.contains(name))
			{
				tierOwned[tier]++;
				missingStats |= !plugin.cardStatsKnown(name);
			}
		}

		for (TabButton button : tabButtons)
		{
			Tab t = button.tab;
			button.setToolTipText(t.tier < 0 ? t.tip : "<html>" + inTierColor(t.tier, t.label) + ": combat level " + t.tip
				+ (loggedIn ? "<br>You have " + nf.format(tierOwned[t.tier]) + " of " + nf.format(tierTotal[t.tier]) : "") + "</html>");
			button.repaint();
		}

		String text = searchText();

		// The letters: their counts are always for all cards (or the tier's); a letter is dim when the tab has nothing in it.
		updating = true;
		letterModel.clear();
		int[] allCounts = new int[3];
		List<int[]> letterCounts = new ArrayList<>();

		for (int i = 0; i < n; i++)
		{
			int[] c = new int[3];

			for (String name : groups.get(i))
			{
				if (counted(name, tab))
				{
					c[0] += owned.contains(name) ? 1 : 0;
					c[1]++;
				}

				c[2] += passes(name, tab, owned) ? 1 : 0;
			}

			letterCounts.add(c);

			for (int k = 0; k < 3; k++)
			{
				allCounts[k] += c[k];
			}
		}

		letterModel.addElement(new MonsterLogWindow.Letter("Cards: All", allCounts[0], allCounts[1], allCounts[1] == 0 || allCounts[2] == 0));

		for (int i = 0; i < n; i++)
		{
			int[] c = letterCounts.get(i);
			letterModel.addElement(new MonsterLogWindow.Letter("Cards: " + letterLabel(i), c[0], c[1], c[1] == 0 || c[2] == 0));
		}

		if (selectedGroup < 0 || selectedGroup > n)
		{
			selectedGroup = n;
		}

		if (text.isEmpty())
		{
			letters.setSelectedIndex(listIndexOf(selectedGroup));
			letters.ensureIndexIsVisible(listIndexOf(selectedGroup));
		}
		else
		{
			letters.clearSelection();
		}

		updating = false;

		// What goes in the binder, and the heading over it.
		List<String> shown = new ArrayList<>();
		String emptyText;
		String tierName = tab.tier >= 0 ? tab.label + " cards: " : "Cards: ";

		if (!loggedIn)
		{
			heading.show("Log in", null, "Log in to see your cards");
			emptyText = "Log in to see your cards";
		}
		else if (!text.isEmpty())
		{
			for (String name : all)
			{
				if (passes(name, tab, owned) && name.toLowerCase().contains(text))
				{
					shown.add(name);
				}
			}

			heading.show("Search: " + filterField.getText().trim(), null,
				shown.size() + " found" + (tab == Tab.ALL ? "" : " in " + tab.label));
			emptyText = "Nothing found";
		}
		else
		{
			// One letter, or every letter when All is picked.
			List<String> group = new ArrayList<>();

			if (selectedGroup == n)
			{
				group.addAll(all);
			}
			else
			{
				group = groups.get(selectedGroup);
			}

			int letterOwned = 0;
			int letterTotal = 0;
			int letterGraded = 0;

			for (String name : group)
			{
				if (passes(name, tab, owned))
				{
					shown.add(name);
				}

				if (counted(name, tab))
				{
					letterTotal++;
					letterOwned += owned.contains(name) ? 1 : 0;
					letterGraded += plugin.cardGrade(name) != null ? 1 : 0;
				}
			}

			heading.show(tierName + (selectedGroup == n ? "All" : letterLabel(selectedGroup)),
				new int[]{letterOwned, letterTotal, letterGraded}, null);
			emptyText = tab == Tab.GRADED ? "No graded cards here yet" : tab == Tab.COLLECTED ? "No cards here yet"
				: tab == Tab.NOT_YET ? "You have every card here" : "No cards here";
		}

		List<String> ordered = sorted(shown);
		book.setCards(ordered, owned, emptyText);
		book.setSelected(selected);

		String key = tab + "|" + selectedGroup + "|" + text + "|" + sortBox.getSelectedIndex();

		if (!key.equals(shownKey))
		{
			shownKey = key;
			book.showFirstPage();
		}

		// A brand new monster's numbers arrive a moment after its picture, so look again shortly (a few times at most).
		if (missingStats && refreshes < 4 && isShowing())
		{
			refreshes++;
			javax.swing.Timer timer = new javax.swing.Timer(2500, e -> refresh());
			timer.setRepeats(false);
			timer.start();
		}
	}

	/** The cards in the order picked in the Sort box. */
	private List<String> sorted(List<String> names)
	{
		List<String> list = new ArrayList<>(names);
		int mode = Math.max(0, sortBox.getSelectedIndex());
		Comparator<String> byName = String.CASE_INSENSITIVE_ORDER;

		if (mode <= 1)
		{
			list.sort(mode == 0 ? byName : byName.reversed());
			return list;
		}

		// Read once up front: a card's own facts can arrive from the wiki while the list is being sorted.
		Map<String, Integer> keys = new HashMap<>();

		for (String name : list)
		{
			keys.put(name, sortKey(name, mode));
		}

		list.sort(Comparator.comparing((String name) -> keys.get(name)).thenComparing(byName));
		return list;
	}

	/** Where a card belongs for one of the SORTS: the lowest comes first. Cards without the number come last. */
	private int sortKey(String name, int mode)
	{
		if (mode == 4)
		{
			return -plugin.cardKills(name);
		}

		if (mode == 7)
		{
			return plugin.cardGrade(name) != null ? 0 : 1;
		}

		// Combat level is sorted both ways; hitpoints and max hit only from high to low.
		int value = plugin.cardStat(name, mode <= 3 ? 0 : mode == 5 ? 1 : 2);
		return value <= 0 ? Integer.MAX_VALUE : mode == 3 ? value : -value;
	}

	private void refreshNav()
	{
		pageLabel.setText(book.pageText());
		prevButton.setEnabled(book.canGoBack());
		nextButton.setEnabled(book.canGoForward());
	}

	private void bindKey(String key, Runnable action)
	{
		JComponent root = getRootPane();
		root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke(key), key);
		root.getActionMap().put(key, new javax.swing.AbstractAction()
		{
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e)
			{
				action.run();
			}
		});
	}

	private void startGrading()
	{
		grading = true;
		selected = null;
		gradeText.setText("Click the card you want to grade");
		confirmButton.setEnabled(false);
		gradeBar.setVisible(true);
		refresh();
	}

	/** A card was clicked while choosing one to grade. */
	private void pick(String name, boolean owned)
	{
		boolean graded = plugin.cardGrade(name) != null;
		selected = owned && !graded ? name : null;

		if (!owned)
		{
			gradeText.setText("You don't have the " + name + " card yet. Click one of your cards.");
		}
		else if (graded)
		{
			gradeText.setText(name + " is already graded. Click another card.");
		}
		else
		{
			gradeText.setText("Grade " + name + " for " + CardBook.POINTS_PER_GRADE + " points? You can ungrade it any time and get the "
				+ CardBook.POINTS_PER_GRADE + " points back.");
		}

		confirmButton.setEnabled(selected != null);
		book.setSelected(selected);
	}

	private void stopGrading()
	{
		grading = false;
		selected = null;
		gradeBar.setVisible(false);
		refresh();
	}

	private void confirmGrading()
	{
		String name = selected;
		stopGrading();

		if (name == null || !plugin.gradeCard(name))
		{
			return;
		}

		if (plugin.gradingAnimationEnabled())
		{
			new CardRevealDialog(this, plugin, name).setVisible(true);
		}
		else
		{
			OsrsStyle.info(this, "Card", bigCard(name, "Gem Mint 10!"));
		}
	}

	/** Shows a card enlarged. A graded card can also be taken out of its case here. */
	private void showBig(String name)
	{
		JPanel card = bigCard(name, name);

		if (plugin.cardGrade(name) == null)
		{
			OsrsStyle.info(this, "Card", card);
			return;
		}

		String back = CardBook.POINTS_PER_GRADE + " points back";

		if (OsrsStyle.infoOr(this, "Card", card, "Ungrade (receive " + back + ")")
			&& OsrsStyle.confirm(this, "Ungrade", "Take " + name + " out of its case? You get " + back
				+ ". You keep the card, and you can grade it again later.", "Ungrade", "Cancel"))
		{
			plugin.ungradeCard(name);
		}
	}

	/** Shows a card you don't have yet enlarged and greyed out, marked as a preview (like View card in the side panel). */
	private void showPreview(String name)
	{
		JPanel box = new JPanel(new BorderLayout(0, 8));
		JPanel topLines = new JPanel(new java.awt.GridLayout(0, 1, 0, 2));
		JLabel label = new JLabel(name, JLabel.CENTER);
		label.setForeground(OsrsStyle.ORANGE);
		label.setFont(label.getFont().deriveFont(Font.BOLD, 16f));
		JLabel preview = new JLabel("PREVIEW", JLabel.CENTER);
		preview.setFont(preview.getFont().deriveFont(Font.BOLD, 32f));
		preview.setForeground(GOLD);
		JLabel notYet = new JLabel("NOT YET COLLECTED", JLabel.CENTER);
		notYet.setFont(notYet.getFont().deriveFont(Font.BOLD, 16f));
		notYet.setForeground(GOLD);
		topLines.add(label);
		topLines.add(preview);
		topLines.add(notYet);
		box.add(topLines, BorderLayout.NORTH);
		JPanel center = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
		CardTile tile = new CardTile(plugin, name, plugin.cardKills(name), 2);
		tile.setGreyedOut(true);
		center.add(tile);
		box.add(center, BorderLayout.CENTER);
		OsrsStyle.info(this, "Card", box);
	}

	private JPanel bigCard(String name, String heading)
	{
		JPanel box = new JPanel(new BorderLayout(0, 8));
		JLabel label = new JLabel(heading, JLabel.CENTER);
		label.setForeground(OsrsStyle.ORANGE);
		label.setFont(label.getFont().deriveFont(Font.BOLD, 16f));
		box.add(label, BorderLayout.NORTH);
		JPanel center = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
		center.add(new CardTile(plugin, name, plugin.cardKills(name), 2));
		box.add(center, BorderLayout.CENTER);
		return box;
	}

	/**
	 * The heading over the binder: the letter (or the search) and under it "Collected: 16/85  Graded: 1" for that
	 * letter, or a line of text. The Sort box is on the right.
	 */
	private final class Heading extends JComponent
	{
		private String title = "";
		private int[] numbers;
		private String line;
		private final JPanel sortRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));

		Heading()
		{
			setFont(new JLabel().getFont());
			setLayout(null);
			sortRow.setOpaque(false);
			JLabel label = new JLabel("Sort:");
			label.setForeground(OsrsStyle.TEXT);
			label.setFont(label.getFont().deriveFont(Font.PLAIN, 16f));
			label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
			sortRow.add(label);
			sortBox.setFont(sortBox.getFont().deriveFont(Font.PLAIN, 16f));
			sortRow.add(sortBox);
			add(sortRow);
		}

		@Override
		public void doLayout()
		{
			Dimension d = sortRow.getPreferredSize();
			sortRow.setBounds(getWidth() - d.width - 14, (getHeight() - d.height) / 2, d.width, d.height);
		}

		void show(String title, int[] numbers, String line)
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
			MonsterLogWindow.shadowed(g2, title, x, 8 + g2.getFontMetrics().getAscent(), OsrsStyle.ORANGE);
			int y = 38 + g2.getFontMetrics(small).getAscent();

			if (numbers != null)
			{
				NumberFormat nf = NumberFormat.getIntegerInstance();
				x = part(g2, x, y, "Collected: ", nf.format(numbers[0]) + "/" + nf.format(numbers[1]),
					MonsterLogWindow.progressColor(numbers[0], numbers[1]), small, smallBold);
				part(g2, x + 22, y, "Graded: ", nf.format(numbers[2]), GOLD, small, smallBold);
			}
			else if (line != null)
			{
				g2.setFont(small);
				MonsterLogWindow.shadowed(g2, line, x, y, OsrsStyle.TEXT);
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
			MonsterLogWindow.shadowed(g, name, x, y, OsrsStyle.TEXT);
			x += g.getFontMetrics().stringWidth(name);
			g.setFont(bold);
			MonsterLogWindow.shadowed(g, value, x, y, color);
			return x + g.getFontMetrics().stringWidth(value);
		}
	}

	/** A tab across the top: stone, brighter when picked, with orange words. */
	private final class TabButton extends JComponent
	{
		final Tab tab;

		TabButton(Tab tab)
		{
			this.tab = tab;
			setFont(new JLabel().getFont().deriveFont(Font.BOLD, 16f));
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
			return new Dimension(getFontMetrics(getFont()).stringWidth(tab.text()) + tabPad, 32);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			boolean picked = CardsWindow.this.tab == tab;
			g2.setColor(picked ? OsrsStyle.BUTTON_HOVER : OsrsStyle.BUTTON_OFF);
			g2.fillRect(0, 0, getWidth(), getHeight());
			OsrsStyle.bevel(g2, 0, 0, getWidth(), getHeight(), 2, false);
			g2.setFont(getFont());
			FontMetrics fm = g2.getFontMetrics();
			String text = tab.text();
			int x = (getWidth() - fm.stringWidth(text)) / 2;
			int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
			MonsterLogWindow.shadowed(g2, text, x, y, picked ? OsrsStyle.WHITE : OsrsStyle.ORANGE);
			g2.dispose();
		}
	}

	/** Ticks the Skip binder opening box to match the setting, after it was changed in the Settings window. */
	void skipChanged()
	{
		skipBox.setSelected(plugin.skipCardOpening());
	}
}
