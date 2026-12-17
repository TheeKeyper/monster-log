package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The big Monster Log window, opened from the Monster Log button at the top of the side panel.
 * Letters run down the left side like tabs; on the right the monsters are written on the pages of an open
 * purple book, the same red and green checklist as the side panel. Every letter starts on a new page and the
 * pages turn to go through them. It has the same search, filter, sort, Add monster and right-click actions
 * as the side panel.
 */
final class MonsterLogWindow extends JDialog
{
	private static final Color DONE = new Color(120, 220, 120);

	/** A letter on the left. dim is true when it has nothing to show right now. */
	private static final class Tab
	{
		final String key;
		final int done;
		final int total;
		final boolean dim;
		final int shown;

		Tab(String key, int done, int total, boolean dim, int shown)
		{
			this.key = key;
			this.done = done;
			this.total = total;
			this.dim = dim;
			this.shown = shown;
		}
	}

	/** A monster and its kill count (0 when not killed yet). */
	private static final class Row
	{
		final String name;
		final int count;
		final long loot;

		Row(String name, int count, long loot)
		{
			this.name = name;
			this.count = count;
			this.loot = loot;
		}
	}

	private final MonsterLogPanel panel;
	// The lines of the Quick Guide and Tips. Filled in by fillGuide().
	private final JPanel guideBox = new JPanel(new GridLayout(0, 1, 0, 2));

	private final DefaultListModel<Tab> tabModel = new DefaultListModel<>();
	private final JList<Tab> tabs = new JList<>(tabModel);
	private final MonsterLogBook book;

	private final JLabel summary = new JLabel();
	private final JLabel lootSummary = new JLabel();
	private final MonsterLogPanel.ProgressBar totalBar = new MonsterLogPanel.ProgressBar();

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
	private final JComboBox<String> statusFilter = new JComboBox<>(
		new String[]{MonsterLogPanel.FILTER_ALL, MonsterLogPanel.FILTER_DONE, MonsterLogPanel.FILTER_TODO});
	// In order: A to Z, most kills, least kills, most recent. The window has room for the word "kills".
	private final JComboBox<String> sortChoice = new JComboBox<>(
		new String[]{"Sort: A to Z", "Sort: Most kills", "Sort: Least kills", "Sort: Recent kills"});
	private final JButton addButton = new JButton("Add monster");
	private final JButton refreshButton = new JButton("Refresh list");
	// Open/Close log: wider than its words, so it stands out and doesn't change size between the two.
	private static final String CLOSE_LOG_TEXT = "Close log   (view front cover)";
	private static final String OPEN_LOG_TEXT = "Open log   (view list of monsters/NPCs)";
	private final JButton bookButton = new JButton(CLOSE_LOG_TEXT)
	{
		// Wide enough for the longer of the two labels, so the button doesn't change size when it switches.
		@Override
		public Dimension getPreferredSize()
		{
			Dimension d = super.getPreferredSize();
			java.awt.FontMetrics fm = getFontMetrics(getFont());
			int padding = d.width - fm.stringWidth(getText());
			int widest = Math.max(fm.stringWidth(CLOSE_LOG_TEXT), fm.stringWidth(OPEN_LOG_TEXT));
			return new Dimension(Math.max(padding + widest, 170), d.height);
		}
	};
	// Opens the book by itself 12 seconds after the window appears, unless the player does it first.
	private javax.swing.Timer autoOpen;
	private final JButton firstButton = new JButton("\u00AB First page");
	private final JButton prevButton = new JButton("\u2039 Back");
	private final JButton nextButton = new JButton("Next \u203A");
	private final JButton lastButton = new JButton("Last page \u00BB");
	private final JLabel pageLabel = new JLabel();
	private final JTextField pageField = new JTextField(4);
	private final JButton goButton = new JButton("Go");

	private final List<List<Row>> groups = new ArrayList<>();
	private int selectedGroup = -1;
	private boolean updating = false;
	private int doneNow = 0;
	private int totalNow = 0;

	private Set<String> masterList;
	private Map<String, Integer> killCounts;
	private Map<String, Long> doneAt;
	private Map<String, Long> loot;
	// Loot value per letter, worked out in refresh().
	private long[] groupLoot = new long[0];
	private boolean loggedIn = false;

	MonsterLogWindow(Window owner, MonsterLogPanel panel)
	{
		super(owner, "Death's Monster Log", ModalityType.MODELESS);
		this.panel = panel;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		book = new MonsterLogBook(panel::showRowMenu, this::groupShown);

		for (int i = 0; i < MonsterLogPanel.GROUP_KEYS.size(); i++)
		{
			groups.add(new ArrayList<>());
		}

		JPanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 10));
		content.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

		// Title, overall progress, and the buttons on the right.
		JLabel title = new JLabel("Death's Monster Log");
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 32f));
		summary.setForeground(OsrsStyle.WHITE);
		summary.setFont(summary.getFont().deriveFont(Font.BOLD, 32f));
		lootSummary.setForeground(OsrsStyle.ORANGE);
		lootSummary.setFont(lootSummary.getFont().deriveFont(Font.BOLD, 24f));

		addButton.setToolTipText("Add a monster or NPC that isn't on the list");
		addButton.addActionListener(e -> panel.promptAdd());
		refreshButton.setToolTipText("Check the monster list sources for new entries. Never removes anything.");
		refreshButton.addActionListener(e -> panel.refreshList());
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		buttons.setOpaque(false);
		// Order: refresh, add.
		buttons.add(refreshButton);
		buttons.add(addButton);

		addButton.setFont(addButton.getFont().deriveFont(Font.PLAIN, 16f));
		refreshButton.setFont(refreshButton.getFont().deriveFont(Font.PLAIN, 16f));

		OsrsStyle.styleButtons(buttons, null, 6, 16);

		JPanel titleRow = new JPanel(new BorderLayout(14, 0));
		titleRow.setOpaque(false);
		titleRow.add(title, BorderLayout.WEST);
		// The done count, then the total loot value, lined up on the same baseline.
		FlowLayout countsLayout = new FlowLayout(FlowLayout.LEFT, 24, 0);
		countsLayout.setAlignOnBaseline(true);
		JPanel counts = new JPanel(countsLayout);
		counts.setOpaque(false);
		counts.add(summary);
		counts.add(lootSummary);
		titleRow.add(counts, BorderLayout.CENTER);
		titleRow.add(buttons, BorderLayout.EAST);

		JPanel head = new JPanel(new BorderLayout(0, 6));
		head.setOpaque(false);
		head.add(titleRow, BorderLayout.NORTH);
		head.add(totalBar, BorderLayout.SOUTH);

		// Search, filter and sort, the same as the side panel.
		filterField.setToolTipText("Filter by monster name");
		filterField.setFont(filterField.getFont().deriveFont(Font.PLAIN, 16f));
		OsrsStyle.styleField(filterField);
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
		statusFilter.setToolTipText("Show all, only done, or only to do");
		statusFilter.addActionListener(e -> refresh());
		sortChoice.setToolTipText("A to Z in letters, or one list sorted by most kills, least kills or the 20 most recent entries");
		sortChoice.addActionListener(e -> refresh());

		OsrsStyle.styleCombo(statusFilter);
		statusFilter.setFont(statusFilter.getFont().deriveFont(Font.PLAIN, 16f));
		OsrsStyle.styleCombo(sortChoice);
		sortChoice.setFont(sortChoice.getFont().deriveFont(Font.PLAIN, 16f));

		JPanel combos = new JPanel(new GridLayout(1, 2, 8, 0));
		combos.setOpaque(false);
		combos.add(statusFilter);
		combos.add(sortChoice);
		combos.setPreferredSize(new Dimension(450, 36));

		JPanel controls = new JPanel(new BorderLayout(10, 0));
		controls.setOpaque(false);
		controls.add(filterField, BorderLayout.CENTER);
		controls.add(combos, BorderLayout.EAST);

		JPanel top = new JPanel(new BorderLayout(0, 10));
		top.setOpaque(false);
		top.add(head, BorderLayout.NORTH);
		top.add(controls, BorderLayout.SOUTH);
		content.add(top, BorderLayout.NORTH);

		// Letters down the left.
		tabs.setCellRenderer(new TabRenderer());
		tabs.setFixedCellHeight(37);
		tabs.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		tabs.setBackground(OsrsStyle.WELL);
		tabs.addListSelectionListener(e ->
		{
			if (!e.getValueIsAdjusting() && !updating && tabs.getSelectedIndex() >= 0)
			{
				selectedGroup = tabs.getSelectedIndex();
				book.showGroup(selectedGroup);
			}
		});
		JScrollPane tabScroll = new JScrollPane(tabs,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		tabScroll.setBorder(OsrsStyle.sunken());
		tabScroll.getViewport().setBackground(OsrsStyle.WELL);
		tabScroll.setPreferredSize(new Dimension(230, 100));

		// The arrow keys turn the pages, except while typing in the search box. The letter list leaves them alone.
		tabs.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "none");
		tabs.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "none");
		bindKey(KeyEvent.VK_LEFT, "turnBack", book::previous);
		bindKey(KeyEvent.VK_PAGE_UP, "turnBack", book::previous);
		bindKey(KeyEvent.VK_RIGHT, "turnForward", book::next);
		bindKey(KeyEvent.VK_PAGE_DOWN, "turnForward", book::next);

		JPanel right = new JPanel(new BorderLayout());
		right.setOpaque(false);
		right.add(book, BorderLayout.CENTER);

		JPanel middle = new JPanel(new BorderLayout(12, 0));
		middle.setOpaque(false);
		// The letters, with the Quick Guide and Tips under them, the same as the side panel's.
		JPanel leftSide = new JPanel(new BorderLayout(0, 10));
		leftSide.setOpaque(false);
		leftSide.add(tabScroll, BorderLayout.CENTER);
		leftSide.add(guide(), BorderLayout.SOUTH);
		middle.add(leftSide, BorderLayout.WEST);
		middle.add(right, BorderLayout.CENTER);
		content.add(middle, BorderLayout.CENTER);

		// Page buttons under the book, the same as the Trading cards window.
		JPanel nav = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
		nav.setOpaque(false);
		pageLabel.setForeground(Color.WHITE);
		pageLabel.setFont(pageLabel.getFont().deriveFont(Font.BOLD, 16f));
		JLabel goLabel = new JLabel("  Go to page or letter");
		goLabel.setForeground(OsrsStyle.TEXT);
		goLabel.setFont(goLabel.getFont().deriveFont(Font.PLAIN, 16f));
		pageField.setFont(pageField.getFont().deriveFont(Font.PLAIN, 16f));
		pageField.setToolTipText("Type a page number or a letter, then press Enter or Go");
		nav.add(firstButton);
		nav.add(prevButton);
		nav.add(pageLabel);
		nav.add(nextButton);
		nav.add(lastButton);
		nav.add(goLabel);
		nav.add(pageField);
		nav.add(goButton);
		nav.add(new JLabel("   "));
		nav.add(bookButton);

		for (JButton b : new JButton[] {firstButton, prevButton, nextButton, lastButton, goButton, bookButton})
		{
			b.setFont(b.getFont().deriveFont(Font.PLAIN, 16f));
		}

		OsrsStyle.styleButtons(nav, null);
		OsrsStyle.styleField(pageField);

		for (JButton b : new JButton[] {firstButton, prevButton, nextButton, lastButton, goButton, bookButton})
		{
			// Extra padding (not a fixed size), so the button still grows when its text changes.
			b.setBorder(BorderFactory.createCompoundBorder(b.getBorder(), BorderFactory.createEmptyBorder(6, 10, 6, 10)));
		}

		firstButton.addActionListener(e -> book.first());
		prevButton.addActionListener(e -> book.previous());
		nextButton.addActionListener(e -> book.next());
		lastButton.addActionListener(e -> book.last());
		goButton.addActionListener(e -> goToTyped());
		pageField.addActionListener(e -> goToTyped());
		bookButton.setToolTipText("Close or open the book");
		bookButton.addActionListener(e ->
		{
			// Choosing by hand cancels the automatic opening.
			if (autoOpen != null)
			{
				autoOpen.stop();
			}

			book.toggleOpen();
		});
		book.setOnChange(this::refreshNav);
		refreshNav();
		content.add(nav, BorderLayout.SOUTH);

		setContentPane(content);

		int screenHeight = java.awt.Toolkit.getDefaultToolkit().getScreenSize().height;
		int screenWidth = java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
		setSize(Math.min(1250, screenWidth - 40), Math.min(920, screenHeight - 60));
		setMinimumSize(new Dimension(Math.min(640, screenWidth - 40), Math.min(460, screenHeight - 60)));
	}

	private void bindKey(int key, String name, Runnable action)
	{
		getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
		getRootPane().getActionMap().put(name, new AbstractAction()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				action.run();
			}
		});
	}

	/** Every time the window is opened, the book starts shut, then opens by itself after 12 seconds (or sooner with the button). */
	@Override
	public void setVisible(boolean visible)
	{
		boolean opening = visible && !isVisible();

		if (autoOpen != null)
		{
			autoOpen.stop();
		}

		if (opening)
		{
			book.setClosedNow();
		}

		super.setVisible(visible);

		if (opening)
		{
			autoOpen = new javax.swing.Timer(12000, e ->
			{
				if (isVisible() && book.isClosed())
				{
					book.open();
				}
			});
			autoOpen.setRepeats(false);
			autoOpen.start();
		}
	}

	/** Quick Guide and Tips: a few short hints that fold away under their title. */
	private JPanel guide()
	{
		JPanel box = guideBox;
		box.setOpaque(false);
		fillGuide();

		JLabel title = new JLabel("Quick Guide and Tips");
		title.setIcon(new MonsterLogPanel.HintArrowIcon(false));
		title.setIconTextGap(8);
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
		title.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
		title.setToolTipText("Click to show or hide");
		title.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));

		JPanel section = new JPanel(new BorderLayout());
		section.setBackground(OsrsStyle.WELL);
		section.setBorder(BorderFactory.createCompoundBorder(OsrsStyle.sunken(), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
		section.add(title, BorderLayout.NORTH);
		section.add(box, BorderLayout.CENTER);
		box.setVisible(false); // closed until the player clicks the title

		title.addMouseListener(new java.awt.event.MouseAdapter()
		{
			@Override
			public void mouseClicked(java.awt.event.MouseEvent e)
			{
				boolean show = !box.isVisible();
				box.setVisible(show);
				title.setIcon(new MonsterLogPanel.HintArrowIcon(show));
				section.revalidate();
				section.repaint();
			}
		});

		return section;
	}

	/** The Quick Guide's lines, without the tips for anything that is hidden in the settings. */
	void fillGuide()
	{
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[]{"- Right-click a monster/NPC to", "0"});

		if (panel.cardsHidden())
		{
			lines.add(new String[]{"look it up on the wiki or edit it", "1"});
		}
		else
		{
			lines.add(new String[]{"look it up on the wiki, view its", "1"});
			lines.add(new String[]{"trading card or edit it", "1"});
		}

		lines.add(new String[]{"- Click a letter to turn to it", "0"});
		lines.add(new String[]{"- Turn pages with the arrows, the", "0"});
		lines.add(new String[]{"mouse wheel or arrow keys", "1"});
		lines.addAll(panel.sharedHints());

		Font plain = new JLabel().getFont().deriveFont(Font.PLAIN, 16f);
		int dash = new JLabel().getFontMetrics(plain).stringWidth("- ");
		guideBox.removeAll();

		for (String[] line : lines)
		{
			JLabel label = new JLabel(line[0]);
			label.setFont(plain);
			label.setForeground(OsrsStyle.TEXT);
			label.setBorder(BorderFactory.createEmptyBorder("1".equals(line[1]) ? 0 : 4, "1".equals(line[1]) ? dash : 0, 0, 0));
			guideBox.add(label);
		}

		guideBox.revalidate();
		guideBox.repaint();
	}

	/** The page buttons and the words between them follow the book. */
	private void refreshNav()
	{
		boolean closed = !book.isSettledOpen();
		pageLabel.setText(closed ? (book.isClosed() ? "Book closed" : "") : book.pageText());
		bookButton.setEnabled(!book.swinging());
		bookButton.setText(book.isClosed() ? OPEN_LOG_TEXT : CLOSE_LOG_TEXT);
		firstButton.setEnabled(!closed && book.canGoBack());
		prevButton.setEnabled(!closed && book.canGoBack());
		nextButton.setEnabled(!closed && book.canGoForward());
		lastButton.setEnabled(!closed && book.canGoForward());
		goButton.setEnabled(!closed);
		pageField.setEnabled(!closed);
	}

	/** Goes to the page number typed in the box, or to a letter's first page. */
	private void goToTyped()
	{
		String text = pageField.getText() == null ? "" : pageField.getText().trim();

		if (text.isEmpty())
		{
			return;
		}

		boolean found;

		try
		{
			book.goToPage(Integer.parseInt(text));
			found = true;
		}
		catch (NumberFormatException e)
		{
			found = book.goToLetter(text);
		}

		// Empty the box once there; a letter that isn't in the book stays so it can be fixed.
		if (found)
		{
			pageField.setText("");
		}
	}

	/** The book turned to a letter: mark it in the list on the left. */
	private void groupShown(int group)
	{
		if (group < 0 || group >= tabModel.size() || group == tabs.getSelectedIndex())
		{
			return;
		}

		updating = true;
		selectedGroup = group;
		tabs.setSelectedIndex(group);
		tabs.ensureIndexIsVisible(group);
		updating = false;
	}

	/** Same as the side panel's button: greyed out while the list is being checked. */
	void setRefreshing(boolean refreshing)
	{
		refreshButton.setEnabled(!refreshing);
		refreshButton.setText(refreshing ? "Refreshing..." : "Refresh list");
	}

	/** Refreshes everything from the current list and kill counts. Call on the Swing thread. */
	void setData(Set<String> masterList, Map<String, Integer> killCounts, boolean loggedIn, Map<String, Long> doneAt,
		Map<String, Long> loot)
	{
		this.masterList = masterList;
		this.killCounts = killCounts;
		this.loggedIn = loggedIn;
		this.doneAt = doneAt;
		this.loot = loot;
		refresh();
	}

	private String searchText()
	{
		return filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase();
	}

	private boolean flatMode()
	{
		return sortChoice.getSelectedIndex() > 0;
	}

	private void refresh()
	{
		int n = groups.size();
		int[] realDone = new int[n];
		int[] realTotal = new int[n];
		groupLoot = new long[n];
		long allLoot = 0;

		for (List<Row> group : groups)
		{
			group.clear();
		}

		String text = searchText();
		String status = (String) statusFilter.getSelectedItem();
		int done = 0;
		int total = 0;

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
				boolean isDone = count != null;
				int g = MonsterLogPanel.groupIndex(name);
				Long gpValue = loot == null ? null : loot.get(name);
				long lootValue = gpValue == null ? 0 : gpValue;
				realTotal[g]++;
				total++;
				groupLoot[g] += lootValue;
				allLoot += lootValue;

				if (isDone)
				{
					realDone[g]++;
					done++;
				}

				if (MonsterLogPanel.FILTER_DONE.equals(status) && !isDone)
				{
					continue;
				}

				if (MonsterLogPanel.FILTER_TODO.equals(status) && isDone)
				{
					continue;
				}

				if (!text.isEmpty() && !name.toLowerCase().contains(text))
				{
					continue;
				}

				groups.get(g).add(new Row(name, count == null ? 0 : count, lootValue));
			}
		}

		NumberFormat nf = NumberFormat.getIntegerInstance();
		summary.setText(!loggedIn ? "Log in to use your Monster Log"
			: nf.format(done) + " / " + nf.format(total) + " done" + (total == 0 ? "" : String.format(" (%.1f%%)", 100.0 * done / total)));
		totalBar.setFraction(total == 0 ? 0 : (double) done / total);
		lootSummary.setText(!loggedIn ? "" : "Total loot value  " + MonsterLogPanel.gp(allLoot));
		doneNow = done;
		totalNow = total;

		boolean flat = flatMode();
		boolean filtering = !text.isEmpty() || !MonsterLogPanel.FILTER_ALL.equals(status);

		updating = true;
		tabModel.clear();

		for (int i = 0; i < n; i++)
		{
			boolean dim = flat || realTotal[i] == 0 || (filtering && groups.get(i).isEmpty());
			tabModel.addElement(new Tab(MonsterLogPanel.GROUP_KEYS.get(i), realDone[i], realTotal[i], dim, groups.get(i).size()));
		}

		if (selectedGroup < 0 || selectedGroup >= n)
		{
			selectedGroup = 0;

			for (int i = 0; i < n; i++)
			{
				if (realTotal[i] > 0)
				{
					selectedGroup = i;
					break;
				}
			}
		}

		tabs.setSelectedIndex(selectedGroup);
		updating = false;
		tabs.setEnabled(!flat);
		book.setSections(flat ? flatSections() : letterSections(filtering));
	}

	private static List<MonsterLogBook.Entry> entries(List<Row> rows)
	{
		List<MonsterLogBook.Entry> out = new ArrayList<>(rows.size());

		for (Row row : rows)
		{
			out.add(new MonsterLogBook.Entry(row.name, row.count, row.loot));
		}

		return out;
	}

	/** One section of pages per letter that has something to show. */
	private List<MonsterLogBook.Section> letterSections(boolean filtering)
	{
		List<MonsterLogBook.Section> out = new ArrayList<>();

		for (int i = 0; i < groups.size(); i++)
		{
			Tab tab = tabModel.getElementAt(i);
			List<Row> group = groups.get(i);

			if (tab.total == 0 || (filtering && group.isEmpty()))
			{
				continue;
			}

			String count = filtering ? tab.shown + " shown" : tab.done + " / " + tab.total + " done";

			if (!filtering && groupLoot[i] > 0)
			{
				count += "   -   Loot value " + MonsterLogPanel.gp(groupLoot[i]);
			}
			out.add(new MonsterLogBook.Section(i, tab.key, count, (double) tab.done / tab.total, entries(group)));
		}

		if (out.isEmpty())
		{
			out.add(new MonsterLogBook.Section(-1, loggedIn ? "Nothing found" : "Log in", "", 0, new ArrayList<>()));
		}

		return out;
	}

	/** One list instead of letters: most kills, fewest kills or the newest entries. */
	private List<MonsterLogBook.Section> flatSections()
	{
		List<Row> flat = new ArrayList<>();

		for (List<Row> group : groups)
		{
			flat.addAll(group);
		}

		int sort = sortChoice.getSelectedIndex();
		String heading;

		if (sort == 1)
		{
			heading = "Most kills";
			flat.sort((a, b) -> a.count != b.count ? Integer.compare(b.count, a.count) : a.name.compareToIgnoreCase(b.name));
		}
		else if (sort == 2)
		{
			heading = "Fewest kills";
			flat.sort((a, b) ->
			{
				if ((a.count == 0) != (b.count == 0))
				{
					return a.count == 0 ? 1 : -1;
				}

				return a.count != b.count ? Integer.compare(a.count, b.count) : a.name.compareToIgnoreCase(b.name);
			});
		}
		else
		{
			heading = "Most recent";
			Map<String, Long> when = doneAt;
			flat.removeIf(r -> when == null || !when.containsKey(r.name));
			flat.sort((a, b) ->
			{
				int byTime = Long.compare(when.get(b.name), when.get(a.name));
				return byTime != 0 ? byTime : a.name.compareToIgnoreCase(b.name);
			});

			if (flat.size() > MonsterLogPanel.RECENT_COUNT)
			{
				flat = new ArrayList<>(flat.subList(0, MonsterLogPanel.RECENT_COUNT));
			}
		}

		List<MonsterLogBook.Section> out = new ArrayList<>();
		out.add(new MonsterLogBook.Section(-1, heading, flat.size() + " shown", totalNow == 0 ? 0 : (double) doneNow / totalNow, entries(flat)));
		return out;
	}

	/** A letter on the left: its name, and how many of its monsters are done. */
	private static final class TabRenderer extends JPanel implements ListCellRenderer<Tab>
	{
		private final JLabel keyLabel = new JLabel();
		private final JLabel countLabel = new JLabel();
		private Tab current;

		TabRenderer()
		{
			super(new BorderLayout());
			setOpaque(true);
			// Extra room at the bottom for the little progress bar.
			setBorder(BorderFactory.createEmptyBorder(2, 14, 9, 14));
			keyLabel.setFont(keyLabel.getFont().deriveFont(Font.BOLD, 16f));
			countLabel.setFont(countLabel.getFont().deriveFont(Font.PLAIN, 16f));
			add(keyLabel, BorderLayout.WEST);
			add(countLabel, BorderLayout.EAST);
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Tab> list, Tab tab, int index,
			boolean selected, boolean focus)
		{
			current = tab;
			boolean empty = tab.total == 0;
			boolean complete = !empty && tab.done == tab.total;
			boolean active = selected && !tab.dim;
			setBackground(active ? OsrsStyle.BUTTON_HOVER : OsrsStyle.WELL);
			keyLabel.setText(tab.key);
			keyLabel.setForeground(tab.dim ? OsrsStyle.TEXT_OFF : complete ? DONE : active ? OsrsStyle.ORANGE : OsrsStyle.WHITE);
			countLabel.setText(empty ? "" : tab.done + "/" + tab.total);
			countLabel.setForeground(tab.dim ? OsrsStyle.TEXT_OFF : complete ? DONE : OsrsStyle.TEXT);
			return this;
		}

		@Override
		public void paint(Graphics g)
		{
			super.paint(g);

			// A thin red and green bar under the letter, like the side panel has.
			if (current != null && current.total > 0 && !current.dim)
			{
				int x = 14;
				int w = getWidth() - 28;
				int y = getHeight() - 8;
				g.setColor(OsrsStyle.OUTLINE);
				g.fillRect(x, y, w, 6);
				g.setColor(new Color(220, 100, 100));
				g.fillRect(x + 1, y + 1, w - 2, 4);
				g.setColor(new Color(120, 220, 120));
				g.fillRect(x + 1, y + 1, (int) Math.round((w - 2) * (double) current.done / current.total), 4);
			}

			g.setColor(OsrsStyle.OUTLINE);
			g.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
		}
	}
}
