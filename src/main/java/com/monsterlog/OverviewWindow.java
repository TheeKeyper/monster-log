package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * A separate window opened from the book icon: how much of the list is done,
 * the done / to do / total kills numbers, the total loot value, and your top 10 by kills or by loot.
 * Doesn't block the game.
 */
final class OverviewWindow extends JDialog
{
	private static final Color DONE = new Color(120, 220, 120);
	private static final Color TODO = new Color(220, 100, 100);
	private static final Color LINE = new Color(70, 70, 70);
	private static final int TOP = 10;

	private final JLabel percentLabel = label("", 48f, Font.BOLD, Color.WHITE);
	private final JLabel countLabel = label("", 32f, Font.BOLD, Color.WHITE);
	private final Bar bar = new Bar();
	private final JLabel doneNumber = label("", 32f, Font.BOLD, DONE);
	private final JLabel todoNumber = label("", 32f, Font.BOLD, TODO);
	private final JLabel killsNumber = label("", 32f, Font.BOLD, Color.WHITE);
	private final JLabel pointsNumber = label("", 32f, Font.BOLD, new Color(226, 180, 60));
	private final JLabel cardsNumber = label("", 32f, Font.BOLD, Color.WHITE);
	private final JLabel gradedNumber = label("", 32f, Font.BOLD, Color.WHITE);
	private final JLabel lootNumber = label("", 32f, Font.BOLD, OsrsStyle.ORANGE);
	private final JLabel lootFrom = label("", 16f, Font.PLAIN, OsrsStyle.TEXT);
	private final JLabel topTitle = label("Top kills", 16f, Font.BOLD, Color.WHITE);
	private final JComboBox<String> topSort = new JComboBox<>(new String[] {"Sort: Most kills", "Sort: Most loot"});
	private final JPanel topRows = new JPanel();

	// The last numbers shown, so switching the top 10 between kills and loot can redraw it.
	private Map<String, Integer> lastKills;
	private Map<String, Long> lastLoot;

	// The points and cards boxes, and the gap under them. Hidden along with the card collection.
	private final JPanel cardsRow = cardsRow();
	private final java.awt.Component cardsGap = Box.createVerticalStrut(8);

	OverviewWindow(Window owner, boolean cardsShown)
	{
		super(owner, "Death's Monster Log overview", ModalityType.MODELESS);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		JPanel content = new OsrsStyle.StonePanel(null);
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

		content.add(header());
		content.add(Box.createVerticalStrut(12));
		content.add(progressCard());
		content.add(Box.createVerticalStrut(8));
		content.add(numbersRow());
		content.add(Box.createVerticalStrut(8));
		content.add(cardsRow);
		content.add(cardsGap);
		content.add(lootCard());
		content.add(Box.createVerticalStrut(8));
		content.add(topCard());

		setContentPane(content);
		setCardsShown(cardsShown);
		pack();
		setMinimumSize(new Dimension(400, 300));
		setSize(500, Math.max(getHeight(), 300));
	}

	/** Shows or hides the points and cards boxes. If the window is open, it grows or shrinks by the same amount. */
	void setCardsShown(boolean shown)
	{
		if (cardsRow.isVisible() == shown)
		{
			return;
		}

		cardsRow.setVisible(shown);
		cardsGap.setVisible(shown);

		if (isShowing())
		{
			int change = cardsRow.getPreferredSize().height + cardsGap.getPreferredSize().height;
			setSize(getWidth(), getHeight() + (shown ? change : -change));
			validate();
		}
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
		// Never taller than it needs to be, so extra window space doesn't stretch the bar.
		JPanel inner = new JPanel(new BorderLayout(0, 8))
		{
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};

		JPanel big = new JPanel(new BorderLayout());
		big.setOpaque(false);
		big.add(label("Monsters done", 16f, Font.PLAIN, OsrsStyle.TEXT), BorderLayout.NORTH);
		big.add(percentLabel, BorderLayout.WEST);
		JPanel countWrap = new JPanel(new BorderLayout());
		countWrap.setOpaque(false);
		countWrap.add(countLabel, BorderLayout.SOUTH);
		big.add(countWrap, BorderLayout.EAST);

		inner.add(big, BorderLayout.NORTH);
		inner.add(bar, BorderLayout.CENTER);
				return card(inner);
	}

	private JPanel numbersRow()
	{
		JPanel row = new JPanel(new java.awt.GridLayout(1, 3, 8, 0));
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);
		row.add(numberCard(doneNumber, "Done"));
		row.add(numberCard(todoNumber, "To do"));
		row.add(numberCard(killsNumber, "Total kills"));
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));
		return row;
	}

	private JPanel cardsRow()
	{
		JPanel row = new JPanel(new java.awt.GridLayout(1, 3, 8, 0));
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);
		row.add(numberCard(pointsNumber, "Points earned"));
		row.add(numberCard(cardsNumber, "Cards earned"));
		row.add(numberCard(gradedNumber, "Cards graded"));
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));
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
		topSort.setToolTipText("Show your top 10 by kills or by loot value");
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
		int cardsGraded)
	{
		NumberFormat nf = NumberFormat.getIntegerInstance();
		double fraction = total == 0 ? 0 : (double) done / total;

		percentLabel.setText(String.format("%.1f%%", 100.0 * fraction));
		countLabel.setText(nf.format(done) + " / " + nf.format(total));
		bar.setFraction(fraction);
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

		lastKills = killCounts;
		lastLoot = loot;
		showTop();

		if (isShowing())
		{
			return;
		}

		// First time it is shown (or after rows change while hidden): fit the window to its content.
		pack();
		setSize(500, getHeight());
	}

	/** Fills the top 10 list, sorted by kills or by loot value. */
	private void showTop()
	{
		NumberFormat nf = NumberFormat.getIntegerInstance();
		boolean byLoot = topSort.getSelectedIndex() == 1;
		topTitle.setText(byLoot ? "Top loot" : "Top kills");

		Map<String, Integer> kills = lastKills;
		Map<String, Long> loot = lastLoot;
		List<String> names = new ArrayList<>();

		if (byLoot)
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
			topRows.add(label(byLoot ? "No loot yet." : "No kills yet.", 16f, Font.PLAIN, OsrsStyle.TEXT));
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
			right.add(label(MonsterLogPanel.gp(valueOf(loot, name)), 16f, Font.PLAIN, OsrsStyle.ORANGE), BorderLayout.CENTER);
			right.add(label(nf.format(killCount) + (killCount == 1 ? " kill" : " kills"), 16f, Font.PLAIN,
				OsrsStyle.TEXT), BorderLayout.EAST);

			row.add(left, BorderLayout.CENTER);
			row.add(right, BorderLayout.EAST);
			row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
			topRows.add(row);
		}

		topRows.revalidate();
		topRows.repaint();
	}

	private static long valueOf(Map<String, Long> map, String name)
	{
		Long value = map == null ? null : map.get(name);
		return value == null ? 0 : value;
	}

	/** A thicker rounded bar: red, with green filling in from the left. */
	private static final class Bar extends JPanel
	{
		private double fraction;

		Bar()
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
			return new Dimension(1, 14);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			int h = getHeight();
			g2.setColor(TODO);
			g2.fillRoundRect(0, 0, w, h, h, h);

			if (fraction > 0)
			{
				g2.setColor(DONE);
				g2.fillRoundRect(0, 0, Math.max(h, (int) Math.round(w * fraction)), h, h, h);
			}

			g2.dispose();
		}
	}
}
