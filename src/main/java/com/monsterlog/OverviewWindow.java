package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;

/**
 * A separate window opened from the book icon: how much of the list is done, your rank,
 * the done / to do / total kills numbers, and your 10 highest kill counts. Doesn't block the game.
 */
final class OverviewWindow extends JDialog
{
	private static final Color GOLD = new Color(226, 180, 60);
	private static final Color DONE = new Color(120, 220, 120);
	private static final Color TODO = new Color(220, 100, 100);
	private static final Color LINE = new Color(70, 70, 70);
	private static final int TOP = 10;

	private final JLabel percentLabel = label("", 44f, Font.BOLD, Color.WHITE);
	private final JLabel countLabel = label("", 28f, Font.BOLD, Color.WHITE);
	private final Bar bar = new Bar();
	private final RankImage rankImage = new RankImage();
	private final JLabel rankName = label("", 18f, Font.BOLD, Color.WHITE);
	private final JLabel nextLabel = label("", 15f, Font.PLAIN, GOLD);
	private final JLabel doneNumber = label("", 24f, Font.BOLD, DONE);
	private final JLabel todoNumber = label("", 24f, Font.BOLD, TODO);
	private final JLabel killsNumber = label("", 24f, Font.BOLD, Color.WHITE);
	private final JPanel topRows = new JPanel();

	OverviewWindow(Window owner)
	{
		super(owner, "Monster Log overview", ModalityType.MODELESS);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

		content.add(header());
		content.add(Box.createVerticalStrut(12));
		content.add(progressCard());
		content.add(Box.createVerticalStrut(8));
		content.add(numbersRow());
		content.add(Box.createVerticalStrut(8));
		content.add(topCard());

		setContentPane(content);
		pack();
		setMinimumSize(new Dimension(400, 300));
		setSize(500, Math.max(getHeight(), 300));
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
		inner.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		inner.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
		inner.setAlignmentX(LEFT_ALIGNMENT);
		return inner;
	}

	private JPanel header()
	{
		JPanel row = new JPanel(new BorderLayout(10, 0));
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);

		JLabel logo = new JLabel();
		java.net.URL url = OverviewWindow.class.getResource("monsterlog_logo.png");

		if (url != null)
		{
			logo.setIcon(new ImageIcon(url));
		}

		JPanel words = new JPanel(new BorderLayout());
		words.setOpaque(false);
		words.add(label("Monster Log", 26f, Font.BOLD, Color.WHITE), BorderLayout.CENTER);
		words.add(label("Overview", 16f, Font.PLAIN, ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.SOUTH);

		row.add(logo, BorderLayout.WEST);
		row.add(words, BorderLayout.CENTER);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
		return row;
	}

	private JPanel progressCard()
	{
		JPanel inner = new JPanel(new BorderLayout(0, 8));

		JPanel big = new JPanel(new BorderLayout());
		big.setOpaque(false);
		big.add(label("Monsters done", 15f, Font.PLAIN, ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.NORTH);
		big.add(percentLabel, BorderLayout.WEST);
		JPanel countWrap = new JPanel(new BorderLayout());
		countWrap.setOpaque(false);
		countWrap.add(countLabel, BorderLayout.SOUTH);
		big.add(countWrap, BorderLayout.EAST);

		JPanel rank = new JPanel(new BorderLayout(10, 0));
		rank.setOpaque(false);
		rank.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
			BorderFactory.createEmptyBorder(10, 0, 0, 0)));
		JPanel rankText = new JPanel();
		rankText.setLayout(new BoxLayout(rankText, BoxLayout.Y_AXIS));
		rankText.setOpaque(false);
		JLabel currentRank = label("Current rank", 14f, Font.PLAIN, ColorScheme.LIGHT_GRAY_COLOR);
		currentRank.setAlignmentX(LEFT_ALIGNMENT);
		rankName.setAlignmentX(LEFT_ALIGNMENT);
		nextLabel.setAlignmentX(LEFT_ALIGNMENT);
		rankText.add(currentRank);
		rankText.add(rankName);
		rankText.add(Box.createVerticalStrut(5));
		rankText.add(nextLabel);
		rank.add(rankImage, BorderLayout.WEST);
		rank.add(rankText, BorderLayout.CENTER);

		inner.add(big, BorderLayout.NORTH);
		inner.add(bar, BorderLayout.CENTER);
		inner.add(rank, BorderLayout.SOUTH);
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

	private static JPanel numberCard(JLabel number, String caption)
	{
		JPanel p = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
		number.setHorizontalAlignment(SwingConstants.CENTER);
		JLabel c = label(caption, 15f, Font.PLAIN, ColorScheme.LIGHT_GRAY_COLOR);
		c.setHorizontalAlignment(SwingConstants.CENTER);
		p.add(number);
		p.add(c);
		p.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		p.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
		return p;
	}

	private JPanel topCard()
	{
		JPanel inner = new JPanel(new BorderLayout(0, 8));
		inner.add(label("Top kills", 16f, Font.BOLD, Color.WHITE), BorderLayout.NORTH);
		topRows.setLayout(new BoxLayout(topRows, BoxLayout.Y_AXIS));
		topRows.setOpaque(false);
		inner.add(topRows, BorderLayout.CENTER);
		return card(inner);
	}

	/** Refreshes everything. Call on the Swing thread. */
	void update(int rank, int done, int total, Map<String, Integer> killCounts)
	{
		NumberFormat nf = NumberFormat.getIntegerInstance();
		rank = Rank.clamp(rank);
		double fraction = total == 0 ? 0 : (double) done / total;

		percentLabel.setText(String.format("%.1f%%", 100.0 * fraction));
		countLabel.setText(nf.format(done) + " / " + nf.format(total));
		bar.setFraction(fraction);
		rankImage.setRank(rank);
		rankName.setText(Rank.NAMES[rank]);

		if (rank >= Rank.COUNT - 1)
		{
			nextLabel.setText("All trophies earned!");
		}
		else
		{
			int next = rank + 1;
			int more = Math.max(0, Rank.monstersNeeded(next, total) - done);
			nextLabel.setText("Next trophy: " + Rank.NAMES[next] + " at " + Rank.PERCENTS[next] + "% ("
				+ nf.format(more) + " more monster" + (more == 1 ? "" : "s") + ")");
		}

		long sum = 0;
		List<Map.Entry<String, Integer>> entries = new ArrayList<>();

		if (killCounts != null)
		{
			for (Map.Entry<String, Integer> e : killCounts.entrySet())
			{
				sum += e.getValue();
				entries.add(e);
			}
		}

		entries.sort((a, b) ->
		{
			int c = Integer.compare(b.getValue(), a.getValue());
			return c != 0 ? c : a.getKey().compareToIgnoreCase(b.getKey());
		});

		doneNumber.setText(nf.format(done));
		todoNumber.setText(nf.format(Math.max(0, total - done)));
		killsNumber.setText(nf.format(sum));

		topRows.removeAll();

		if (entries.isEmpty())
		{
			topRows.add(label("No kills yet.", 16f, Font.PLAIN, ColorScheme.LIGHT_GRAY_COLOR));
		}

		for (int i = 0; i < Math.min(TOP, entries.size()); i++)
		{
			Map.Entry<String, Integer> e = entries.get(i);
			int kills = e.getValue();
			JPanel row = new JPanel(new BorderLayout(10, 0));
			row.setOpaque(false);
			row.setBorder(BorderFactory.createCompoundBorder(
				i == 0 ? BorderFactory.createEmptyBorder() : BorderFactory.createMatteBorder(1, 0, 0, 0, LINE),
				BorderFactory.createEmptyBorder(5, 0, 5, 0)));

			JLabel place = label(String.valueOf(i + 1), 16f, Font.BOLD, ColorScheme.LIGHT_GRAY_COLOR);
			place.setPreferredSize(new Dimension(26, 20));
			JPanel left = new JPanel(new BorderLayout(6, 0));
			left.setOpaque(false);
			left.add(place, BorderLayout.WEST);
			left.add(label(e.getKey(), 16f, Font.PLAIN, DONE), BorderLayout.CENTER);

			row.add(left, BorderLayout.CENTER);
			row.add(label(nf.format(kills) + (kills == 1 ? " kill" : " kills"), 15f, Font.PLAIN,
				ColorScheme.LIGHT_GRAY_COLOR), BorderLayout.EAST);
			row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
			topRows.add(row);
		}

		topRows.revalidate();
		topRows.repaint();

		if (isShowing())
		{
			return;
		}

		// First time it is shown (or after rows change while hidden): fit the window to its content.
		pack();
		setSize(500, getHeight());
	}

	/** The rank's trophy picture at its normal size. */
	private static final class RankImage extends JPanel
	{
		private int rank;

		RankImage()
		{
			setOpaque(false);
			setPreferredSize(new Dimension(64, 46));
		}

		void setRank(int rank)
		{
			this.rank = rank;
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

			if (Rank.isThirdAge(rank))
			{
				Rank.paintGlow(g2, 32, 18, 34);
			}

			BufferedImage image = Rank.image(rank, false);

			if (image != null)
			{
				g2.drawImage(image, 0, 0, 64, 46, null);
			}

			g2.dispose();
		}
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
