package com.monsterlog;

import com.google.gson.JsonParseException;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.swing.AbstractListModel;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;

class MonsterLogPanel extends PluginPanel
{
	private static final Color DONE_COLOR = new Color(120, 220, 120);
	private static final Color TODO_COLOR = new Color(220, 100, 100);
	// The bars: the game's health bar red and green.
	static final Color BAR_DONE = new Color(30, 180, 50);
	static final Color BAR_TODO = new Color(200, 30, 30);

	static final String FILTER_ALL = "All";
	static final String FILTER_DONE = "Done";
	static final String FILTER_TODO = "To do";
	static final String SORT_AZ = "Sort: A to Z";
	static final String SORT_KILLS = "Sort: Most";
	static final String SORT_LEAST = "Sort: Least";
	static final String SORT_RECENT = "Sort: Recent";
	static final int RECENT_COUNT = 20;

	private static final String OTHER = "Other";

	// A to Z, then Other (names that don't start with a letter).
	static final List<String> GROUP_KEYS = new ArrayList<>();

	static
	{
		for (char c = 'A'; c <= 'Z'; c++)
		{
			GROUP_KEYS.add(String.valueOf(c));
		}
		GROUP_KEYS.add(OTHER);
	}

	private static final Icon OPEN_ICON = new ArrowIcon(true);
	private static final Icon CLOSED_ICON = new ArrowIcon(false);
	// A green check for finished entries; the empty one keeps the names lined up.
	private static final Icon CHECK_ICON = new CheckIcon(true);
	private static final Icon NO_CHECK_ICON = new CheckIcon(false);

	private final MonsterLogPlugin plugin;

	// Every group starts open. These sets hold the ones the player closed: one for
	// the normal view and one for while searching (a new search starts all open).
	private final Set<String> closed = new HashSet<>();
	private final Set<String> searchClosed = new HashSet<>();
	private String lastSearchText = "";

	// The list is virtualized: Swing only creates cells for the rows on screen,
	// so thousands of entries stay fast.
	private final EntryListModel model = new EntryListModel();
	// The list always matches the panel width, so long names are cut short with "..."
	// instead of pushing the kill count out of view.
	private final JList<Entry> list = new JList<Entry>(model)
	{
		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}
	};

	// The progress bar: the percent on the left and the count on the right.
	private final ProgressBar summaryBar = new ProgressBar(true);
	// Under it, two sunken boxes side by side: the total loot value, and the deaths (hidden by the Show deaths setting).
	private final JLabel lootSummary = new JLabel(" ");
	private final JLabel deathsSummary = new JLabel(" ");
	private final JLabel lootCaption = new JLabel("Loot");
	private final JLabel deathsCaption = new JLabel("Deaths");
	private final JPanel lootBox = MonsterLogWindow.countBox(lootCaption, lootSummary, 60);
	private final JPanel deathsBox = MonsterLogWindow.countBox(deathsCaption, deathsSummary, 60);
	// The total loot value in full, so the box can write it short (like 10.5M gp) when the full one doesn't fit.
	private long lootValue = -1;
	static final Color DEATHS_RED = new Color(222, 90, 90);
	private final EntryRenderer renderer = new EntryRenderer();
	private final JLabel valueColumn = new JLabel("Kills", SwingConstants.RIGHT);
	// True while the search box is clicked into; the grey hint hides then.
	private boolean searchFocused = false;

	// Shows light grey "Search Name Here" while empty and not clicked into.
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
			int x = getInsets().left + 2;
			int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
			g2.drawString("Search Name Here", x, y);
			g2.dispose();
		}
	};
	private final JComboBox<String> statusFilter = new JComboBox<>(new String[]{FILTER_ALL, FILTER_DONE, FILTER_TODO});
	private final JComboBox<String> sortChoice = new JComboBox<>(new String[]{SORT_AZ, SORT_KILLS, SORT_LEAST, SORT_RECENT});

	private final JPanel problemBox = new JPanel(new BorderLayout(0, 6));
	private final JLabel problemLabel = new JLabel();
	private final JButton retryButton = new JButton("Retry");

	private final JButton overviewButton = new JButton("Overview");
	private final JButton settingsButton = new JButton("Settings");
	private final JButton moreButton = new JButton("More...");
	private final JButton cardsButton = new JButton("Card collection");
	private final JButton logButton = new JButton("Death's Monster Log");

	// Under the More... button.
	private final JPopupMenu moreMenu = new JPopupMenu();
	// When the More... list last closed, and whether the latest click on More... was the one that closed it.
	private long moreMenuClosedAt;
	private boolean moreClickClosed;
	private final JButton refreshButton = new JButton("Refresh list");
	private boolean refreshing;
	private final JMenuItem notesItem = new JMenuItem("Death's Postcards");
	private final JMenuItem guideItem = new JMenuItem("Quick Guide and Tips");
	private final JMenuItem addItem = new JMenuItem("Add monster");
	private final JMenuItem exportItem = new JMenuItem("Export log");
	private final JMenuItem importItem = new JMenuItem("Import log");

	// The small buttons under the Death's Monster Log button, three across, each with an icon over its name.
	private final GridLayout smallGridLayout = new GridLayout(0, 3, 4, 4);
	private final JPanel smallGrid = new JPanel(smallGridLayout);

	private CardsWindow cardsWindow;
	private MonsterLogWindow logWindow;
	private NotesWindow notesWindow;
	private OverviewWindow overview;
	private SettingsWindow settingsWindow;
	private int progressDone = 0;
	private int progressTotal = 0;
	// One button: "Collapse all" when every letter group shown is open, otherwise "Expand all".
	private final JButton expandAllButton = new JButton("Expand all");
	private boolean allGroupsOpen = false;
	private boolean loggedIn = false;

	// One shared right-click menu for every row.
	private final JPopupMenu rowMenu = new JPopupMenu();
	private final JMenuItem toggleKilledItem = new JMenuItem();
	private final JMenuItem wikiItem = new JMenuItem("Open wiki page");
	private final JMenuItem cardItem = new JMenuItem("View card");
	private final JMenuItem lootItem = new JMenuItem("Edit loot value...");
	private final JMenuItem deathItem = new JMenuItem("Edit death count...");
	private String menuTarget;

	private Set<String> masterList;
	private Map<String, Integer> killCounts;
	// When each monster first turned green; used by "20 most recent".
	private Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// Total GE value of the loot each monster has dropped (gp).
	private Map<String, Long> loot = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// How many times each monster has killed you, and the deaths not put on a monster.
	private Map<String, Integer> deaths = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private int unknownDeaths;

	/** The globe on a stand from the Overview button, drawn whole pixels bigger (scale 2 is 48 by 48) so it stays sharp. */
	static ImageIcon globeIcon(int scale)
	{
		java.awt.image.BufferedImage img = ImageUtil.loadImageResource(MonsterLogPanel.class, "monsterlog_btn_globe.png");
		java.awt.image.BufferedImage big = new java.awt.image.BufferedImage(img.getWidth() * scale, img.getHeight() * scale,
			java.awt.image.BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = big.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g.drawImage(img, 0, 0, big.getWidth(), big.getHeight(), null);
		g.dispose();
		return new ImageIcon(big);
	}

	/** The logo picture shrunk smoothly to the size wanted (the file is bigger so it stays sharp). */
	static ImageIcon logoIcon(int w, int h)
	{
		java.awt.image.BufferedImage img = ImageUtil.loadImageResource(MonsterLogPanel.class, "monsterlog_logo.png");

		// Shrink in halves while the picture is much bigger than wanted, so the last step stays smooth.
		while (img.getWidth() >= w * 2 && img.getHeight() >= h * 2)
		{
			img = resized(img, img.getWidth() / 2, img.getHeight() / 2);
		}

		return new ImageIcon(resized(img, w, h));
	}

	private static java.awt.image.BufferedImage resized(java.awt.image.BufferedImage src, int w, int h)
	{
		java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	MonsterLogPanel(MonsterLogPlugin plugin)
	{
		super(false);
		this.plugin = plugin;

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel header = new JPanel(new BorderLayout(0, 5));
		header.setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		summaryBar.setFaded(true);
		lootSummary.setForeground(OsrsStyle.ORANGE);
		deathsSummary.setForeground(DEATHS_RED);

		for (JLabel caption : new JLabel[]{lootCaption, deathsCaption})
		{
			caption.setForeground(OsrsStyle.TEXT);
			caption.setFont(caption.getFont().deriveFont(Font.PLAIN, 16f));
		}

		for (JLabel value : new JLabel[]{lootSummary, deathsSummary})
		{
			value.setFont(value.getFont().deriveFont(Font.BOLD, 16f));
		}

		lootBox.setToolTipText("Total loot value");
		deathsBox.setToolTipText("How many times you have died");
		// Writes the loot short when the box gets too narrow for it.
		lootBox.addComponentListener(new java.awt.event.ComponentAdapter()
		{
			@Override
			public void componentResized(java.awt.event.ComponentEvent e)
			{
				fitLoot();
			}
		});

		filterField.setToolTipText("Filter by monster name");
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
		filterField.addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyReleased(KeyEvent e)
			{
				applyFilter();
			}
		});

		statusFilter.setToolTipText("Show all, only done, or only to do");
		statusFilter.addActionListener(e -> applyFilter());

		// Every sort except A to Z shows one flat list, so the letter groups don't apply.
		sortChoice.setToolTipText("A to Z in letter groups, or one list sorted by most kills, least kills or the 20 most recent entries");
		sortChoice.addActionListener(e ->
		{
			boolean grouped = SORT_AZ.equals(sortChoice.getSelectedItem());
			expandAllButton.setEnabled(grouped);
			applyFilter();
		});

		// The status filter and the sort box share one row.
		JPanel filterRows = new JPanel(new GridLayout(1, 2, 6, 0));
		filterRows.setBackground(ColorScheme.DARK_GRAY_COLOR);
		filterRows.add(statusFilter);
		filterRows.add(sortChoice);

		JPanel filters = new JPanel(new BorderLayout(0, 5));
		filters.setBackground(ColorScheme.DARK_GRAY_COLOR);
		filters.add(filterField, BorderLayout.NORTH);
		filters.add(filterRows, BorderLayout.SOUTH);

		addItem.setToolTipText("Add a monster or NPC that isn't on the list");
		addItem.addActionListener(e -> promptAdd());

		refreshButton.setToolTipText("Check the monster list sources for new entries. Never removes anything.");
		refreshButton.addActionListener(e -> plugin.refreshMasterList());
		exportItem.setToolTipText("Save a backup copy of your log to a file");
		exportItem.addActionListener(e -> promptExport());
		importItem.setToolTipText("Merge a backup file into your log. Nothing is removed.");
		importItem.addActionListener(e -> promptImport());
		notesItem.setToolTipText("Postcards from Death");
		notesItem.addActionListener(e -> showNotes());
		guideItem.setToolTipText("How to use Monster Log, and some tips");
		guideItem.addActionListener(e -> showGuide());
		moreMenu.add(notesItem);
		moreMenu.add(guideItem);
		moreMenu.add(addItem);
		moreMenu.add(exportItem);
		moreMenu.add(importItem);

		moreButton.setToolTipText("Postcards from Death, the Quick Guide, add a monster, export or import your log");
		// Clicking More... while its list is open closes the list. That click closes the list before the button
		// hears it, so the button notes the list just closed and doesn't open it again.
		moreMenu.addPopupMenuListener(new PopupMenuListener()
		{
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e)
			{
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e)
			{
				moreMenuClosedAt = System.currentTimeMillis();
			}

			@Override
			public void popupMenuCanceled(PopupMenuEvent e)
			{
			}
		});
		moreButton.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				moreClickClosed = System.currentTimeMillis() - moreMenuClosedAt < 100;
			}
		});
		moreButton.addActionListener(e ->
		{
			if (moreClickClosed)
			{
				moreClickClosed = false;
				return;
			}

			moreMenu.setPopupSize(Math.max(moreButton.getWidth(), moreMenu.getPreferredSize().width),
				moreMenu.getPreferredSize().height);
			moreMenu.show(moreButton, 0, moreButton.getHeight());
		});

		cardsButton.setToolTipText("Your cards: every new monster/NPC you log gives you its card and 1 point");
		cardsButton.addActionListener(e -> showCards());
		logButton.setToolTipText("Open the big Monster Log window");
		logButton.addActionListener(e -> showLogWindow());
		settingsButton.setToolTipText("Every Monster Log setting in one window");
		settingsButton.addActionListener(e -> showSettings());

		expandAllButton.addActionListener(e -> setAllGroups(!allGroupsOpen));

		// The Overview also opens from the book logo and the title.
		overviewButton.setToolTipText("Your progress, numbers and top 10");
		overviewButton.addActionListener(e -> showOverview());

		for (JButton button : new JButton[]{overviewButton, refreshButton, cardsButton, logButton, moreButton,
			expandAllButton, settingsButton})
		{
			compact(button);
		}

		// The small buttons: an icon over a short name, in a grid of three across.
		Object[][] gridButtons = {
			{overviewButton, "globe"}, {cardsButton, "card"}, {refreshButton, "refresh"},
			{expandAllButton, "expand"}, {settingsButton, "gear"}, {moreButton, "more"}};

		for (Object[] entry : gridButtons)
		{
			JButton button = (JButton) entry[0];
			button.setIcon(new GridIcon((String) entry[1]));
			button.setVerticalTextPosition(SwingConstants.BOTTOM);
			button.setHorizontalTextPosition(SwingConstants.CENTER);
			button.setIconTextGap(4);
			button.setFont(button.getFont().deriveFont(java.awt.Font.PLAIN, 16f));
			button.setPreferredSize(new Dimension(10, 50));
			// The names are in the plain text color, under the pixel-art icons.
			button.putClientProperty(OsrsStyle.TEXT_COLOR, OsrsStyle.TEXT);
		}

		cardsButton.setText("Cards");
		refreshButton.setText("Refresh");
		expandAllButton.setToolTipText("Open or close every letter in the list");

		// The Death's Monster Log button is taller, with its name on one line in the biggest size that fits (24, 23 or 22,
		// or 16 if none fits).
		logButton.setText("Death's Monster Log");
		// Gold like the title plate on the book's cover, with a smaller line under its name.
		logButton.putClientProperty(OsrsStyle.GOLD_PLATE, "Click to view log");
		logButton.setMargin(new Insets(16, 1, 16, 1));
		// As tall as the small buttons under it.
		logButton.setPreferredSize(new Dimension(0, 50));
		logButton.setFont(logButton.getFont().deriveFont(java.awt.Font.BOLD, 16f));
		logButton.addComponentListener(new java.awt.event.ComponentAdapter()
		{
			@Override
			public void componentResized(java.awt.event.ComponentEvent e)
			{
				// The biggest of these sizes that fits the button's width, or the sharp small size if none does.
				float size = 16f;

				for (float tryIt : new float[]{24f, 23f, 22f})
				{
					java.awt.Font big = logButton.getFont().deriveFont(java.awt.Font.BOLD, tryIt);

					if (logButton.getFontMetrics(big).stringWidth(logButton.getText()) <= logButton.getWidth() - 12)
					{
						size = tryIt;
						break;
					}
				}

				if (logButton.getFont().getSize2D() != size)
				{
					logButton.setFont(logButton.getFont().deriveFont(java.awt.Font.BOLD, size));
				}
			}
		});

		// Death's Monster Log, then the grid: Overview, Cards, Refresh, then Expand all, Settings, More...
		// Postcards, the Quick Guide and Add monster are under More...
		JPanel bigAndSmall = new JPanel(new BorderLayout(0, 6));
		bigAndSmall.setBackground(ColorScheme.DARK_GRAY_COLOR);
		bigAndSmall.add(logButton, BorderLayout.NORTH);
		smallGrid.setBackground(ColorScheme.DARK_GRAY_COLOR);
		// All go in now so they get the game look; applyHidden() takes out a hidden one.
		for (Object[] entry : gridButtons)
		{
			smallGrid.add((JButton) entry[0]);
		}
		bigAndSmall.add(smallGrid, BorderLayout.CENTER);

		JPanel buttons = new JPanel(new BorderLayout(0, 6));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.add(bigAndSmall, BorderLayout.NORTH);

		JPanel south = new JPanel(new BorderLayout(0, 6));
		south.setBackground(ColorScheme.DARK_GRAY_COLOR);
		south.add(buttons, BorderLayout.NORTH);

		JPanel summaryBox = new JPanel(new BorderLayout(0, 4));
		summaryBox.setBackground(ColorScheme.DARK_GRAY_COLOR);
		summaryBox.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
		summaryBox.add(summaryBar, BorderLayout.CENTER);
		JPanel lootAndDeaths = new JPanel(new BorderLayout(4, 0));
		lootAndDeaths.setOpaque(false);
		lootAndDeaths.add(lootBox, BorderLayout.CENTER);
		lootAndDeaths.add(deathsBox, BorderLayout.EAST);
		summaryBox.add(lootAndDeaths, BorderLayout.SOUTH);

		// The plugin's book logo centered on top, the name on one line under it, and a gold line under that.
		JLabel titleLabel = new JLabel("Death's Monster Log", SwingConstants.CENTER)
		{
			@Override
			public java.awt.Dimension getPreferredSize()
			{
				java.awt.Dimension d = super.getPreferredSize();
				return new java.awt.Dimension(d.width, getFontMetrics(getFont().deriveFont(Font.BOLD, 24f)).getHeight() + 6);
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				Font font = getFont().deriveFont(Font.BOLD, 24f);
				FontMetrics metrics = getFontMetrics(font);

				// One line: the bigger size if it fits, the sharp small size if not.
				if (metrics.stringWidth(getText()) > getWidth() - 4)
				{
					font = font.deriveFont(16f);
					metrics = getFontMetrics(font);
				}

				g2.setFont(font);
				g2.setColor(getForeground());
				int x = (getWidth() - metrics.stringWidth(getText())) / 2;
				int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
				g2.drawString(getText(), x, y);
				g2.dispose();
			}
		};
		titleLabel.setForeground(OsrsStyle.ORANGE);
		titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 24f));
		JLabel logoLabel = new JLabel();
		logoLabel.setHorizontalAlignment(SwingConstants.CENTER);
		// Some room above the book and a gap between the book and the name.
		logoLabel.setBorder(BorderFactory.createEmptyBorder(10, 0, 10, 0));
		logoLabel.setIcon(logoIcon(58, 72));

		logoLabel.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		logoLabel.setToolTipText("Click for your overview");
		logoLabel.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				showOverview();
			}
		});

		// The name opens the overview too, the same as the logo.
		titleLabel.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		titleLabel.setToolTipText("Click for your overview");
		titleLabel.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				showOverview();
			}
		});

		JPanel titleRow = new JPanel(new BorderLayout(4, 0));
		titleRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		titleRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
		titleRow.add(logoLabel, BorderLayout.NORTH);
		// What the plugin is, under its name.
		JLabel tagline = new JLabel("<html><center>A collection log for every killable<br>monster and NPC in OSRS</center></html>",
			SwingConstants.CENTER);
		tagline.setForeground(OsrsStyle.TEXT);
		tagline.setFont(tagline.getFont().deriveFont(Font.PLAIN, 16f));
		JPanel titleAndTagline = new JPanel(new BorderLayout(0, 2));
		titleAndTagline.setOpaque(false);
		titleAndTagline.add(titleLabel, BorderLayout.NORTH);
		titleAndTagline.add(tagline, BorderLayout.CENTER);
		titleRow.add(titleAndTagline, BorderLayout.CENTER);

		// A thin gold line between the name and the progress.
		JPanel goldLine = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				g.setColor(new Color(214, 170, 70));
				g.fillRect(24, 3, Math.max(0, getWidth() - 48), 1);
			}
		};
		goldLine.setOpaque(false);
		goldLine.setPreferredSize(new java.awt.Dimension(10, 8));
		titleRow.add(goldLine, BorderLayout.SOUTH);

		JPanel top = new JPanel(new BorderLayout());
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);
		top.add(titleRow, BorderLayout.NORTH);
		top.add(summaryBox, BorderLayout.CENTER);

		// The search box and the two filter boxes sit under the buttons and the Quick Guide, right above the list.
		header.add(top, BorderLayout.NORTH);
		header.add(south, BorderLayout.CENTER);
		header.add(filters, BorderLayout.SOUTH);

		toggleKilledItem.addActionListener(e ->
		{
			if (menuTarget == null)
			{
				return;
			}

			boolean killed = killCounts != null && killCounts.containsKey(menuTarget);

			if (!killed)
			{
				promptMarkDone();
				return;
			}

			if (OsrsStyle.confirm(this, "Reset kills", "Reset kills for " + menuTarget + "? It goes back to red.",
				"Reset", "Cancel"))
			{
				plugin.setKillCount(menuTarget, 0);
			}
		});

		JMenuItem countItem = new JMenuItem("Edit kill count...");
		countItem.addActionListener(e -> promptKillCount());

		lootItem.addActionListener(e -> promptLoot());
		deathItem.addActionListener(e ->
		{
			if (menuTarget != null)
			{
				promptDeathCount(menuTarget, this);
			}
		});

		wikiItem.addActionListener(e -> openWiki());

		JMenuItem removeItem = new JMenuItem("Remove from list");
		removeItem.addActionListener(e -> promptRemove());

		cardItem.addActionListener(e -> viewCard());

		rowMenu.add(wikiItem);
		rowMenu.add(cardItem);
		rowMenu.add(toggleKilledItem);
		rowMenu.add(countItem);
		rowMenu.add(lootItem);
		rowMenu.add(deathItem);
		rowMenu.add(removeItem);
		OsrsStyle.styleMenu(rowMenu);
		OsrsStyle.styleMenu(moreMenu);

		list.setCellRenderer(renderer);
		list.setFixedCellHeight(26);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setBackground(OsrsStyle.WELL);
		list.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				maybeShowMenu(e);
				maybeToggleGroup(e);
			}

			@Override
			public void mouseReleased(MouseEvent e)
			{
				maybeShowMenu(e);
			}
		});

		JScrollPane scrollPane = new JScrollPane(list,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.setBorder(OsrsStyle.sunken());
		scrollPane.getViewport().setBackground(OsrsStyle.WELL);

		compact(retryButton);
		retryButton.addActionListener(e -> plugin.refreshMasterList());

		problemLabel.setForeground(TODO_COLOR);
		problemBox.setBackground(ColorScheme.DARK_GRAY_COLOR);
		problemBox.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
		problemBox.add(problemLabel, BorderLayout.CENTER);
		problemBox.add(retryButton, BorderLayout.SOUTH);
		problemBox.setVisible(false);

		JPanel center = new JPanel(new BorderLayout());
		center.setBackground(ColorScheme.DARK_GRAY_COLOR);
		center.add(problemBox, BorderLayout.NORTH);
		center.add(scrollPane, BorderLayout.CENTER);

		center.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));

		// The stone look: see-through panels over a stone background, stone buttons, fields and menus.
		OsrsStyle.onStone(header);
		OsrsStyle.onStone(center);
		// The loot and deaths boxes keep their sunken background.
		lootBox.setOpaque(true);
		deathsBox.setOpaque(true);
		OsrsStyle.styleButtons(header, null, 6, 1);
		OsrsStyle.styleButtons(center, null, 4, 8);

		// Column names over the list. Click the right one to switch the numbers between Kills and Loot value.
		JPanel columns = new JPanel(new BorderLayout());
		columns.setOpaque(true);
		columns.setBackground(OsrsStyle.DARK);
		columns.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 8));
		JLabel nameColumn = new JLabel("Name");
		nameColumn.setForeground(OsrsStyle.TEXT);
		valueColumn.setForeground(OsrsStyle.TEXT);
		valueColumn.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		// Looks like a small button, since it can be clicked.
		valueColumn.setOpaque(true);
		valueColumn.setBackground(OsrsStyle.BUTTON);
		valueColumn.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(OsrsStyle.OUTLINE), BorderFactory.createEmptyBorder(0, 6, 0, 6)));
		valueColumn.setToolTipText("Click to switch between Kills and Loot value");
		valueColumn.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				setShowLoot(!renderer.showLoot);
			}
		});
		// A faded hint beside the button, so players know it can be clicked. Clicking it switches too.
		JLabel switchHint = new JLabel("click to switch");
		switchHint.setForeground(OsrsStyle.TEXT_OFF);
		switchHint.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		switchHint.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				setShowLoot(!renderer.showLoot);
			}
		});
		JPanel switchBox = new JPanel(new BorderLayout(6, 0));
		switchBox.setOpaque(false);
		switchBox.add(switchHint, BorderLayout.CENTER);
		switchBox.add(valueColumn, BorderLayout.EAST);
		columns.add(nameColumn, BorderLayout.CENTER);
		columns.add(switchBox, BorderLayout.EAST);
		scrollPane.setColumnHeaderView(columns);
		setShowLoot(false);
		OsrsStyle.styleField(filterField);
		OsrsStyle.styleCombo(statusFilter);
		OsrsStyle.styleCombo(sortChoice);

		// On a short RuneLite window the whole panel scrolls, so the list always keeps room for at least 5 rows.
		list.setVisibleRowCount(5);
		Body body = new Body();
		body.add(header, BorderLayout.NORTH);
		body.add(center, BorderLayout.CENTER);
		JScrollPane whole = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		whole.setBorder(BorderFactory.createEmptyBorder());
		whole.setOpaque(false);
		whole.getViewport().setOpaque(false);
		// Redraw while scrolling, so the stone behind stays still.
		whole.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
		add(whole, BorderLayout.CENTER);
		applyHidden();
	}

	/** Shows or hides the card collection, the postcards and the deaths, to match the three Show settings. */
	void applyHidden()
	{
		boolean hideCards = plugin.hideCards();
		boolean hidePostcards = plugin.hidePostcards();

		cardsButton.setVisible(!hideCards);
		cardItem.setVisible(!hideCards);
		boolean showDeaths = plugin.showDeaths();
		deathsBox.setVisible(showDeaths);
		deathItem.setVisible(showDeaths);
		notesItem.setVisible(!hidePostcards);
		// Only the shown buttons go in the grid, three across.
		smallGrid.removeAll();
		smallGrid.add(overviewButton);
		if (!hideCards)
		{
			smallGrid.add(cardsButton);
		}
		for (JButton button : new JButton[]{refreshButton, expandAllButton, settingsButton, moreButton})
		{
			smallGrid.add(button);
		}
		smallGrid.revalidate();

		if (hideCards && cardsWindow != null)
		{
			cardsWindow.dispose();
			cardsWindow = null;
		}

		if (hidePostcards && notesWindow != null)
		{
			notesWindow.dispose();
			notesWindow = null;
		}

		if (logWindow != null)
		{
			logWindow.setDeathsShown(showDeaths);
		}

		if (overview != null)
		{
			overview.setCardsShown(!hideCards);
			overview.setDeathsShown(showDeaths);
		}

		revalidate();
		repaint();
	}

	/** Opens the Quick Guide and Tips as a message, without the tips for anything that is hidden. */
	private void showGuide()
	{
		List<String> tips = new ArrayList<>();
		tips.add(plugin.hideCards()
			? "Right-click a monster/NPC to look it up on the wiki or edit it"
			: "Right-click a monster/NPC to look it up on the wiki, view its card or edit it");
		tips.add("Click a letter to open or close it");

		// The shared tips come in short lines for narrow spaces. Here each tip is one line again.
		for (String[] line : sharedHints())
		{
			if ("1".equals(line[1]) && !tips.isEmpty())
			{
				tips.set(tips.size() - 1, tips.get(tips.size() - 1) + " " + line[0]);
			}
			else
			{
				tips.add(line[0].startsWith("- ") ? line[0].substring(2) : line[0]);
			}
		}

		StringBuilder text = new StringBuilder("<html><body style='width: 340px'>");

		for (String tip : tips)
		{
			text.append("<p style='margin-bottom: 6px'>&bull; ")
				.append(tip.replace("&", "&amp;").replace("<", "&lt;"))
				.append("</p>");
		}

		OsrsStyle.info(this, "Quick Guide and Tips", text.append("</body></html>").toString());
	}

	/** The tips at the end of the Quick Guide. "1" lines are indented. */
	List<String[]> sharedHints()
	{
		List<String[]> lines = new ArrayList<>();

		// Always shown, so a player who hid them can see where to turn them back on.
		lines.add(new String[]{"- Postcards from Death and the", "0"});
		lines.add(new String[]{"card collection can be hidden", "1"});
		lines.add(new String[]{"in Settings", "1"});
		lines.add(new String[]{"- Turn the ground circles under", "0"});
		lines.add(new String[]{"unlogged monsters/NPCs on or", "1"});
		lines.add(new String[]{"off in Settings", "1"});

		if (!plugin.hideCards())
		{
			lines.add(new String[]{"- Every new monster/NPC logged", "0"});
			lines.add(new String[]{"gives you its card and 1 point.", "1"});
			lines.add(new String[]{"Pay " + CardBook.POINTS_PER_GRADE + " points to grade a card", "1"});
		}

		if (!plugin.hidePostcards())
		{
			lines.add(new String[]{"- Read Postcards from Death for", "0"});
			lines.add(new String[]{"lore and updates to the", "1"});
			lines.add(new String[]{"Monster Log", "1"});
		}

		return lines;
	}

	boolean skipBookOpening()
	{
		return plugin.skipBookOpening();
	}

	void setSkipBookOpening(boolean skip)
	{
		plugin.setSkipBookOpening(skip);
	}

	boolean[] boxShows()
	{
		return plugin.boxShows();
	}

	void setBoxShows(boolean kills, boolean loot, boolean deaths)
	{
		plugin.setBoxShows(kills, loot, deaths);
	}

	/** A monster's wiki picture for its box in the Monster Log window, or null while it loads or when there is none. */
	java.awt.image.BufferedImage monsterPicture(String name, Runnable onReady)
	{
		return plugin.cardPicture(name, onReady);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		Graphics2D g2 = (Graphics2D) g.create();
		OsrsStyle.paintStone(g2, getWidth(), getHeight());
		g2.dispose();
	}

	/** The top part and the list. Fills the panel when both fit, and scrolls when the panel is too short. */
	private static class Body extends JPanel implements Scrollable
	{
		Body()
		{
			super(new BorderLayout());
			setOpaque(false);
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
			return getParent() instanceof JViewport && getParent().getHeight() >= getPreferredSize().height;
		}
	}

	private static void compact(JButton button)
	{
		button.setMargin(new Insets(7, 1, 7, 1));
		button.setFont(button.getFont().deriveFont(16f));
	}

	void rebuild(Set<String> masterList, Map<String, Integer> killCounts)
	{
		rebuild(masterList, killCounts, new TreeMap<>(String.CASE_INSENSITIVE_ORDER));
	}

	void rebuild(Set<String> masterList, Map<String, Integer> killCounts, Map<String, Long> doneAt)
	{
		this.masterList = masterList;
		this.killCounts = killCounts;
		this.doneAt = doneAt;
		applyFilter();
		updateLogWindow();
	}

	/** Switches the list's numbers between kill counts and loot values. */
	private void setShowLoot(boolean showLoot)
	{
		renderer.showLoot = showLoot;
		valueColumn.setText(showLoot ? "Loot value" : "Kills");
		valueColumn.setForeground(showLoot ? OsrsStyle.ORANGE : OsrsStyle.TEXT);
		list.repaint();
	}

	/** The loot totals to show. The plugin calls this before rebuild. */
	void setLoot(Map<String, Long> loot)
	{
		this.loot = loot;
	}

	/** The deaths to show: by monster, and the ones not put on a monster. The plugin calls this before rebuild. */
	void setDeaths(Map<String, Integer> deaths, int unknownDeaths)
	{
		this.deaths = deaths;
		this.unknownDeaths = unknownDeaths;
	}

	private int totalDeaths()
	{
		int sum = unknownDeaths;

		if (deaths != null)
		{
			for (Integer count : deaths.values())
			{
				sum += count == null ? 0 : count;
			}
		}

		return sum;
	}

	private long lootFor(String name)
	{
		Long value = loot == null ? null : loot.get(name);
		return value == null ? 0 : value;
	}

	private long totalLoot()
	{
		long sum = 0;

		if (loot != null)
		{
			for (Long value : loot.values())
			{
				sum += value == null ? 0 : value;
			}
		}

		return sum;
	}

	/** A gp amount in full, like "84,350 gp". */
	static String gp(long value)
	{
		return NumberFormat.getIntegerInstance().format(value) + " gp";
	}

	/** A gp amount kept short for narrow spaces, like 312, 6.8K, 84.3K, 312K or 1.2M. */
	static String shortGp(long value)
	{
		if (value < 1_000)
		{
			return String.valueOf(value);
		}

		if (value < 100_000)
		{
			return String.format(java.util.Locale.ROOT, "%.1fK", value / 1_000.0);
		}

		if (value < 1_000_000)
		{
			return (value / 1_000) + "K";
		}

		if (value < 1_000_000_000)
		{
			return String.format(java.util.Locale.ROOT, "%.1fM", value / 1_000_000.0);
		}

		return String.format(java.util.Locale.ROOT, "%.1fB", value / 1_000_000_000.0);
	}

	/** Keeps the big Monster Log window in step with the list, if it is open. */
	private void updateLogWindow()
	{
		if (logWindow != null)
		{
			logWindow.setData(masterList, killCounts, loggedIn, doneAt, loot, deaths, unknownDeaths);
		}
	}

	/** Used by the big window's Refresh list button. */
	void refreshList()
	{
		plugin.refreshMasterList();
	}

	/** The total loot in its box: in full (630,550 gp), or written short (10.5M gp) when the full one doesn't fit. */
	private void fitLoot()
	{
		if (lootValue < 0)
		{
			return;
		}

		String full = gp(lootValue);
		int room = lootBox.getWidth() - lootCaption.getPreferredSize().width - 26;
		boolean fits = lootBox.getWidth() <= 0 || lootSummary.getFontMetrics(lootSummary.getFont()).stringWidth(full) <= room;
		String text = fits ? full : MonsterLogWindow.shortGp(lootValue);

		if (!text.equals(lootSummary.getText()))
		{
			lootSummary.setText(text);
		}

		lootBox.setToolTipText("Total loot value: " + full);
	}

	void setRefreshing(boolean refreshing)
	{
		this.refreshing = refreshing;
		if (logWindow != null)
		{
			logWindow.setRefreshing(refreshing);
		}
		refreshButton.setEnabled(!refreshing);
		refreshButton.setText(refreshing ? "Refreshing..." : "Refresh");
	}

	/** Updates how much of the list is done (shown in the Overview window). */
	void setProgress(int done, int total)
	{
		progressDone = done;
		progressTotal = total;

		updateOverview();
	}

	private void updateOverview()
	{
		if (overview != null)
		{
			overview.update(progressDone, progressTotal, killCounts, loot, plugin.cardPointsEarned(), plugin.cardCount(), plugin.cardsGraded(),
				deaths, unknownDeaths, doneAt);
		}
	}

	/** Closes the card, overview, Monster Log, postcard and settings windows when the plugin is turned off. */
	void closeWindows()
	{
		if (settingsWindow != null)
		{
			settingsWindow.dispose();
			settingsWindow = null;
		}

		if (notesWindow != null)
		{
			notesWindow.dispose();
			notesWindow = null;
		}

		if (logWindow != null)
		{
			logWindow.dispose();
			logWindow = null;
		}

		if (cardsWindow != null)
		{
			cardsWindow.dispose();
			cardsWindow = null;
		}

		if (overview != null)
		{
			overview.dispose();
			overview = null;
		}
	}

	private void showOverview()
	{
		if (overview == null)
		{
			overview = new OverviewWindow(SwingUtilities.getWindowAncestor(this), !plugin.hideCards(), plugin.showDeaths(),
				this::promptDeathCount, this::monsterPicture);
		}

		updateOverview();

		if (!overview.isVisible())
		{
			overview.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
			overview.fitOnScreen();
		}

		overview.setVisible(true);
		overview.toFront();
	}

	/** Called by the plugin when points or cards change. */
	void refreshCards()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (cardsWindow != null)
			{
				cardsWindow.update();
			}

			updateOverview();
		});
	}

	private void showLogWindow()
	{
		if (logWindow == null)
		{
			logWindow = new MonsterLogWindow(SwingUtilities.getWindowAncestor(this), this);
			logWindow.setRefreshing(refreshing);
			logWindow.setDeathsShown(plugin.showDeaths());
		}

		logWindow.setData(masterList, killCounts, loggedIn, doneAt, loot, deaths, unknownDeaths);

		if (!logWindow.isVisible())
		{
			logWindow.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
		}

		logWindow.setVisible(true);
		logWindow.toFront();
	}

	/** The Death's Postcards item under More... says how many postcards are waiting: "Death's Postcards (1)". */
	void setNotesUnread(int unread)
	{
		notesItem.setText(unread > 0 ? "Death's Postcards (" + unread + ")" : "Death's Postcards");
	}

	private void showNotes()
	{
		if (notesWindow == null)
		{
			notesWindow = new NotesWindow(SwingUtilities.getWindowAncestor(this), plugin);
		}

		if (!notesWindow.isVisible())
		{
			notesWindow.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
		}

		notesWindow.setVisible(true);
		notesWindow.toFront();
	}

	private void showCards()
	{
		if (cardsWindow == null)
		{
			cardsWindow = new CardsWindow(SwingUtilities.getWindowAncestor(this), plugin);
		}

		cardsWindow.update();

		if (!cardsWindow.isVisible())
		{
			cardsWindow.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
		}

		cardsWindow.setVisible(true);
		cardsWindow.toFront();
	}

	/** Shows a message with a Retry button when the list couldn't be downloaded. */
	void setListProblem(boolean failed, boolean listEmpty)
	{
		problemLabel.setText(listEmpty
			? "<html><body style='width: 160px'>Couldn't download the monster list. Check your connection, then retry.</body></html>"
			: "<html><body style='width: 160px'>Couldn't check for new monsters. Showing your saved list.</body></html>");
		retryButton.setVisible(true);
		problemBox.setVisible(failed);
		problemBox.revalidate();
	}

	void setLoggedIn(boolean loggedIn)
	{
		this.loggedIn = loggedIn;
		addItem.setEnabled(loggedIn);
		exportItem.setEnabled(loggedIn);
		importItem.setEnabled(loggedIn);
		updateLogWindow();
	}

	/** Shows a note when downloads are turned off in the settings. */
	void setDownloadsOff(boolean off)
	{
		if (off)
		{
			problemLabel.setText("<html><body style='width: 160px'>Monster list downloads are off. Turn on 'Download updated monster list' in the plugin settings to get new monsters.</body></html>");
		}

		retryButton.setVisible(!off);
		problemBox.setVisible(off);
		problemBox.revalidate();
	}

	/** Opens the Settings window, or brings it to the front if it is already open. */
	private void showSettings()
	{
		Window owner = SwingUtilities.getWindowAncestor(this);

		if (settingsWindow == null || !settingsWindow.isDisplayable())
		{
			settingsWindow = new SettingsWindow(owner, plugin);
			settingsWindow.placeOnScreen(owner);
		}
		else
		{
			settingsWindow.reload();
		}

		settingsWindow.setVisible(true);
		settingsWindow.toFront();
	}

	/** A setting changed (here or on RuneLite's settings page), so the open windows show it. Saved data is skipped. */
	void settingsChanged(String key)
	{
		if (settingsWindow != null && settingsWindow.isDisplayable() && settingsWindow.shows(key))
		{
			settingsWindow.reload();
		}

		if (logWindow != null && "skipBookOpening".equals(key))
		{
			logWindow.skipChanged();
		}

		if (cardsWindow != null && "skipCardOpening".equals(key))
		{
			cardsWindow.skipChanged();
		}
	}

	private void promptExport()
	{
		List<Filepath> chosen = new Filepath.Chooser()
			.setIsSave()
			.setAcceptsFiles()
			.setDialogTitle("Export log")
			.addExtensionFilter("Monster Log backup (*.json)", "json")
			.setDefaultExtension("json")
			.setFileName("monster-log-backup.json")
			.showDialog(this);

		if (chosen == null || chosen.isEmpty())
		{
			return;
		}

		Filepath file = chosen.get(0);

		if (file.exists() && !OsrsStyle.confirm(this, "Export log",
			file.getFileName() + " already exists. Replace it?", "Replace", "Cancel"))
		{
			return;
		}

		try
		{
			plugin.exportLog(file);
			OsrsStyle.info(this, "Export log", "Log exported.");
		}
		catch (IOException ex)
		{
			OsrsStyle.error(this, "Export log", "Couldn't write that file: " + ex.getMessage());
		}
	}

	private void promptImport()
	{
		List<Filepath> chosen = new Filepath.Chooser()
			.setIsOpen()
			.setAcceptsFiles()
			.setDialogTitle("Import log")
			.addExtensionFilter("Monster Log backup (*.json)", "json")
			.showDialog(this);

		if (chosen == null || chosen.isEmpty())
		{
			return;
		}

		if (!OsrsStyle.confirm(this, "Import log",
			"Merge this file into your log? Nothing is removed, and the higher kill count wins.", "Merge", "Cancel"))
		{
			return;
		}

		try
		{
			plugin.importLog(chosen.get(0));
		}
		catch (IOException | JsonParseException ex)
		{
			OsrsStyle.error(this, "Import log", "Couldn't read that file as a Monster Log backup.");
		}
	}

	void promptAdd()
	{
		String input = OsrsStyle.input(this, "Add monster", "Monster or NPC name:", null);

		if (input != null && !input.trim().isEmpty())
		{
			plugin.addMonster(input.trim());
		}
	}

	/** Always asks first, since the card and the point this gives can't be handed back. */
	private void promptMarkDone()
	{
		String name = menuTarget;
		String question = ("Mark " + name + " as done? " + plugin.markingGives(name)).trim();

		// It may have been killed while the question was open: then its kills stay as they are.
		if (OsrsStyle.confirm(this, "Mark as done", question, "Mark as done", "Cancel") && !killCounts.containsKey(name))
		{
			plugin.setKillCount(name, 1);
		}
	}

	private void promptKillCount()
	{
		if (menuTarget == null)
		{
			return;
		}

		int current = killCounts == null ? 0 : killCounts.getOrDefault(menuTarget, 0);

		String input = OsrsStyle.input(this, "Edit kill count",
			"Kill count for " + menuTarget + " (0 = not done):", String.valueOf(current));

		if (input == null)
		{
			return;
		}

		try
		{
			plugin.setKillCount(menuTarget, Integer.parseInt(input.trim()));
		}
		catch (NumberFormatException ex)
		{
			OsrsStyle.warn(this, "Edit kill count", "Enter a whole number.");
		}
	}

	/**
	 * Lets the player type in how many times a monster has killed them, from the right-click menu or the Overview.
	 * A null name edits the Unknown deaths, the ones that couldn't be put on a monster.
	 */
	void promptDeathCount(String name, Component parent)
	{
		String input = OsrsStyle.input(parent, "Edit death count",
			name == null ? "Deaths not put on a monster (Unknown):" : "Times " + name + " has killed you:",
			String.valueOf(plugin.deathCount(name)));

		if (input == null)
		{
			return;
		}

		try
		{
			int count = Integer.parseInt(input.trim());

			if (count < 0)
			{
				throw new NumberFormatException();
			}

			plugin.setDeathCount(name, count);
		}
		catch (NumberFormatException ex)
		{
			OsrsStyle.warn(parent, "Edit death count", "Enter a whole number, 0 or more.");
		}
	}

	/** Lets the player type in a monster's loot value, for example after a price outage or for old kills. */
	private void promptLoot()
	{
		if (menuTarget == null)
		{
			return;
		}

		Long current = loot == null ? null : loot.get(menuTarget);
		String input = OsrsStyle.input(this, "Edit loot value",
			"Loot value for " + menuTarget + " in gp (like 84350, 500k or 1.2m):",
			String.valueOf(current == null ? 0 : current));

		if (input == null)
		{
			return;
		}

		Long value = parseGp(input);

		if (value == null)
		{
			OsrsStyle.warn(this, "Edit loot value", "Enter an amount of gp, like 84350, 500k or 1.2m.");
			return;
		}

		plugin.setLoot(menuTarget, value);
	}

	// Digits with an optional decimal part, and nothing else (no signs, no "1e9" style numbers).
	private static final java.util.regex.Pattern GP_NUMBER =
		java.util.regex.Pattern.compile("\\d{1,13}(\\.\\d{0,9})?|\\.\\d{1,9}");

	/** Reads an amount of gp: a plain number, or one ending in k, m or b. Commas, spaces and "gp" are ignored. */
	static Long parseGp(String text)
	{
		if (text == null)
		{
			return null;
		}

		String t = text.trim().toLowerCase(java.util.Locale.ROOT).replace(",", "").replace(" ", "");

		if (t.endsWith("gp"))
		{
			t = t.substring(0, t.length() - 2);
		}

		long multiplier = 1;

		if (t.endsWith("k"))
		{
			multiplier = 1_000L;
		}
		else if (t.endsWith("m"))
		{
			multiplier = 1_000_000L;
		}
		else if (t.endsWith("b"))
		{
			multiplier = 1_000_000_000L;
		}

		if (multiplier > 1)
		{
			t = t.substring(0, t.length() - 1);
		}

		if (!GP_NUMBER.matcher(t).matches())
		{
			return null;
		}

		try
		{
			java.math.BigDecimal number = new java.math.BigDecimal(t)
				.multiply(java.math.BigDecimal.valueOf(multiplier))
				.setScale(0, java.math.RoundingMode.HALF_UP);

			// No negative amounts, and nothing past 1,000 billion gp.
			if (number.signum() < 0 || number.compareTo(java.math.BigDecimal.valueOf(1_000_000_000_000L)) > 0)
			{
				return null;
			}

			return number.longValueExact();
		}
		catch (NumberFormatException | ArithmeticException ex)
		{
			return null;
		}
	}

	private void promptRemove()
	{
		if (menuTarget == null)
		{
			return;
		}

		if (OsrsStyle.confirm(this, "Remove from list",
			"Remove " + menuTarget + " from the list? Its kill count is erased too, "
				+ "and refreshes won't add it back. Use Add monster to restore it.", "Remove", "Cancel"))
		{
			plugin.removeMonster(menuTarget);
		}
	}

	private void applyFilter()
	{
		if (killCounts == null)
		{
			return;
		}

		if (!loggedIn)
		{
			model.setItems(new ArrayList<>());
			summaryBar.setText("Log in to use your Monster Log");
			summaryBar.setFraction(0);
			lootValue = -1;
			lootSummary.setText(" ");
			deathsSummary.setText(" ");
			return;
		}

		String text = filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase();
		String status = (String) statusFilter.getSelectedItem();

		// The saved list plus anything killed that isn't on it (new content).
		Set<String> allNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		if (masterList != null)
		{
			allNames.addAll(masterList);
		}
		allNames.addAll(killCounts.keySet());

		boolean searching = !text.isEmpty();

		if (!text.equals(lastSearchText))
		{
			// A new search starts with every group open.
			searchClosed.clear();
			lastSearchText = text;
		}

		List<List<Entry>> groups = new ArrayList<>();
		int[] groupDone = new int[GROUP_KEYS.size()];

		for (int i = 0; i < GROUP_KEYS.size(); i++)
		{
			groups.add(new ArrayList<>());
		}

		int doneCount = 0;

		for (String name : allNames)
		{
			Integer count = killCounts.get(name);
			boolean done = count != null;

			if (done)
			{
				doneCount++;
			}

			if (FILTER_DONE.equals(status) && !done)
			{
				continue;
			}

			if (FILTER_TODO.equals(status) && done)
			{
				continue;
			}

			if (!text.isEmpty() && !name.toLowerCase().contains(text))
			{
				continue;
			}

			int group = groupIndex(name);
			groups.get(group).add(new Entry(name, count == null ? 0 : count, lootFor(name)));

			if (done)
			{
				groupDone[group]++;
			}
		}

		List<Entry> shown = new ArrayList<>();

		String sort = (String) sortChoice.getSelectedItem();

		if (!SORT_AZ.equals(sort))
		{
			// One flat list instead of letter groups.
			for (List<Entry> group : groups)
			{
				shown.addAll(group);
			}

			if (SORT_KILLS.equals(sort))
			{
				// Most kills first, then by name. Not done yet (0 kills) comes last.
				shown.sort((a, b) ->
				{
					if (a.count != b.count)
					{
						return Integer.compare(b.count, a.count);
					}

					return a.name.compareToIgnoreCase(b.name);
				});
			}
			else if (SORT_LEAST.equals(sort))
			{
				// Fewest kills first, among the ones you've done. Not done yet comes last.
				shown.sort((a, b) ->
				{
					if ((a.count == 0) != (b.count == 0))
					{
						return a.count == 0 ? 1 : -1;
					}

					if (a.count != b.count)
					{
						return Integer.compare(a.count, b.count);
					}

					return a.name.compareToIgnoreCase(b.name);
				});
			}
			else
			{
				// The newest entries first. Only monsters with a saved date can be placed.
				shown.removeIf(entry -> !doneAt.containsKey(entry.name));
				shown.sort((a, b) ->
				{
					int byTime = Long.compare(doneAt.get(b.name), doneAt.get(a.name));
					return byTime != 0 ? byTime : a.name.compareToIgnoreCase(b.name);
				});

				if (shown.size() > RECENT_COUNT)
				{
					shown = new ArrayList<>(shown.subList(0, RECENT_COUNT));
				}
			}
		}
		else
		{
			boolean everyOpen = true;
			boolean anyGroup = false;

			for (int i = 0; i < groups.size(); i++)
			{
				List<Entry> group = groups.get(i);

				if (group.isEmpty())
				{
					continue;
				}

				String key = GROUP_KEYS.get(i);
				boolean open = isOpen(key, searching);
				shown.add(Entry.header(key, groupDone[i], group.size(), open));
				anyGroup = true;
				everyOpen &= open;

				if (open)
				{
					shown.addAll(group);
				}
			}

			// The one button offers the opposite of what the list shows now.
			allGroupsOpen = anyGroup && everyOpen;
			expandAllButton.setText(allGroupsOpen ? "Collapse all" : "Expand all");
		}

		model.setItems(shown);

		int total = allNames.size();
		NumberFormat format = NumberFormat.getIntegerInstance();
		summaryBar.setText(ProgressBar.percent(doneCount, total), format.format(doneCount) + " / " + format.format(total) + " done");
		summaryBar.setFraction(total == 0 ? 0 : (double) doneCount / total);
		lootValue = totalLoot();
		fitLoot();
		deathsSummary.setText(format.format(totalDeaths()));
	}

	/** A to Z are 0 to 25. Anything that doesn't start with a letter goes last, in Other. */
	static int groupIndex(String name)
	{
		if (name.isEmpty())
		{
			return GROUP_KEYS.size() - 1;
		}

		char first = Character.toUpperCase(name.charAt(0));
		return first >= 'A' && first <= 'Z' ? first - 'A' : GROUP_KEYS.size() - 1;
	}

	private boolean isOpen(String key, boolean searching)
	{
		return !(searching ? searchClosed : closed).contains(key);
	}

	private boolean isSearching()
	{
		String text = filterField.getText();
		return text != null && !text.trim().isEmpty();
	}

	private void setAllGroups(boolean open)
	{
		Set<String> target = isSearching() ? searchClosed : closed;

		if (open)
		{
			target.clear();
		}
		else
		{
			target.addAll(GROUP_KEYS);
		}

		applyFilter();
	}

	/** A left click on a letter row opens or closes that group. */
	private void maybeToggleGroup(MouseEvent e)
	{
		if (e.isPopupTrigger() || !SwingUtilities.isLeftMouseButton(e))
		{
			return;
		}

		int index = list.locationToIndex(e.getPoint());

		if (index < 0)
		{
			return;
		}

		Rectangle bounds = list.getCellBounds(index, index);

		if (bounds == null || !bounds.contains(e.getPoint()))
		{
			return;
		}

		Entry row = model.getElementAt(index);

		if (!row.header)
		{
			return;
		}

		boolean searching = isSearching();
		boolean open = isOpen(row.name, searching);
		Set<String> target = searching ? searchClosed : closed;

		if (open)
		{
			target.add(row.name);
		}
		else
		{
			target.remove(row.name);
		}

		applyFilter();
	}

	private void maybeShowMenu(MouseEvent e)
	{
		if (!e.isPopupTrigger())
		{
			return;
		}

		int index = list.locationToIndex(e.getPoint());

		if (index < 0)
		{
			return;
		}

		Rectangle bounds = list.getCellBounds(index, index);

		if (bounds == null || !bounds.contains(e.getPoint()))
		{
			return;
		}

		if (model.getElementAt(index).header)
		{
			return;
		}

		showRowMenu(list, e.getX(), e.getY(), model.getElementAt(index).name);
	}

	/** Opens the right-click menu for one monster. Used by the side panel's list and by the big Monster Log window. */
	void showRowMenu(Component invoker, int x, int y, String name)
	{
		menuTarget = name;
		boolean killed = killCounts != null && killCounts.containsKey(menuTarget);
		toggleKilledItem.setText(killed ? "Reset kills" : "Mark as done");
		// Loot value can be edited on green monsters, and on any monster that already has loot (for example from
		// impling jars looted before that impling was caught).
		boolean hasLoot = loot != null && loot.getOrDefault(menuTarget, 0L) > 0;
		lootItem.setEnabled(killed || hasLoot);
		rowMenu.show(invoker, x, y);
	}

	/** Shows what this monster's card looks like, whether or not you own it yet. */
	private void viewCard()
	{
		if (menuTarget == null)
		{
			return;
		}

		String name = menuTarget;
		boolean owned = false;

		for (String card : plugin.cardNames())
		{
			if (card.equalsIgnoreCase(name))
			{
				owned = true;
				break;
			}
		}

		JPanel box = new JPanel(new BorderLayout(0, 8));
		JLabel heading = new JLabel(name, JLabel.CENTER);
		heading.setForeground(OsrsStyle.ORANGE);
		heading.setFont(heading.getFont().deriveFont(Font.BOLD, 16f));
		JPanel top = new JPanel(new java.awt.GridLayout(0, 1, 0, 2));
		top.add(heading);

		if (owned)
		{
			JLabel ownedLabel = new JLabel("You own this card", JLabel.CENTER);
			ownedLabel.setForeground(OsrsStyle.WHITE);
			top.add(ownedLabel);
		}
		else
		{
			// Big gold words so it is clear this is only a preview of a card you don't have yet.
			JLabel preview = new JLabel("PREVIEW", JLabel.CENTER);
			preview.setFont(preview.getFont().deriveFont(Font.BOLD, 32f));
			preview.setForeground(new Color(226, 180, 60));
			JLabel notYet = new JLabel("NOT YET COLLECTED", JLabel.CENTER);
			notYet.setFont(notYet.getFont().deriveFont(Font.BOLD, 16f));
			notYet.setForeground(new Color(226, 180, 60));
			top.add(preview);
			top.add(notYet);
		}

		box.add(top, BorderLayout.NORTH);
		JPanel center = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 0, 0));
		CardTile tile = new CardTile(plugin, name, plugin.cardKills(name), 2);
		tile.setGreyedOut(!owned);
		center.add(tile);
		box.add(center, BorderLayout.CENTER);
		OsrsStyle.info(this, "Card", box);
	}

	/** Opens the monster's wiki page in the player's browser (a wiki search for names added by hand). */
	private void openWiki()
	{
		if (menuTarget == null)
		{
			return;
		}

		String base = "https://oldschool.runescape.wiki/w/";
		String url;

		if (plugin.isCustom(menuTarget))
		{
			url = base + "Special:Search?search=" + URLEncoder.encode(menuTarget, StandardCharsets.UTF_8);
		}
		else
		{
			url = base + URLEncoder.encode(menuTarget.replace(' ', '_'), StandardCharsets.UTF_8);
		}

		LinkBrowser.browse(url);
	}

	/** One row in the list: either a monster, or a letter row that opens and closes a group. */
	private static final class Entry
	{
		final String name;
		final int count;
		final long loot;
		final boolean header;
		final int groupDone;
		final int groupTotal;
		final boolean open;

		Entry(String name, int count, long loot)
		{
			this(name, count, loot, false, 0, 0, false);
		}

		private Entry(String name, int count, long loot, boolean header, int groupDone, int groupTotal, boolean open)
		{
			this.name = name;
			this.count = count;
			this.loot = loot;
			this.header = header;
			this.groupDone = groupDone;
			this.groupTotal = groupTotal;
			this.open = open;
		}

		static Entry header(String key, int done, int total, boolean open)
		{
			return new Entry(key, 0, 0, true, done, total, open);
		}
	}

	/** A bar: red, with green filling in from the left as the fraction grows. The side panel's is taller, with the count written inside. */
	static final class ProgressBar extends JPanel
	{
		private final boolean withText;
		private double fraction;
		private String text = "";
		// Faded, like the Overview's Monsters done box: a sunken box, faded red with faded green filling in from the
		// left, the percent on the left and the count on the right.
		private boolean faded;
		private String rightText = "";

		ProgressBar()
		{
			this(false);
		}

		ProgressBar(boolean withText)
		{
			this.withText = withText;
			setOpaque(false);
		}

		void setFraction(double fraction)
		{
			this.fraction = Math.max(0, Math.min(1, fraction));
			repaint();
		}

		void setText(String text)
		{
			setText(text, "");
		}

		/** The words on a faded bar: left (the percent) and right (the count). With no right part, the left is centered. */
		void setText(String left, String right)
		{
			this.text = left;
			this.rightText = right;
			repaint();
		}

		void setFaded(boolean faded)
		{
			this.faded = faded;
			repaint();
		}

		/** "4.1%" for a fraction of done. */
		static String percent(int done, int total)
		{
			return total == 0 ? "0%" : String.format("%.1f%%", 100.0 * done / total);
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(1, faded ? 28 : withText ? 22 : 8);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			if (faded)
			{
				paintFaded((Graphics2D) g);
				return;
			}

			g.setColor(OsrsStyle.OUTLINE);
			g.fillRect(0, 0, getWidth(), getHeight());
			int innerW = Math.max(0, getWidth() - 2);
			g.setColor(BAR_TODO);
			g.fillRect(1, 1, innerW, getHeight() - 2);
			g.setColor(BAR_DONE);
			g.fillRect(1, 1, (int) Math.round(innerW * fraction), getHeight() - 2);

			if (!withText)
			{
				return;
			}

			// A slightly darker lower half, then the count in white with the game's black shadow.
			g.setColor(new Color(0, 0, 0, 50));
			g.fillRect(1, getHeight() / 2, innerW, getHeight() - getHeight() / 2 - 1);
			g.setFont(FontManager.getRunescapeBoldFont());
			FontMetrics fm = g.getFontMetrics();
			int x = (getWidth() - fm.stringWidth(text)) / 2;
			int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
			g.setColor(Color.BLACK);
			g.drawString(text, x + 1, y + 1);
			g.setColor(Color.WHITE);
			g.drawString(text, x, y);
		}

		private void paintFaded(Graphics2D g)
		{
			int w = getWidth();
			int h = getHeight();
			int doneW = (int) Math.round(w * fraction);
			g.setColor(OsrsStyle.WELL);
			g.fillRect(0, 0, w, h);
			g.setColor(new Color(200, 30, 30, 128));
			g.fillRect(0, 0, w, h);
			g.setColor(OsrsStyle.WELL);
			g.fillRect(0, 0, doneW, h);
			g.setColor(new Color(30, 180, 50, 128));
			g.fillRect(0, 0, doneW, h);
			OsrsStyle.bevel(g, 0, 0, w, h, 1, true);

			g.setFont(FontManager.getRunescapeBoldFont());
			FontMetrics fm = g.getFontMetrics();
			int y = (h - fm.getHeight()) / 2 + fm.getAscent();
			int x = rightText.isEmpty() ? (w - fm.stringWidth(text)) / 2 : 8;
			g.setColor(Color.BLACK);
			g.drawString(text, x + 1, y + 1);
			g.setColor(Color.WHITE);
			g.drawString(text, x, y);

			if (!rightText.isEmpty())
			{
				int rx = w - 8 - fm.stringWidth(rightText);
				g.setColor(Color.BLACK);
				g.drawString(rightText, rx + 1, y + 1);
				g.setColor(Color.WHITE);
				g.drawString(rightText, rx, y);
			}
		}
	}

	/** A small triangle: points down when open, right when closed. */
	/** A small check mark drawn with lines, so it looks the same on every computer. */
	private static final class CheckIcon implements Icon
	{
		private final boolean visible;

		CheckIcon(boolean visible)
		{
			this.visible = visible;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			if (!visible)
			{
				return;
			}

			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(DONE_COLOR);
			g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g2.drawLine(x + 1, y + 6, x + 4, y + 9);
			g2.drawLine(x + 4, y + 9, x + 10, y + 2);
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 16;
		}

		@Override
		public int getIconHeight()
		{
			return 12;
		}
	}

	private static final class ArrowIcon implements Icon
	{
		private final boolean open;

		ArrowIcon(boolean open)
		{
			this.open = open;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(OsrsStyle.ORANGE);

			if (open)
			{
				g2.fillPolygon(new int[]{x, x + 9, x + 4}, new int[]{y + 2, y + 2, y + 8}, 3);
			}
			else
			{
				g2.fillPolygon(new int[]{x + 2, x + 2, x + 8}, new int[]{y, y + 9, y + 4}, 3);
			}

			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 12;
		}

		@Override
		public int getIconHeight()
		{
			return 10;
		}
	}

	private static final class EntryListModel extends AbstractListModel<Entry>
	{
		private List<Entry> items = new ArrayList<>();

		void setItems(List<Entry> newItems)
		{
			int oldSize = items.size();
			items = newItems;
			int range = Math.max(oldSize, items.size());

			if (range > 0)
			{
				fireContentsChanged(this, 0, range - 1);
			}
		}

		@Override
		public int getSize()
		{
			return items.size();
		}

		@Override
		public Entry getElementAt(int index)
		{
			return items.get(index);
		}
	}

	/** One reused component paints every visible row. */
	private static final class EntryRenderer extends JPanel implements ListCellRenderer<Entry>
	{
		private final JLabel nameLabel = new JLabel();
		private final JLabel countLabel = new JLabel();
		// Whether rows show loot values instead of kill counts.
		boolean showLoot;
		// For letter rows: how much of the bar under the row is green (0 to 1).
		private boolean showBar;
		private double barFraction;

		EntryRenderer()
		{
			super(new BorderLayout());
			setOpaque(true);
			setBackground(OsrsStyle.WELL);
			setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
			countLabel.setForeground(OsrsStyle.TEXT);
			add(nameLabel, BorderLayout.CENTER);
			add(countLabel, BorderLayout.EAST);
		}

		// Letter rows get a thin bar along the bottom: red, filling with green as the group fills up.
		@Override
		public void paint(Graphics g)
		{
			super.paint(g);

			if (!showBar)
			{
				return;
			}

			g.setColor(OsrsStyle.LIGHT);
			g.drawLine(0, 0, getWidth() - 1, 0);
			g.drawLine(0, 0, 0, getHeight() - 1);

			int barHeight = 3;
			int y = getHeight() - barHeight;
			int greenWidth = (int) Math.round(getWidth() * barFraction);

			g.setColor(BAR_TODO);
			g.fillRect(0, y, getWidth(), barHeight);
			g.setColor(BAR_DONE);
			g.fillRect(0, y, greenWidth, barHeight);
		}

		// A small preferred width keeps long names from widening the list.
		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(1, 26);
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Entry> list, Entry entry, int index,
			boolean isSelected, boolean cellHasFocus)
		{
			if (entry.header)
			{
				setBackground(OsrsStyle.BUTTON);
				setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
				nameLabel.setIcon(entry.open ? OPEN_ICON : CLOSED_ICON);
				nameLabel.setText(" " + entry.name);
				nameLabel.setForeground(OsrsStyle.ORANGE);
				countLabel.setForeground(OsrsStyle.TEXT);
				countLabel.setText(entry.groupDone + " / " + entry.groupTotal);
				showBar = true;
				barFraction = entry.groupTotal == 0 ? 0 : (double) entry.groupDone / entry.groupTotal;
				return this;
			}

			showBar = false;
			boolean done = entry.count > 0;
			setBackground(OsrsStyle.WELL);
			setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 8));
			nameLabel.setIcon(done ? CHECK_ICON : NO_CHECK_ICON);
			nameLabel.setText(entry.name);
			nameLabel.setForeground(done ? DONE_COLOR : TODO_COLOR);
			if (showLoot)
			{
				countLabel.setForeground(OsrsStyle.ORANGE);
				countLabel.setText(entry.loot > 0 ? shortGp(entry.loot) : "");
			}
			else
			{
				countLabel.setForeground(OsrsStyle.TEXT);
				countLabel.setText(done ? String.valueOf(entry.count) : "");
			}
			return this;
		}
	}

	/** A small gold triangle: pointing down when the section is open, right when it is closed. */
	/** The small buttons' pixel-art icons, from the plugin's pictures; faded grey when the button is off. */
	static final class GridIcon implements Icon
	{
		private static final int SIZE = 24;
		private final java.awt.image.BufferedImage image;
		private final java.awt.image.BufferedImage offImage;

		GridIcon(String kind)
		{
			image = ImageUtil.loadImageResource(MonsterLogPanel.class, "monsterlog_btn_" + kind + ".png");
			offImage = ImageUtil.alphaOffset(ImageUtil.grayscaleImage(image), 0.5f);
		}

		@Override
		public int getIconWidth()
		{
			return SIZE;
		}

		@Override
		public int getIconHeight()
		{
			return SIZE;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			g.drawImage(c.isEnabled() ? image : offImage, x, y, null);
		}
	}

	static final class HintArrowIcon implements javax.swing.Icon
	{
		private static final int SIZE = 14;
		private final boolean open;

		HintArrowIcon(boolean open)
		{
			this.open = open;
		}

		@Override
		public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y)
		{
			java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
			g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(new Color(0, 0, 0, 90));
			g2.fillRoundRect(x, y, SIZE, SIZE, 4, 4);
			g2.setColor(new Color(255, 200, 60));
			int[] xs;
			int[] ys;

			if (open)
			{
				xs = new int[]{x + 3, x + SIZE - 3, x + SIZE / 2};
				ys = new int[]{y + 4, y + 4, y + SIZE - 4};
			}
			else
			{
				xs = new int[]{x + 4, x + 4, x + SIZE - 4};
				ys = new int[]{y + 3, y + SIZE - 3, y + SIZE / 2};
			}

			g2.fillPolygon(xs, ys, 3);
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return SIZE;
		}

		@Override
		public int getIconHeight()
		{
			return SIZE;
		}
	}
}
