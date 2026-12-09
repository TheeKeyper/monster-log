package com.monsterlog;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import net.runelite.client.ui.ColorScheme;

/** The current rank's trophy and ribbon, with the word "Rank" under it. Click it to open the Trophy case. */
final class RankCorner extends JPanel
{
	private static final int IMAGE_WIDTH = 64;
	private static final int IMAGE_HEIGHT = 46;
	private static final int LABEL_HEIGHT = 19;

	private int rank = 0;

	RankCorner(Runnable onClick)
	{
		setOpaque(false);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		setToolTipText("Your rank. Click to see all trophies.");
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				onClick.run();
			}
		});
	}

	void setRank(int rank)
	{
		this.rank = Rank.clamp(rank);
		setToolTipText("Rank: " + Rank.NAMES[this.rank] + ". Click to see all trophies.");
		repaint();
	}

	@Override
	public Dimension getPreferredSize()
	{
		return new Dimension(IMAGE_WIDTH + 2, IMAGE_HEIGHT + LABEL_HEIGHT);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

		int x = (getWidth() - IMAGE_WIDTH) / 2;

		if (Rank.isThirdAge(rank))
		{
			Rank.paintGlow(g2, x + IMAGE_WIDTH / 2, 15, 30);
		}

		BufferedImage image = Rank.image(rank, false);

		if (image != null)
		{
			g2.drawImage(image, x, 0, IMAGE_WIDTH, IMAGE_HEIGHT, null);
		}

		g2.setFont(getFont().deriveFont(java.awt.Font.PLAIN, 14f));
		g2.setColor(ColorScheme.LIGHT_GRAY_COLOR);
		FontMetrics metrics = g2.getFontMetrics();
		String label = "Rank";
		g2.drawString(label, (getWidth() - metrics.stringWidth(label)) / 2, IMAGE_HEIGHT + metrics.getAscent() + 1);
		g2.dispose();
	}
}
