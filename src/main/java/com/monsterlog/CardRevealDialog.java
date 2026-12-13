package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * The "new card" pop-up. A card back drops in, shakes and glows, flips over and bursts into sparks in the
 * color of the card's tier. Skip (or a click) jumps to the end. It runs on a Swing timer, so it never blocks the game.
 */
final class CardRevealDialog extends JDialog
{
	private static final int SCALE = 2;
	private static final int FRAME_MS = 16;
	private static final long DROP_MS = 400;
	private static final long FLIP_MS = 350;
	private static final long BURST_MS = 900;
	private static final long MAX_WAIT_MS = 3500;

	private final MonsterLogPlugin plugin;
	private final String name;
	private final Canvas canvas = new Canvas();
	private final JButton button = new JButton("Skip");
	private final Timer timer;
	private final boolean waitForArt;
	private final double[][] sparks;

	private long elapsed = 0;
	private long flipStart = -1;
	private long startNanos;
	private boolean finished = false;

	/** Centres on the owner window, or on the screen when the owner is not visible. */
	private void centerOn(Window owner)
	{
		if (owner != null && owner.isShowing() && owner.getWidth() > 0)
		{
			int x = owner.getX() + (owner.getWidth() - getWidth()) / 2;
			int y = owner.getY() + (owner.getHeight() - getHeight()) / 2;
			setLocation(Math.max(0, x), Math.max(0, y));
		}
		else
		{
			setLocationRelativeTo(null);
		}
	}

	@Override
	public void setVisible(boolean visible)
	{
		if (visible)
		{
			centerOn(getOwner());
		}

		super.setVisible(visible);
	}

	CardRevealDialog(Window owner, MonsterLogPlugin plugin, String name)
	{
		super(owner, "Trading card", ModalityType.APPLICATION_MODAL);
		this.plugin = plugin;
		this.name = name;
		this.waitForArt = plugin.cardArtEnabled();
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		Random random = new Random(name.hashCode());
		int count = 36 + 14 * CardTile.tier(plugin.cardInfo(name)) + (plugin.cardGrade(name) != null ? 40 : 0);
		sparks = new double[count][3];

		for (double[] spark : sparks)
		{
			spark[0] = random.nextDouble() * Math.PI * 2;
			spark[1] = 70 + random.nextDouble() * 170;
			spark[2] = 2 + random.nextDouble() * 3.5;
		}

		JPanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 6));
		content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
		canvas.setBorder(OsrsStyle.sunken());
		content.add(canvas, BorderLayout.CENTER);

		JPanel south = new JPanel();
		south.setOpaque(false);
		south.add(button);
		content.add(south, BorderLayout.SOUTH);
		OsrsStyle.styleButtons(content, null);
		setContentPane(content);
		pack();
		setResizable(false);
		pack();
		centerOn(owner);

		button.addActionListener(e -> buttonClicked());
		canvas.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (!finished)
				{
					skip();
				}
			}
		});

		// Start loading the picture and facts right away so they are usually ready by the flip.
		plugin.cardPicture(name, canvas::repaint);
		plugin.cardInfo(name);

		startNanos = System.nanoTime();
		timer = new Timer(FRAME_MS, e -> advance((System.nanoTime() - startNanos) / 1_000_000));
		timer.start();
	}

	private void buttonClicked()
	{
		if (finished)
		{
			dispose();
		}
		else
		{
			skip();
		}
	}

	private void skip()
	{
		if (flipStart < 0)
		{
			flipStart = 0;
		}

		advance(flipStart + FLIP_MS + BURST_MS + 1);
	}

	@Override
	public void dispose()
	{
		timer.stop();
		super.dispose();
	}

	private boolean artReady()
	{
		return plugin.cardPicture(name, canvas::repaint) != null && plugin.cardInfo(name) != null;
	}

	private long shakeEnd()
	{
		return 1200 + 150L * CardTile.tier(plugin.cardInfo(name)) + (plugin.cardGrade(name) != null ? 500 : 0);
	}

	/** Moves the animation to the given time (milliseconds since it started). Also used by tests. */
	void advance(long ms)
	{
		elapsed = ms;

		if (flipStart < 0 && elapsed >= shakeEnd() && (!waitForArt || artReady() || elapsed >= MAX_WAIT_MS))
		{
			flipStart = elapsed;
		}

		if (!finished && flipStart >= 0 && elapsed >= flipStart + FLIP_MS + BURST_MS)
		{
			finished = true;
			timer.stop();
			button.setText("OK");
		}

		canvas.repaint();
	}

	JPanel canvas()
	{
		return canvas;
	}

	private static double ease(double t)
	{
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	private final class Canvas extends JPanel
	{
		Canvas()
		{
			setOpaque(true);
			setBackground(OsrsStyle.WELL);
			setPreferredSize(new Dimension(CardTile.WIDTH * SCALE + 40, CardTile.HEIGHT * SCALE + 70));
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			super.paintComponent(graphics);
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

			int cw = CardTile.WIDTH * SCALE;
			int ch = CardTile.HEIGHT * SCALE;
			double cx = getWidth() / 2.0;
			double cy = getHeight() / 2.0 + 10;

			BufferedImage picture = plugin.cardPicture(name, this::repaint);
			CardArt.Info info = plugin.cardInfo(name);
			Color tierColor = info == null ? new Color(240, 200, 80) : CardTile.glowColor(info);
			long t = elapsed;
			long shakeEnd = shakeEnd();

			// Where the card is and how it moves.
			double yOffset = -(1 - ease(t / (double) DROP_MS)) * ch * 0.5;
			double shake = 0;
			double tilt = 0;
			double glow;

			if (flipStart < 0)
			{
				double k = t < DROP_MS ? 0 : Math.min(1, (t - DROP_MS) / (double) Math.max(1, shakeEnd - DROP_MS));
				double wave = Math.sin(t * 0.045);
				shake = wave * 8 * k;
				tilt = wave * 0.05 * k;
				glow = 0.12 + 0.6 * k;
			}
			else
			{
				glow = Math.max(0.25, 0.95 * (1 - (t - flipStart) / 1100.0));
			}

			// The flip: the back narrows to nothing, then the front widens.
			boolean showFront = flipStart >= 0;
			double scaleX = 1;

			if (flipStart >= 0)
			{
				double u = (t - flipStart) / (double) FLIP_MS;

				if (u < 1)
				{
					showFront = u >= 0.5;
					scaleX = u < 0.5 ? 1 - ease(u * 2) : ease((u - 0.5) * 2);
				}
			}

			// Glow behind the card.
			float radius = (float) (ch * 0.75);
			Color center = new Color(tierColor.getRed(), tierColor.getGreen(), tierColor.getBlue(), (int) (170 * Math.min(1, glow)));
			Color outer = new Color(tierColor.getRed(), tierColor.getGreen(), tierColor.getBlue(), 0);
			g.setPaint(new RadialGradientPaint((float) cx, (float) cy, radius, new float[]{0f, 1f}, new Color[]{center, outer}));
			g.fillOval((int) (cx - radius), (int) (cy - radius), (int) (radius * 2), (int) (radius * 2));

			// The card.
			Graphics2D cg = (Graphics2D) g.create();
			cg.translate(cx + shake, cy + yOffset);
			cg.rotate(tilt);
			cg.scale(Math.max(0.02, scaleX), 1);
			cg.translate(-cw / 2.0, -ch / 2.0);

			if (showFront)
			{
				CardTile.paintCard(cg, cw, ch, name, plugin.cardKills(name), picture, info, false, plugin.cardGrade(name));
			}
			else
			{
				CardTile.paintSoftBack(cg, cw, ch);
			}

			cg.dispose();

			// Sparks after the flip.
			if (flipStart >= 0)
			{
				double b = (t - flipStart - FLIP_MS) / (double) BURST_MS;

				if (b > 0 && b < 1)
				{
					for (double[] spark : sparks)
					{
						double r = spark[1] * ease(b) * 1.25;
						double x = cx + Math.cos(spark[0]) * r;
						double y = cy + Math.sin(spark[0]) * r * 1.1;
						double size = spark[2] * (1 - b * 0.6);
						int alpha = (int) (255 * (1 - b));
						g.setColor(new Color(255, 255, 255, Math.max(0, alpha)));
						g.fillOval((int) (x - size), (int) (y - size), (int) (size * 2), (int) (size * 2));
						g.setColor(new Color(tierColor.getRed(), tierColor.getGreen(), tierColor.getBlue(), Math.max(0, alpha)));
						g.fillOval((int) (x - size / 2), (int) (y - size / 2), (int) size, (int) size);
					}
				}

				if (t - flipStart > FLIP_MS / 2)
				{
					g.setFont(g.getFont().deriveFont(Font.BOLD, 16f));
					FontMetrics fm = g.getFontMetrics();
					String label = "New card!";
					g.setColor(tierColor);
					g.drawString(label, (getWidth() - fm.stringWidth(label)) / 2, 26);
				}
			}

			g.dispose();
		}
	}
}
