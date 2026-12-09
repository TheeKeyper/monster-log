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
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.LinkBrowser;

class MonsterLogPanel extends PluginPanel
{
	private static final Color DONE_COLOR = new Color(120, 220, 120);
	private static final Color TODO_COLOR = new Color(220, 100, 100);

	private static final String FILTER_ALL = "All";
	private static final String FILTER_DONE = "Done";
	private static final String FILTER_TODO = "To do";
	private static final String SORT_AZ = "Sort: A to Z";
	private static final String SORT_KILLS = "Sort: Most";
	private static final String SORT_LEAST = "Sort: Least";
	private static final String SORT_RECENT = "Sort: Recent";
	private static final int RECENT_COUNT = 20;

	private static final String OTHER = "Other";

	// A to Z, then Other (names that don't start with a letter).
	private static final List<String> GROUP_KEYS = new ArrayList<>();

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

	private final JLabel summaryLabel = new JLabel();
	private final ProgressBar summaryBar = new ProgressBar();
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

	private final JButton addButton = new JButton("Add monster");
	private final JButton trophyButton = new JButton("Trophy case");
	private final JButton settingsButton = new JButton("Settings");
	private final JButton moreButton = new JButton("More...");

	// Under the More... button.
	private final JPopupMenu moreMenu = new JPopupMenu();
	private final JMenuItem refreshItem = new JMenuItem("Refresh list");
	private final JMenuItem exportItem = new JMenuItem("Export log");
	private final JMenuItem importItem = new JMenuItem("Import log");

	// The rank trophy in the top right, and the pop-up window that shows every trophy.
	private final RankCorner rankCorner = new RankCorner(this::showTrophyCase);
	private TrophyCaseWindow trophyCase;
	private OverviewWindow overview;
	private int rankReached = 0;
	private int rankDone = 0;
	private int rankTotal = 0;
	private final JButton expandAllButton = new JButton("Expand all");
	private final JButton collapseAllButton = new JButton("Collapse all");
	private boolean loggedIn = false;

	// One shared right-click menu for every row.
	private final JPopupMenu rowMenu = new JPopupMenu();
	private final JMenuItem toggleKilledItem = new JMenuItem();
	private final JMenuItem wikiItem = new JMenuItem("Open wiki page");
	private String menuTarget;

	private Set<String> masterList;
	private Map<String, Integer> killCounts;
	// When each monster first turned green; used by "20 most recent".
	private Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	MonsterLogPanel(MonsterLogPlugin plugin)
	{
		super(false);
		this.plugin = plugin;

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel header = new JPanel(new BorderLayout(0, 5));
		header.setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		summaryLabel.setForeground(Color.WHITE);
		summaryLabel.setHorizontalAlignment(SwingConstants.LEFT);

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
			collapseAllButton.setEnabled(grouped);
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

		addButton.addActionListener(e -> promptAdd());

		refreshItem.setToolTipText("Check the monster list sources for new entries. Never removes anything.");
		refreshItem.addActionListener(e -> plugin.refreshMasterList());
		exportItem.setToolTipText("Save a backup copy of your log to a file");
		exportItem.addActionListener(e -> promptExport());
		importItem.setToolTipText("Merge a backup file into your log. Nothing is removed.");
		importItem.addActionListener(e -> promptImport());
		moreMenu.add(refreshItem);
		moreMenu.add(exportItem);
		moreMenu.add(importItem);

		moreButton.setToolTipText("Refresh the list, export or import your log");
		moreButton.addActionListener(e ->
		{
			moreMenu.setPopupSize(Math.max(moreButton.getWidth(), moreMenu.getPreferredSize().width),
				moreMenu.getPreferredSize().height);
			moreMenu.show(moreButton, 0, moreButton.getHeight());
		});

		trophyButton.setToolTipText("See every trophy rank and what each one needs");
		trophyButton.addActionListener(e -> showTrophyCase());
		settingsButton.setToolTipText("Where to find this plugin's settings");
		settingsButton.addActionListener(e -> showSettingsHelp());

		expandAllButton.addActionListener(e -> setAllGroups(true));
		collapseAllButton.addActionListener(e -> setAllGroups(false));

		for (JButton button : new JButton[]{addButton, trophyButton, moreButton,
			expandAllButton, collapseAllButton, settingsButton})
		{
			compact(button);
		}

		JPanel buttonGrid = new JPanel(new GridLayout(0, 2, 6, 6));
		buttonGrid.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttonGrid.add(expandAllButton);
		buttonGrid.add(collapseAllButton);
		buttonGrid.add(addButton);
		buttonGrid.add(trophyButton);
		buttonGrid.add(settingsButton);
		buttonGrid.add(moreButton);

		JPanel buttons = new JPanel(new BorderLayout(0, 6));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		buttons.add(buttonGrid, BorderLayout.NORTH);

		JLabel hint = new JLabel("- Right-click a monster to edit it");
		hint.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		JLabel hint1b = new JLabel("or look it up on the wiki");
		hint1b.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		// Line up the second line under the words, not under the hyphen.
		hint1b.setBorder(BorderFactory.createEmptyBorder(0, hint.getFontMetrics(hint.getFont()).stringWidth("- "), 0, 0));
		JLabel hint2 = new JLabel("- Click a letter to open or close it");
		hint2.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		JPanel hintBox = new JPanel(new GridLayout(0, 1, 0, 2));
		hintBox.setBackground(ColorScheme.DARK_GRAY_COLOR);
		hintBox.add(hint);
		hintBox.add(hint1b);
		hintBox.add(hint2);

		JPanel south = new JPanel(new BorderLayout(0, 6));
		south.setBackground(ColorScheme.DARK_GRAY_COLOR);
		south.add(buttons, BorderLayout.NORTH);
		south.add(hintBox, BorderLayout.SOUTH);

		JPanel summaryBox = new JPanel(new BorderLayout(0, 4));
		summaryBox.setBackground(ColorScheme.DARK_GRAY_COLOR);
		summaryBox.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
		summaryBox.add(summaryLabel, BorderLayout.NORTH);
		summaryBox.add(summaryBar, BorderLayout.SOUTH);

		// The plugin's logo on the left, the rank trophy on the right, and the name
		// centered in the space between them.
		// If the space is too narrow the name shrinks a little instead of being cut off with "...".
		JLabel titleLabel = new JLabel("Monster Log", SwingConstants.CENTER)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
				Font font = getFont();
				FontMetrics metrics = getFontMetrics(font);

				while (metrics.stringWidth(getText()) > getWidth() && font.getSize2D() > 11f)
				{
					font = font.deriveFont(font.getSize2D() - 1f);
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
		titleLabel.setForeground(Color.WHITE);
		titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 20f));
		JLabel logoLabel = new JLabel();
		java.net.URL logoUrl = MonsterLogPanel.class.getResource("monsterlog_logo.png");

		if (logoUrl != null)
		{
			logoLabel.setIcon(new ImageIcon(logoUrl));
		}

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

		JPanel titleRow = new JPanel(new BorderLayout(4, 0));
		titleRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		titleRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
		titleRow.add(logoLabel, BorderLayout.WEST);
		titleRow.add(titleLabel, BorderLayout.CENTER);
		titleRow.add(rankCorner, BorderLayout.EAST);

		JPanel top = new JPanel(new BorderLayout());
		top.setBackground(ColorScheme.DARK_GRAY_COLOR);
		top.add(titleRow, BorderLayout.NORTH);
		top.add(summaryBox, BorderLayout.CENTER);

		header.add(top, BorderLayout.NORTH);
		header.add(filters, BorderLayout.CENTER);
		header.add(south, BorderLayout.SOUTH);

		toggleKilledItem.addActionListener(e ->
		{
			if (menuTarget == null)
			{
				return;
			}

			boolean killed = killCounts != null && killCounts.containsKey(menuTarget);

			if (!killed)
			{
				plugin.setKillCount(menuTarget, 1);
				return;
			}

			int result = JOptionPane.showConfirmDialog(this,
				"Reset kills for " + menuTarget + "? It goes back to red.",
				"Reset kills",
				JOptionPane.YES_NO_OPTION);

			if (result == JOptionPane.YES_OPTION)
			{
				plugin.setKillCount(menuTarget, 0);
			}
		});

		JMenuItem countItem = new JMenuItem("Set kill count...");
		countItem.addActionListener(e -> promptKillCount());

		wikiItem.addActionListener(e -> openWiki());

		JMenuItem removeItem = new JMenuItem("Remove from list");
		removeItem.addActionListener(e -> promptRemove());

		rowMenu.add(toggleKilledItem);
		rowMenu.add(wikiItem);
		rowMenu.add(countItem);
		rowMenu.add(removeItem);

		list.setCellRenderer(new EntryRenderer());
		list.setFixedCellHeight(26);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setBackground(ColorScheme.DARK_GRAY_COLOR);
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
		scrollPane.setBorder(BorderFactory.createEmptyBorder());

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

		add(header, BorderLayout.NORTH);
		add(center, BorderLayout.CENTER);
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
	}

	void setRefreshing(boolean refreshing)
	{
		refreshItem.setEnabled(!refreshing);
		refreshItem.setText(refreshing ? "Refreshing..." : "Refresh list");
	}

	/** Shows or hides the rank trophy in the top right (the "Show rank trophy in panel" setting). */
	void setRankVisible(boolean visible)
	{
		rankCorner.setVisible(visible);
		revalidate();
		repaint();
	}

	/** Updates the rank trophy and the Trophy case window. */
	void setRank(int rank, int done, int total)
	{
		rankReached = Rank.clamp(rank);
		rankDone = done;
		rankTotal = total;
		rankCorner.setRank(rankReached);

		if (trophyCase != null)
		{
			trophyCase.update(rankReached, rankDone, rankTotal);
		}

		if (overview != null)
		{
			overview.update(rankReached, rankDone, rankTotal, killCounts);
		}
	}

	/** Closes the Trophy case window when the plugin is turned off. */
	void closeWindows()
	{
		if (trophyCase != null)
		{
			trophyCase.dispose();
			trophyCase = null;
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
			overview = new OverviewWindow(SwingUtilities.getWindowAncestor(this));
		}

		overview.update(rankReached, rankDone, rankTotal, killCounts);

		if (!overview.isVisible())
		{
			overview.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
		}

		overview.setVisible(true);
		overview.toFront();
	}

	private void showTrophyCase()
	{
		if (trophyCase == null)
		{
			trophyCase = new TrophyCaseWindow(SwingUtilities.getWindowAncestor(this), plugin::resetRank);
		}

		trophyCase.update(rankReached, rankDone, rankTotal);

		if (!trophyCase.isVisible())
		{
			trophyCase.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this));
		}

		trophyCase.setVisible(true);
		trophyCase.toFront();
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
		addButton.setEnabled(loggedIn);
		exportItem.setEnabled(loggedIn);
		importItem.setEnabled(loggedIn);
	}

	/** Shows a note when downloads are turned off in the settings. */
	void setDownloadsOff(boolean off)
	{
		if (off)
		{
			problemLabel.setText("<html><body style='width: 160px'>Monster list downloads are off. Turn on 'Download monster list' in the plugin settings to get new monsters.</body></html>");
		}

		retryButton.setVisible(!off);
		problemBox.setVisible(off);
		problemBox.revalidate();
	}

	/** RuneLite doesn't let a plugin open its own settings, so this says where they are. */
	private void showSettingsHelp()
	{
		JOptionPane.showMessageDialog(this,
			"<html><body style='width: 220px'>Monster Log's settings are in RuneLite's own settings:"
				+ "<ol style='margin-top: 4px; margin-bottom: 0px'>"
				+ "<li>Click the wrench icon on the right side of RuneLite.</li>"
				+ "<li>Type \"Monster Log\" in the search box.</li>"
				+ "<li>Click the little gear next to Monster Log.</li>"
				+ "</ol></body></html>",
			"Settings", JOptionPane.INFORMATION_MESSAGE);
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

		if (file.exists() && JOptionPane.showConfirmDialog(this,
			file.getFileName() + " already exists. Replace it?", "Export log",
			JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
		{
			return;
		}

		try
		{
			plugin.exportLog(file);
			JOptionPane.showMessageDialog(this, "Log exported.", "Export log", JOptionPane.INFORMATION_MESSAGE);
		}
		catch (IOException ex)
		{
			JOptionPane.showMessageDialog(this, "Couldn't write that file: " + ex.getMessage(),
				"Export log", JOptionPane.ERROR_MESSAGE);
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

		int result = JOptionPane.showConfirmDialog(this,
			"Merge this file into your log? Nothing is removed, and the higher kill count wins.",
			"Import log", JOptionPane.YES_NO_OPTION);

		if (result != JOptionPane.YES_OPTION)
		{
			return;
		}

		try
		{
			plugin.importLog(chosen.get(0));
		}
		catch (IOException | JsonParseException ex)
		{
			JOptionPane.showMessageDialog(this, "Couldn't read that file as a Monster Log backup.",
				"Import log", JOptionPane.ERROR_MESSAGE);
		}
	}

	private void promptAdd()
	{
		String input = JOptionPane.showInputDialog(this,
			"Monster or NPC name:", "Add monster", JOptionPane.PLAIN_MESSAGE);

		if (input != null && !input.trim().isEmpty())
		{
			plugin.addMonster(input.trim());
		}
	}

	private void promptKillCount()
	{
		if (menuTarget == null)
		{
			return;
		}

		int current = killCounts == null ? 0 : killCounts.getOrDefault(menuTarget, 0);

		String input = (String) JOptionPane.showInputDialog(this,
			"Kill count for " + menuTarget + " (0 = not done):",
			"Set kill count", JOptionPane.PLAIN_MESSAGE, null, null, String.valueOf(current));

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
			JOptionPane.showMessageDialog(this, "Enter a whole number.", "Set kill count",
				JOptionPane.WARNING_MESSAGE);
		}
	}

	private void promptRemove()
	{
		if (menuTarget == null)
		{
			return;
		}

		int result = JOptionPane.showConfirmDialog(this,
			"Remove " + menuTarget + " from the list? Its kill count is erased too, "
				+ "and refreshes won't add it back. Use Add monster to restore it.",
			"Remove from list",
			JOptionPane.YES_NO_OPTION);

		if (result == JOptionPane.YES_OPTION)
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
			summaryLabel.setText("Log in to use your Monster Log");
			summaryBar.setFraction(0);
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
			groups.get(group).add(new Entry(name, count == null ? 0 : count));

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

				if (open)
				{
					shown.addAll(group);
				}
			}
		}

		model.setItems(shown);

		int total = allNames.size();
		NumberFormat format = NumberFormat.getIntegerInstance();
		String percent = total == 0 ? "0%" : String.format("%.1f%%", 100.0 * doneCount / total);
		summaryLabel.setText(format.format(doneCount) + " / " + format.format(total) + " done (" + percent + ")");
		summaryBar.setFraction(total == 0 ? 0 : (double) doneCount / total);
	}

	/** A to Z are 0 to 25. Anything that doesn't start with a letter goes last, in Other. */
	private static int groupIndex(String name)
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

		menuTarget = model.getElementAt(index).name;
		boolean killed = killCounts != null && killCounts.containsKey(menuTarget);
		toggleKilledItem.setText(killed ? "Reset kills" : "Mark as done");
		rowMenu.show(list, e.getX(), e.getY());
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
		final boolean header;
		final int groupDone;
		final int groupTotal;
		final boolean open;

		Entry(String name, int count)
		{
			this(name, count, false, 0, 0, false);
		}

		private Entry(String name, int count, boolean header, int groupDone, int groupTotal, boolean open)
		{
			this.name = name;
			this.count = count;
			this.header = header;
			this.groupDone = groupDone;
			this.groupTotal = groupTotal;
			this.open = open;
		}

		static Entry header(String key, int done, int total, boolean open)
		{
			return new Entry(key, 0, true, done, total, open);
		}
	}

	/** A thin bar: red, with green filling in from the left as the fraction grows. */
	static final class ProgressBar extends JPanel
	{
		private double fraction;

		ProgressBar()
		{
			setOpaque(false);
		}

		void setFraction(double fraction)
		{
			this.fraction = Math.max(0, Math.min(1, fraction));
			repaint();
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(1, 4);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(TODO_COLOR);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(DONE_COLOR);
			g.fillRect(0, 0, (int) Math.round(getWidth() * fraction), getHeight());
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
			g2.setColor(Color.WHITE);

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
		// For letter rows: how much of the bar under the row is green (0 to 1).
		private boolean showBar;
		private double barFraction;

		EntryRenderer()
		{
			super(new BorderLayout());
			setOpaque(true);
			setBackground(ColorScheme.DARKER_GRAY_COLOR);
			setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
			countLabel.setForeground(ColorScheme.BRAND_ORANGE);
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

			int barHeight = 3;
			int y = getHeight() - barHeight;
			int greenWidth = (int) Math.round(getWidth() * barFraction);

			g.setColor(TODO_COLOR);
			g.fillRect(0, y, getWidth(), barHeight);
			g.setColor(DONE_COLOR);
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
				setBackground(ColorScheme.MEDIUM_GRAY_COLOR);
				setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
				nameLabel.setIcon(entry.open ? OPEN_ICON : CLOSED_ICON);
				nameLabel.setText(" " + entry.name);
				nameLabel.setForeground(Color.WHITE);
				countLabel.setForeground(Color.WHITE);
				countLabel.setText(entry.groupDone + " / " + entry.groupTotal);
				showBar = true;
				barFraction = entry.groupTotal == 0 ? 0 : (double) entry.groupDone / entry.groupTotal;
				return this;
			}

			showBar = false;
			boolean done = entry.count > 0;
			setBackground(ColorScheme.DARKER_GRAY_COLOR);
			setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 8));
			nameLabel.setIcon(done ? CHECK_ICON : NO_CHECK_ICON);
			nameLabel.setText(entry.name);
			nameLabel.setForeground(done ? DONE_COLOR : TODO_COLOR);
			countLabel.setForeground(ColorScheme.BRAND_ORANGE);
			countLabel.setText(done ? String.valueOf(entry.count) : "");
			return this;
		}
	}
}
