package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Window;

/** Your card collection: points, grading, and your cards in a card book. */
final class CardsWindow extends JDialog
{
	private static final Color GOLD = new Color(226, 180, 60);

	// The card tiers, in the order CardTile.tier() numbers them.
	private static final String[] TIERS = {"Bronze", "Amethyst", "Ruby", "Gold", "Rainbow holographic"};
	private static final String[] TIER_LEVELS = {"0-49", "50-99", "100-199", "200-350", "351+"};
	private static final String[] TIER_COLORS = {"#c8925a", "#b07ee0", "#ee6a6a", "#f0c040", "#7fd8ff"};

	private final MonsterLogPlugin plugin;
	private final JLabel pointsLabel = new JLabel();
	private final JLabel noteLabel = new JLabel();
	private final JLabel yourCardsLabel = new JLabel();
	private final JLabel collectedLabel = new JLabel("", JLabel.RIGHT);
	private final JLabel gradedLabel = new JLabel("", JLabel.RIGHT);
	private final JButton gradeButton = new JButton("Grade a card");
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
	private final JPanel gradeBar = new JPanel(new BorderLayout(8, 0));
	private final JLabel gradeText = new JLabel();
	private final JButton confirmButton = new JButton("Grade it");
	private final JButton cancelButton = new JButton("Cancel");

	private static final String[] SORTS = {
		"Name (A to Z)", "Name (Z to A)", "Combat level (high to low)", "Combat level (low to high)",
		"Kills (most first)", "Hitpoints (high to low)", "Max hit (high to low)", "Graded cards first"
	};
	private final JComboBox<String> sortBox = new JComboBox<>(SORTS);
	private int refreshes = 0;

	// True while the player is choosing a card to grade, and the card picked so far.
	private boolean grading = false;
	private String selected = null;

	CardsWindow(Window owner, MonsterLogPlugin plugin)
	{
		super(owner, "Card collection", ModalityType.MODELESS);
		this.plugin = plugin;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		book = new CardBookPanel(plugin, new CardBookPanel.Listener()
		{
			@Override
			public void cardClicked(String name)
			{
				if (grading)
				{
					pick(name);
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

		JLabel title = new JLabel("Card collection");
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));

		pointsLabel.setForeground(OsrsStyle.YELLOW);
		pointsLabel.setFont(pointsLabel.getFont().deriveFont(Font.BOLD, 16f));
		noteLabel.setForeground(OsrsStyle.TEXT);
		yourCardsLabel.setForeground(OsrsStyle.WHITE);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		buttons.setOpaque(false);
		buttons.add(gradeButton);

		JPanel top = new JPanel();
		top.setOpaque(false);
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		JLabel rulesLabel = new JLabel("<html>Every new monster/NPC you green log gives you its card and 1 point.</html>");
		rulesLabel.setForeground(OsrsStyle.WHITE);
		JLabel gradingLabel = new JLabel("<html>Pay " + CardBook.POINTS_PER_GRADE + " points to have any card graded. It comes back as a "
			+ "<font color='#f0c040'>Gem Mint 10</font> in a protective case.</html>");
		gradingLabel.setForeground(OsrsStyle.WHITE);
		List<String> levels = new ArrayList<>();

		for (int i = 0; i < TIERS.length; i++)
		{
			levels.add(inTierColor(i, TIERS[i] + " " + TIER_LEVELS[i]));
		}

		JLabel tiersLabel = new JLabel("<html>Card tiers by combat level: " + String.join(", ", levels) + "</html>");
		tiersLabel.setForeground(OsrsStyle.WHITE);
		// Points and the note about grading share one line so the card book keeps its room.
		JPanel pointsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		pointsRow.setOpaque(false);
		pointsRow.add(pointsLabel);
		pointsRow.add(Box.createHorizontalStrut(14));
		pointsRow.add(noteLabel);
		pointsRow.setAlignmentX(LEFT_ALIGNMENT);
		for (javax.swing.JComponent l : new javax.swing.JComponent[]{title, pointsRow, rulesLabel, gradingLabel, tiersLabel, yourCardsLabel})
		{
			l.setAlignmentX(LEFT_ALIGNMENT);
			top.add(l);
			top.add(Box.createVerticalStrut(4));
		}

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

		gradeBar.setBackground(new Color(60, 50, 30));
		gradeBar.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
		gradeText.setForeground(Color.WHITE);
		JPanel gradeButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
		gradeButtons.setOpaque(false);
		gradeButtons.add(confirmButton);
		gradeButtons.add(cancelButton);
		gradeBar.add(gradeText, BorderLayout.CENTER);
		gradeBar.add(gradeButtons, BorderLayout.EAST);
		gradeBar.setVisible(false);

		JPanel north = new JPanel(new BorderLayout());
		north.setOpaque(false);
		north.add(top, BorderLayout.CENTER);

		// In the open space at the top right: how many cards you have out of all there are, and how many are graded.
		collectedLabel.setForeground(OsrsStyle.ORANGE);
		collectedLabel.setFont(collectedLabel.getFont().deriveFont(Font.BOLD, 32f));
		gradedLabel.setForeground(GOLD);
		gradedLabel.setFont(gradedLabel.getFont().deriveFont(Font.BOLD, 16f));
		JPanel totals = new JPanel();
		totals.setOpaque(false);
		totals.setLayout(new BoxLayout(totals, BoxLayout.Y_AXIS));
		collectedLabel.setAlignmentX(RIGHT_ALIGNMENT);
		gradedLabel.setAlignmentX(RIGHT_ALIGNMENT);
		totals.add(collectedLabel);
		totals.add(gradedLabel);
		totals.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 8));
		north.add(totals, BorderLayout.EAST);
		JPanel below = new JPanel(new BorderLayout(0, 8));
		below.setOpaque(false);
		below.add(controls, BorderLayout.CENTER);
		below.add(gradeBar, BorderLayout.SOUTH);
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
		gradeButton.addActionListener(e -> startGrading());
		confirmButton.addActionListener(e -> confirmGrading());
		cancelButton.addActionListener(e -> stopGrading());

		int screenHeight = java.awt.Toolkit.getDefaultToolkit().getScreenSize().height;
		int screenWidth = java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
		// Room for two pages of 3 x 3 cards when the screen allows; smaller screens get one page.
		setSize(Math.min(1160, screenWidth - 40), Math.min(960, screenHeight - 60));
		setMinimumSize(new Dimension(Math.min(610, screenWidth - 40), Math.min(520, screenHeight - 60)));

		update();
	}

	private static String inTierColor(int tier, String text)
	{
		return "<font color='" + TIER_COLORS[tier] + "'>" + text + "</font>";
	}

	/** Re-reads points and cards from the plugin. */
	void update()
	{
		List<String> owned = sorted(plugin.cardNames());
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

		pointsLabel.setText(String.format("%,d", points) + (points == 1 ? " point" : " points"));

		if (owned.isEmpty())
		{
			// Everyone has starter cards, so this only happens when nobody is logged in.
			noteLabel.setText("Log in to see your cards");
		}
		else if (ungraded == 0)
		{
			noteLabel.setText("Every card you have is graded");
		}
		else if (canGrade)
		{
			int enoughFor = Math.min(points / cost, ungraded);
			noteLabel.setText("Enough to grade " + enoughFor + (enoughFor == 1 ? " card" : " cards"));
		}
		else
		{
			int needed = cost - points;
			noteLabel.setText(needed + (needed == 1 ? " more point" : " more points") + " to grade a card");
		}

		gradeButton.setEnabled(canGrade && !grading);
		gradeButton.setToolTipText(canGrade ? "Pay " + cost + " points to turn a card into a Gem Mint 10 in a protective case."
			: points < cost ? "You need " + cost + " points to grade a card." : "Every card you have is graded.");

		collectedLabel.setText(String.format("%,d of %,d collected", owned.size(), Math.max(plugin.cardTotal(), owned.size())));
		gradedLabel.setText(String.format("%,d graded", graded));
		showTiers(owned);
		book.setCards(owned);
		book.setSelected(selected);
	}

	/** "Your cards: 3 Bronze, 2 Amethyst", leaving out the tiers without a card. */
	private void showTiers(List<String> owned)
	{
		int[] counts = new int[TIERS.length];
		boolean missing = false;

		for (String name : owned)
		{
			counts[CardTile.tier(plugin.cardStat(name, 0))]++;
			missing |= !plugin.cardStatsKnown(name);
		}

		List<String> parts = new ArrayList<>();

		for (int i = 0; i < counts.length; i++)
		{
			if (counts[i] > 0)
			{
				parts.add(inTierColor(i, String.format("%,d ", counts[i]) + TIERS[i]));
			}
		}

		yourCardsLabel.setText("<html>Your cards: " + (parts.isEmpty() ? "none yet" : String.join(", ", parts)) + "</html>");

		// A brand new monster's numbers arrive a moment after its picture, so look again shortly (a few times at most).
		if (missing && refreshes < 4 && isShowing())
		{
			refreshes++;
			javax.swing.Timer timer = new javax.swing.Timer(2500, e -> update());
			timer.setRepeats(false);
			timer.start();
		}
	}

	/** The cards in the order picked in the Sort by box. */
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
			refreshes = 0;
			stopGrading();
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

	private void startGrading()
	{
		// The cards have to be in view to pick one.
		if (book.isClosed())
		{
			if (autoOpen != null)
			{
				autoOpen.stop();
			}

			book.setClosed(false);
		}

		grading = true;
		selected = null;
		gradeText.setText("Click the card you want to grade");
		confirmButton.setEnabled(false);
		gradeBar.setVisible(true);
		update();
	}

	/** A card was clicked while choosing one to grade. */
	private void pick(String name)
	{
		boolean graded = plugin.cardGrade(name) != null;
		selected = graded ? null : name;
		gradeText.setText(graded ? name + " is already graded. Click another card."
			: "Grade " + name + " for " + CardBook.POINTS_PER_GRADE + " points? You can ungrade it any time and get the "
				+ CardBook.POINTS_PER_GRADE + " points back.");
		confirmButton.setEnabled(!graded);
		book.setSelected(selected);
	}

	private void stopGrading()
	{
		grading = false;
		selected = null;
		gradeBar.setVisible(false);
		update();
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
