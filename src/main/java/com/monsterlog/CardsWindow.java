package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Window;

/** Your trading cards: points, Draw, Trade, and your cards in a card book. */
final class CardsWindow extends JDialog
{
	private static final Color GOLD = new Color(226, 180, 60);

	private final MonsterLogPlugin plugin;
	private final JLabel pointsLabel = new JLabel();
	private final JLabel noteLabel = new JLabel();
	private final JLabel poolLabel = new JLabel();
	private final JLabel collectedLabel = new JLabel("", JLabel.RIGHT);
	private final JLabel possibleLabel = new JLabel("", JLabel.RIGHT);
	private final JButton rollButton = new JButton("Draw a random card");
	private final JButton rollNamedButton = new JButton("Draw by name");
	private final JButton exchangeButton = new JButton("Trade for a random card");
	private final JButton exchangeNamedButton = new JButton("Trade by name");
	private final CardBookPanel book;
	private final JButton firstButton = new JButton("\u00AB First page");
	private final JButton prevButton = new JButton("\u2039 Back");
	private final JButton nextButton = new JButton("Next \u203A");
	private final JButton lastButton = new JButton("Last page \u00BB");
	private final JLabel pageLabel = new JLabel();
	private final javax.swing.JTextField pageField = new javax.swing.JTextField(4);
	private final JButton goButton = new JButton("Go");
	// Opens the binder by itself 12 seconds after the window appears, unless the player does it first.
	private javax.swing.Timer autoOpen;
	private static final String CLOSE_LOG_TEXT = "Close log   (view front cover)";
	private static final String OPEN_LOG_TEXT = "Open log   (view cards)";
	private final JButton closeButton = new JButton(CLOSE_LOG_TEXT)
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
	private final JPanel exchangeBar = new JPanel(new BorderLayout(8, 0));
	private final JLabel exchangeText = new JLabel();
	private final JButton confirmButton = new JButton("Trade");
	private final JButton cancelButton = new JButton("Cancel");

	private static final String[] SORTS = {
		"Name (A to Z)", "Name (Z to A)", "Combat level (high to low)", "Combat level (low to high)",
		"Kills (most first)", "Hitpoints (high to low)", "Max hit (high to low)"
	};
	private final JComboBox<String> sortBox = new JComboBox<>(SORTS);
	private int refreshes = 0;

	private boolean exchanging = false;
	// Whether the trade under way is for a card chosen by name, not a random one.
	private boolean exchangingByName = false;
	private String selected = null;

	CardsWindow(Window owner, MonsterLogPlugin plugin)
	{
		super(owner, "Trading cards", ModalityType.MODELESS);
		this.plugin = plugin;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		book = new CardBookPanel(plugin, new CardBookPanel.Listener()
		{
			@Override
			public void cardClicked(String name)
			{
				if (exchanging)
				{
					selected = name;
					updateExchangeBar();
					update();
				}
				else
				{
					showBig(name);
				}
			}

			@Override
			public void pageChanged()
			{
				refreshNav();
			}
		});

		JPanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 8));
		content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

		JLabel title = new JLabel("Trading cards");
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));

		pointsLabel.setForeground(OsrsStyle.YELLOW);
		pointsLabel.setFont(pointsLabel.getFont().deriveFont(Font.BOLD, 16f));
		noteLabel.setForeground(OsrsStyle.TEXT);
		poolLabel.setForeground(GOLD);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		buttons.setOpaque(false);
		buttons.add(rollButton);
		buttons.add(Box.createHorizontalStrut(6));
		buttons.add(rollNamedButton);
		buttons.add(Box.createHorizontalStrut(6));
		buttons.add(exchangeButton);
		buttons.add(Box.createHorizontalStrut(6));
		buttons.add(exchangeNamedButton);

		JPanel top = new JPanel();
		top.setOpaque(false);
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		JLabel rulesLabel = new JLabel("Every new monster/NPC green logged earns 1 point. " + CardBook.POINTS_PER_CARD + " points can be turned in for a trading card.");
		rulesLabel.setForeground(OsrsStyle.WHITE);
		JLabel tiersLabel = new JLabel("<html>Card tiers by combat level: <font color='#c8925a'>Bronze 0-49</font>, "
			+ "<font color='#b07ee0'>Amethyst 50-99</font>, <font color='#ee6a6a'>Ruby 100-199</font>, "
			+ "<font color='#f0c040'>Gold 200-350</font>, <font color='#7fd8ff'>Rainbow holographic 351+</font></html>");
		tiersLabel.setForeground(OsrsStyle.WHITE);
		JLabel gradedLabel = new JLabel("<html>Every draw or trade has a "
			+ Math.round(CardBook.GRADED_CHANCE * 100) + "% chance to give a <font color='#f0c040'>Gem Mint 10 graded card</font> in a protective case.</html>");
		gradedLabel.setForeground(OsrsStyle.WHITE);
		JLabel tradedLabel = new JLabel("Cards you trade in go back in the pool, so you can draw or trade for them again later. By name works for green logged monsters only.");
		tradedLabel.setForeground(OsrsStyle.WHITE);
		// Points and the draws note share one line so the card book keeps its room.
		JPanel pointsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		pointsRow.setOpaque(false);
		pointsRow.add(pointsLabel);
		pointsRow.add(Box.createHorizontalStrut(14));
		pointsRow.add(noteLabel);
		pointsRow.setAlignmentX(LEFT_ALIGNMENT);
		for (javax.swing.JComponent l : new javax.swing.JComponent[]{title, pointsRow, rulesLabel, tiersLabel, gradedLabel, tradedLabel, poolLabel})
		{
			l.setAlignmentX(LEFT_ALIGNMENT);
			top.add(l);
			top.add(Box.createVerticalStrut(4));
		}

		// The buttons get the full width of the window, so all four still fit when it is narrow.
		JPanel controls = new JPanel();
		controls.setOpaque(false);
		controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
		buttons.setAlignmentX(LEFT_ALIGNMENT);
		controls.add(buttons);
		controls.add(Box.createVerticalStrut(6));

		JPanel sortRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		sortRow.setOpaque(false);
		JLabel sortLabel = new JLabel("Sort by  ");
		sortLabel.setForeground(OsrsStyle.TEXT);
		sortRow.add(sortLabel);
		sortRow.add(sortBox);
		JLabel examineHint = new JLabel("     Click a card to examine it");
		examineHint.setForeground(OsrsStyle.TEXT);
		examineHint.setFont(examineHint.getFont().deriveFont(Font.PLAIN, 16f));
		sortRow.add(examineHint);
		sortRow.setAlignmentX(LEFT_ALIGNMENT);
		controls.add(sortRow);

		exchangeBar.setBackground(new Color(60, 50, 30));
		exchangeBar.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
		exchangeText.setForeground(Color.WHITE);
		JPanel exchangeButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
		exchangeButtons.setOpaque(false);
		exchangeButtons.add(confirmButton);
		exchangeButtons.add(cancelButton);
		exchangeBar.add(exchangeText, BorderLayout.CENTER);
		exchangeBar.add(exchangeButtons, BorderLayout.EAST);
		exchangeBar.setVisible(false);

		JPanel north = new JPanel(new BorderLayout());
		north.setOpaque(false);
		north.add(top, BorderLayout.CENTER);

		// In the open space at the top right: how many cards you have out of all you can get.
		collectedLabel.setForeground(OsrsStyle.ORANGE);
		collectedLabel.setFont(collectedLabel.getFont().deriveFont(Font.BOLD, 32f));
		possibleLabel.setForeground(OsrsStyle.TEXT);
		JPanel totals = new JPanel();
		totals.setOpaque(false);
		totals.setLayout(new BoxLayout(totals, BoxLayout.Y_AXIS));
		collectedLabel.setAlignmentX(RIGHT_ALIGNMENT);
		possibleLabel.setAlignmentX(RIGHT_ALIGNMENT);
		totals.add(collectedLabel);
		totals.add(possibleLabel);
		totals.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 8));
		north.add(totals, BorderLayout.EAST);
		JPanel below = new JPanel(new BorderLayout(0, 8));
		below.setOpaque(false);
		below.add(controls, BorderLayout.CENTER);
		below.add(exchangeBar, BorderLayout.SOUTH);
		north.add(below, BorderLayout.SOUTH);

		JPanel nav = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
		nav.setOpaque(false);
		pageLabel.setForeground(Color.WHITE);
		pageLabel.setFont(pageLabel.getFont().deriveFont(Font.BOLD, 16f));
		JLabel goLabel = new JLabel("  Go to page");
		goLabel.setForeground(OsrsStyle.TEXT);
		nav.add(firstButton);
		nav.add(prevButton);
		nav.add(pageLabel);
		nav.add(nextButton);
		nav.add(lastButton);
		nav.add(goLabel);
		nav.add(pageField);
		nav.add(goButton);
		nav.add(new JLabel("   "));
		nav.add(closeButton);

		content.add(north, BorderLayout.NORTH);
		content.add(book, BorderLayout.CENTER);
		content.add(nav, BorderLayout.SOUTH);
		biggerButtons(content);
		OsrsStyle.styleButtons(content, book);
		OsrsStyle.styleField(pageField);
		OsrsStyle.styleCombo(sortBox);
		setContentPane(content);

		sortBox.addActionListener(e ->
		{
			refreshes = 0;
			book.showFirstPage();
			update();
		});
		firstButton.addActionListener(e -> book.first());
		prevButton.addActionListener(e -> book.previous());
		nextButton.addActionListener(e -> book.next());
		lastButton.addActionListener(e -> book.last());
		goButton.addActionListener(e -> goToTypedPage());
		closeButton.addActionListener(e ->
		{
			// Choosing by hand cancels the automatic opening.
			if (autoOpen != null)
			{
				autoOpen.stop();
			}

			book.setClosed(!book.isClosed());
		});

		pageField.addActionListener(e -> goToTypedPage());
		bindKey("LEFT", book::previous);
		bindKey("RIGHT", book::next);
		rollButton.addActionListener(e -> roll());
		rollNamedButton.addActionListener(e -> rollNamed());
		exchangeButton.addActionListener(e -> startExchange(false));
		exchangeNamedButton.addActionListener(e -> startExchange(true));
		confirmButton.addActionListener(e -> confirmExchange());
		cancelButton.addActionListener(e -> stopExchange());

		int screenHeight = java.awt.Toolkit.getDefaultToolkit().getScreenSize().height;
		int screenWidth = java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
		// Room for two pages of 3 x 3 cards when the screen allows; smaller screens get one page.
		setSize(Math.min(1160, screenWidth - 40), Math.min(960, screenHeight - 60));
		setMinimumSize(new Dimension(Math.min(610, screenWidth - 40), Math.min(520, screenHeight - 60)));

		update();
	}

	/** Re-reads points and cards from the plugin. */
	void update()
	{
		List<String> owned = sorted(plugin.cardNames());

		if (selected != null && !owned.contains(selected))
		{
			selected = null;
		}

		int points = plugin.cardPoints();
		int rolls = points / CardBook.POINTS_PER_CARD;
		pointsLabel.setText(points + (points == 1 ? " point" : " points") + "  •  " + owned.size() + (owned.size() == 1 ? " card" : " cards"));

		boolean canRoll = plugin.canRollCard();

		boolean greenOnly = plugin.drawGreenOnly();
		poolLabel.setText(greenOnly ? "Drawing from: green logged monsters only" : "");
		poolLabel.setVisible(greenOnly);

		if (rolls > 0 && plugin.cardPoolEmpty())
		{
			noteLabel.setText("Every green logged monster already has a card. Log more to draw.");
		}
		else if (rolls > 0)
		{
			noteLabel.setText("Enough for " + rolls + (rolls == 1 ? " draw" : " draws") + " (" + CardBook.POINTS_PER_CARD + " points each)");
		}
		else
		{
			int needed = CardBook.POINTS_PER_CARD - points;
			noteLabel.setText(needed + (needed == 1 ? " more point" : " more points") + " for your next card");
		}

		rollButton.setEnabled(canRoll && !exchanging);
		rollButton.setToolTipText(points < CardBook.POINTS_PER_CARD ? "You need " + CardBook.POINTS_PER_CARD + " points to draw a card."
			: plugin.cardPoolEmpty() ? "No monster left to draw a card for." : "Spend " + CardBook.POINTS_PER_CARD + " points to draw a random new card.");
		exchangeButton.setEnabled(!owned.isEmpty() && plugin.canTradeCards() && !exchanging);
		exchangeButton.setToolTipText("Trade in a card, get " + CardBook.POINTS_PER_CARD + " points back and draw a new one. Trade as often as you like.");

		// By name: only green logged monsters you don't have a card for yet.
		boolean anyByName = !plugin.cardsByName().isEmpty();
		String noneByName = "No green logged monster left without a card. Log more to pick one by name.";
		rollNamedButton.setEnabled(points >= CardBook.POINTS_PER_CARD && anyByName && !exchanging);
		rollNamedButton.setToolTipText(points < CardBook.POINTS_PER_CARD ? "You need " + CardBook.POINTS_PER_CARD + " points to draw a card."
			: anyByName ? "Spend " + CardBook.POINTS_PER_CARD + " points on the card of a green logged monster you choose." : noneByName);
		exchangeNamedButton.setEnabled(!owned.isEmpty() && anyByName && !exchanging);
		exchangeNamedButton.setToolTipText(anyByName ? "Trade in a card for the card of a green logged monster you choose." : noneByName);

		if (owned.isEmpty())
		{
			noteLabel.setText(noteLabel.getText() + " \u2022 No cards yet");
		}

		// You can collect one card per 5 monsters, but every monster in the game has a card design.
		int canCollect = Math.max(plugin.cardTotal(), owned.size());
		int designs = Math.max(plugin.cardDesigns(), owned.size());
		collectedLabel.setText(owned.size() + " of " + canCollect + " collected");
		possibleLabel.setText(String.format("%,d different cards possible", designs));
		book.setCards(owned, plugin.cardTotal());
		book.setSelected(exchanging ? selected : null);
	}

	/** The cards in the order picked in the Sort by box. Facts that haven't loaded yet sort last. */
	private List<String> sorted(List<String> names)
	{
		List<String> list = new ArrayList<>(names);
		int mode = Math.max(0, sortBox.getSelectedIndex());
		Comparator<String> byName = String.CASE_INSENSITIVE_ORDER;

		if (mode == 0)
		{
			list.sort(byName);
			return list;
		}

		if (mode == 1)
		{
			list.sort(byName.reversed());
			return list;
		}

		boolean missing = false;

		for (String name : list)
		{
			if (mode != 4 && plugin.cardInfo(name) == null)
			{
				missing = true;
			}
		}

		Comparator<String> order;

		switch (mode)
		{
			case 2:
				order = Comparator.comparingInt((String n) -> stat(n, 0)).reversed();
				break;
			case 3:
				order = Comparator.comparingInt((String n) -> stat(n, 0) <= 0 ? Integer.MAX_VALUE : stat(n, 0));
				break;
			case 4:
				order = Comparator.comparingInt((String n) -> plugin.cardKills(n)).reversed();
				break;
			case 5:
				order = Comparator.comparingInt((String n) -> stat(n, 1)).reversed();
				break;
			default:
				order = Comparator.comparingInt((String n) -> stat(n, 2)).reversed();
				break;
		}

		list.sort(order.thenComparing(byName));

		// Card facts arrive a moment after the pictures, so look again shortly (a few times at most).
		if (missing && refreshes < 4 && isShowing())
		{
			refreshes++;
			javax.swing.Timer timer = new javax.swing.Timer(2500, e -> update());
			timer.setRepeats(false);
			timer.start();
		}

		return list;
	}

	/** One of a card's facts: 0 combat level, 1 hitpoints, 2 max hit. Cards without it count as -1. */
	private int stat(String name, int which)
	{
		CardArt.Info info = plugin.cardInfo(name);

		if (info == null)
		{
			return -1;
		}

		int value = which == 0 ? info.combat : which == 1 ? info.hitpoints : info.maxHit;
		return value > 0 ? value : -1;
	}

	/** Every time the window is opened, the binder starts shut, then opens by itself after 12 seconds (or sooner with the button). */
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
			// Not showing yet, so this snaps shut without animating.
			book.setClosed(true);
		}

		super.setVisible(visible);

		if (opening)
		{
			autoOpen = new javax.swing.Timer(12000, ev ->
			{
				if (isVisible() && book.isClosed())
				{
					book.setClosed(false);
				}
			});
			autoOpen.setRepeats(false);
			autoOpen.start();
		}
	}

	private void refreshNav()
	{
		boolean closed = !book.isSettledOpen();
		pageLabel.setText(closed ? (book.isClosed() ? "Book closed" : "") : book.pageText());
		closeButton.setEnabled(!book.swinging());
		closeButton.setText(book.isClosed() ? OPEN_LOG_TEXT : CLOSE_LOG_TEXT);
		firstButton.setEnabled(!closed && book.canGoBack());
		prevButton.setEnabled(!closed && book.canGoBack());
		nextButton.setEnabled(!closed && book.canGoForward());
		lastButton.setEnabled(!closed && book.canGoForward());
		goButton.setEnabled(!closed);
		pageField.setEnabled(!closed);
	}

	private void goToTypedPage()
	{
		try
		{
			book.goToPage(Integer.parseInt(pageField.getText().trim()));
			pageField.setText("");
		}
		catch (NumberFormatException e)
		{
			// Ignore anything that isn't a number.
		}
	}

	private void bindKey(String key, Runnable action)
	{
		javax.swing.JComponent root = getRootPane();
		root.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke(key), key);
		root.getActionMap().put(key, new javax.swing.AbstractAction()
		{
			@Override
			public void actionPerformed(java.awt.event.ActionEvent e)
			{
				action.run();
			}
		});
	}

	private void roll()
	{
		String card = plugin.rollCard();

		if (card == null)
		{
			update();
			return;
		}

		showReveal(card);
	}

	private void rollNamed()
	{
		String name = CardNamePicker.pick(this, "Draw by name",
			"Type the name of a monster you've green logged. It costs " + CardBook.POINTS_PER_CARD + " points.", null, plugin.cardsByName(), "Draw it");

		if (name != null && plugin.drawCard(name))
		{
			showReveal(name);
		}
	}

	private void startExchange(boolean byName)
	{
		exchanging = true;
		exchangingByName = byName;
		confirmButton.setText(byName ? "Choose new card" : "Trade");
		selected = null;
		updateExchangeBar();
		exchangeBar.setVisible(true);
		update();
	}

	private void stopExchange()
	{
		exchanging = false;
		selected = null;
		exchangeBar.setVisible(false);
		update();
	}

	private void updateExchangeBar()
	{
		exchangeText.setText(selected == null ? "Click the card you want to trade" : "Trade: " + selected);
		confirmButton.setEnabled(selected != null);
	}

	private void confirmExchange()
	{
		if (selected == null)
		{
			return;
		}

		String title = exchangingByName ? "Trade by name" : "Trade for a random card";
		String warning = plugin.cardGrade(selected) != null ? "This card is graded. Its case is lost if you trade it in." : null;
		String want = null;

		if (exchangingByName)
		{
			want = CardNamePicker.pick(this, title, "Trade in " + selected + " for which green logged monster? Type its name.", warning,
				plugin.cardsByName(), "Trade it in");

			if (want == null)
			{
				return;
			}
		}
		else if (!OsrsStyle.confirm(this, title,
			messageText("Trade in " + selected + "? You get " + CardBook.POINTS_PER_CARD + " points back and draw a new card.", warning),
			"Trade it in", "Cancel"))
		{
			return;
		}

		CardBook.ExchangeResult result = plugin.exchangeCard(selected, want);
		stopExchange();

		if (result.status == CardBook.ExchangeStatus.OK && result.newCard != null)
		{
			showReveal(result.newCard);
		}
		else
		{
			String reason = result.status == CardBook.ExchangeStatus.NOTHING_TO_ROLL
				? (plugin.drawGreenOnly() ? "there is no green logged monster left without a card" : "there is no monster left without a card")
				: result.status.name().toLowerCase().replace('_', ' ');
			OsrsStyle.info(this, title, messageText("The trade didn't go through (" + reason + ").", null));
		}
	}

	private void showReveal(String name)
	{
		if (plugin.rollAnimationEnabled())
		{
			new CardRevealDialog(this, plugin, name).setVisible(true);
		}
		else
		{
			showBig(name, "New card!");
		}
	}

	private void showBig(String name)
	{
		showBig(name, name);
	}

	private void showBig(String name, String heading)
	{
		JPanel box = new JPanel(new BorderLayout(0, 8));
		JLabel label = new JLabel(heading, JLabel.CENTER);
		label.setForeground(OsrsStyle.ORANGE);
		label.setFont(label.getFont().deriveFont(Font.BOLD, 16f));
		box.add(label, BorderLayout.NORTH);
		JPanel center = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
		center.add(new CardTile(plugin, name, plugin.cardKills(name), 2));
		box.add(center, BorderLayout.CENTER);
		OsrsStyle.info(this, "Trading card", box);
	}

	/** Pop-up message text, a bit bigger than the default. One line per \n, plus an optional red warning line. */
	private static javax.swing.JComponent messageText(String text, String warning)
	{
		JPanel box = new JPanel();
		box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
		box.setOpaque(false);
		for (String line : text.split("\n"))
		{
			JLabel l = new JLabel(line);
			l.setForeground(OsrsStyle.WHITE);
			l.setFont(l.getFont().deriveFont(16f));
			l.setAlignmentX(LEFT_ALIGNMENT);
			box.add(l);
		}

		if (warning != null)
		{
			JLabel l = new JLabel(warning);
			l.setForeground(OsrsStyle.RED);
			l.setFont(l.getFont().deriveFont(16f));
			l.setAlignmentX(LEFT_ALIGNMENT);
			box.add(Box.createVerticalStrut(6));
			box.add(l);
		}

		return box;
	}

	/** Makes every button in the window roomier with extra padding. */
	private void biggerButtons(java.awt.Component c)
	{
		if (c == book)
		{
			return;
		}
		if (c instanceof JButton)
		{
			// Extra padding (not a fixed size), so the button still grows when its text changes.
			JButton b = (JButton) c;
			b.setBorder(BorderFactory.createCompoundBorder(b.getBorder(), BorderFactory.createEmptyBorder(6, 10, 6, 10)));
		}
		if (c instanceof java.awt.Container)
		{
			for (java.awt.Component child : ((java.awt.Container) c).getComponents())
			{
				biggerButtons(child);
			}
		}
	}
}
