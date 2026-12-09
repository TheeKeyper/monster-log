package com.monsterlog;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import net.runelite.client.ui.ColorScheme;

/**
 * A separate window that shows every trophy: earned ones in full color, the current one with
 * a gold border, and the rest greyed out with the percent they need. It doesn't block the game.
 */
final class TrophyCaseWindow extends JDialog
{
	private static final Color GOLD = new Color(226, 180, 60);
	private static final Color EARNED_COLOR = new Color(120, 220, 120);
	private static final Color LOCKED_TEXT = new Color(170, 170, 170);
	private static final int COLUMNS = 4;

	private final JLabel countLabel = new JLabel();
	private final JLabel nextLabel = new JLabel();
	private final MonsterLogPanel.ProgressBar bar = new MonsterLogPanel.ProgressBar();
	private final Card[] cards = new Card[Rank.COUNT];

	private int rank = 0;
	private int done = 0;
	private int total = 0;

	TrophyCaseWindow(Window owner, Runnable onReset)
	{
		super(owner, "Trophy case", ModalityType.MODELESS);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		JPanel content = new JPanel(new BorderLayout());
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Trophy case");
		title.setForeground(Color.WHITE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
		countLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		nextLabel.setForeground(GOLD);

		JButton resetButton = new JButton("Reset ranks");
		resetButton.setToolTipText("Sends your rank back to the start, then gives you the rank your current progress earns");
		resetButton.addActionListener(e ->
		{
			int result = JOptionPane.showConfirmDialog(this,
				"<html><body style='width: 260px'>Reset your ranks? Your rank goes back to Cabbage, then you get "
					+ "the rank your current progress earns. Ranks you earned earlier but no longer qualify for are lost.</body></html>",
				"Reset ranks", JOptionPane.YES_NO_OPTION);

			if (result == JOptionPane.YES_OPTION)
			{
				onReset.run();
			}
		});

		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setOpaque(false);
		titleRow.add(title, BorderLayout.WEST);
		titleRow.add(resetButton, BorderLayout.EAST);

		JPanel lines = new JPanel(new GridLayout(0, 1, 0, 4));
		lines.setOpaque(false);
		lines.add(titleRow);
		lines.add(countLabel);
		lines.add(nextLabel);

		JPanel header = new JPanel(new BorderLayout(0, 8));
		header.setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));
		header.add(lines, BorderLayout.NORTH);
		header.add(bar, BorderLayout.SOUTH);

		JPanel grid = new JPanel(new GridLayout(0, COLUMNS, 8, 8));
		grid.setBackground(ColorScheme.DARK_GRAY_COLOR);
		grid.setBorder(BorderFactory.createEmptyBorder(6, 14, 14, 14));

		for (int i = 0; i < Rank.COUNT; i++)
		{
			cards[i] = new Card(i);
			grid.add(cards[i]);
		}

		JScrollPane scroll = new JScrollPane(grid,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getVerticalScrollBar().setUnitIncrement(24);
		scroll.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);

		content.add(header, BorderLayout.NORTH);
		content.add(scroll, BorderLayout.CENTER);
		setContentPane(content);
		setSize(new Dimension(COLUMNS * 150 + (COLUMNS - 1) * 8 + 28 + 24, 660));
		setMinimumSize(new Dimension(400, 300));
	}

	/** Refreshes the header and every card. Call on the Swing thread. */
	void update(int rank, int done, int total)
	{
		this.rank = Rank.clamp(rank);
		this.done = done;
		this.total = total;

		NumberFormat format = NumberFormat.getIntegerInstance();
		String percent = total == 0 ? "0.0%" : String.format("%.1f%%", 100.0 * done / total);
		countLabel.setText(format.format(done) + " / " + format.format(total) + " monsters done (" + percent + ")");
		bar.setFraction(total == 0 ? 0 : (double) done / total);

		if (this.rank >= Rank.COUNT - 1)
		{
			nextLabel.setText("All trophies earned - " + Rank.NAMES[Rank.COUNT - 1] + " complete!");
		}
		else
		{
			int next = this.rank + 1;
			int more = Math.max(0, Rank.monstersNeeded(next, total) - done);
			nextLabel.setText("Next trophy: " + Rank.NAMES[next] + " at " + Rank.PERCENTS[next] + "% ("
				+ format.format(more) + " more monster" + (more == 1 ? "" : "s") + ")");
		}

		for (Card card : cards)
		{
			card.repaint();
		}
	}

	private final class Card extends JPanel
	{
		private final int index;

		Card(int index)
		{
			this.index = index;
			setOpaque(false);
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(150, 150);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);

			boolean earned = index <= rank;
			boolean current = index == rank;
			int w = getWidth();
			int h = getHeight();

			g2.setColor(ColorScheme.DARKER_GRAY_COLOR);
			g2.fillRoundRect(0, 0, w - 1, h - 1, 10, 10);

			if (current)
			{
				g2.setColor(GOLD);
				g2.setStroke(new BasicStroke(2f));
				g2.drawRoundRect(1, 1, w - 3, h - 3, 10, 10);
			}

			int imageW = 128;
			int imageH = 92;
			int x = (w - imageW) / 2;
			int y = 8;

			if (earned && Rank.isThirdAge(index))
			{
				Rank.paintGlow(g2, w / 2, y + 30, 62);
			}

			BufferedImage image = Rank.image(index, !earned);

			if (image != null)
			{
				g2.drawImage(image, x, y, imageW, imageH, null);
			}

			String line1 = earned ? "Earned at " + Rank.PERCENTS[index] + "%" : "Needs " + Rank.PERCENTS[index] + "%";
			NumberFormat format = NumberFormat.getIntegerInstance();
			String line2;

			if (index == 0)
			{
				line2 = "starting trophy";
			}
			else
			{
				line2 = format.format(Rank.monstersNeeded(index, total)) + (current ? "" : " monsters");
			}

			if (current)
			{
				line2 += " - current";
			}

			drawCentered(g2, line1, h - 38, getFont().deriveFont(Font.BOLD, 13f), earned ? EARNED_COLOR : LOCKED_TEXT);
			drawCentered(g2, line2, h - 20, getFont().deriveFont(Font.PLAIN, 11f), current ? GOLD : LOCKED_TEXT);
			g2.dispose();
		}

		private void drawCentered(Graphics2D g2, String text, int baseline, Font font, Color color)
		{
			g2.setFont(font);
			g2.setColor(color);
			FontMetrics metrics = g2.getFontMetrics();
			g2.drawString(text, (getWidth() - metrics.stringWidth(text)) / 2, baseline);
		}
	}
}
