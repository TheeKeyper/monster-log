package com.monsterlog;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;

/**
 * Postcards from Death: Death's postcards, oldest first. Pick one on the left to read it; click the card or press
 * Turn over to see the picture on the front. A postcard counts as read once it has been shown.
 */
final class NotesWindow extends JDialog
{
	private static final Color NEW_RED = new Color(255, 70, 50);

	private final MonsterLogPlugin plugin;
	private final DefaultListModel<Postcard> model = new DefaultListModel<>();
	private final JList<Postcard> list = new JList<>(model);
	private final JLabel summary = new JLabel();
	private final PostcardView view = new PostcardView();
	private final JButton oldestButton = new JButton("« Oldest");
	private final JButton backButton = new JButton("‹ Back");
	private final JLabel countLabel = new JLabel();
	private final JButton nextButton = new JButton("Next ›");
	private final JButton newestButton = new JButton("Newest »");
	private final JButton turnButton = new JButton("Turn over");

	NotesWindow(Window owner, MonsterLogPlugin plugin)
	{
		super(owner, "Postcards from Death", ModalityType.MODELESS);
		this.plugin = plugin;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);

		JPanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 10));
		content.setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));

		// Title and how many postcards there are.
		JLabel title = new JLabel("Postcards from Death");
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 32f));
		summary.setForeground(OsrsStyle.WHITE);
		summary.setFont(summary.getFont().deriveFont(Font.BOLD, 32f));
		JPanel titleRow = new JPanel(new BorderLayout(14, 0));
		titleRow.setOpaque(false);
		titleRow.add(title, BorderLayout.WEST);
		titleRow.add(summary, BorderLayout.CENTER);
		content.add(titleRow, BorderLayout.NORTH);

		// The postcards, oldest first, with About postcards under them.
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setBackground(OsrsStyle.WELL);
		list.setCellRenderer(new Row());
		list.addListSelectionListener(e ->
		{
			if (!e.getValueIsAdjusting())
			{
				showCard(list.getSelectedValue());
			}
		});
		// Left and right turn to the next postcard instead of moving inside the list.
		list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "none");
		list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "none");
		JScrollPane scroll = new JScrollPane(list);
		scroll.setBorder(OsrsStyle.sunken());
		scroll.getViewport().setBackground(OsrsStyle.WELL);
		scroll.setPreferredSize(new Dimension(290, 300));

		JPanel left = new JPanel(new BorderLayout(0, 10));
		left.setOpaque(false);
		left.add(scroll, BorderLayout.CENTER);
		left.add(guide(), BorderLayout.SOUTH);

		JPanel middle = new JPanel(new BorderLayout(12, 0));
		middle.setOpaque(false);
		middle.add(left, BorderLayout.WEST);
		middle.add(view, BorderLayout.CENTER);
		content.add(middle, BorderLayout.CENTER);

		// The buttons under the postcard, the same style as the Monster Log and Card collection windows.
		JPanel nav = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
		nav.setOpaque(false);
		countLabel.setForeground(Color.WHITE);
		countLabel.setFont(countLabel.getFont().deriveFont(Font.BOLD, 16f));
		nav.add(oldestButton);
		nav.add(backButton);
		nav.add(countLabel);
		nav.add(nextButton);
		nav.add(newestButton);
		nav.add(new JLabel("   "));
		nav.add(turnButton);
		JButton[] buttons = {oldestButton, backButton, nextButton, newestButton, turnButton};

		for (JButton b : buttons)
		{
			b.setFont(b.getFont().deriveFont(Font.PLAIN, 16f));
		}

		OsrsStyle.styleButtons(nav, null);

		for (JButton b : buttons)
		{
			b.setBorder(BorderFactory.createCompoundBorder(b.getBorder(), BorderFactory.createEmptyBorder(6, 10, 6, 10)));
		}

		turnButton.setPreferredSize(new Dimension(170, turnButton.getPreferredSize().height));
		oldestButton.addActionListener(e -> select(0));
		backButton.addActionListener(e -> select(list.getSelectedIndex() - 1));
		nextButton.addActionListener(e -> select(list.getSelectedIndex() + 1));
		newestButton.addActionListener(e -> select(model.getSize() - 1));
		turnButton.setToolTipText("See the other side of the postcard");
		turnButton.addActionListener(e -> view.turnOver());
		content.add(nav, BorderLayout.SOUTH);

		bindKey(KeyEvent.VK_LEFT, "olderPostcard", () -> select(list.getSelectedIndex() - 1));
		bindKey(KeyEvent.VK_RIGHT, "newerPostcard", () -> select(list.getSelectedIndex() + 1));

		setContentPane(content);

		int screenHeight = java.awt.Toolkit.getDefaultToolkit().getScreenSize().height;
		int screenWidth = java.awt.Toolkit.getDefaultToolkit().getScreenSize().width;
		setSize(Math.min(1250, screenWidth - 40), Math.min(860, screenHeight - 60));
		setMinimumSize(new Dimension(Math.min(640, screenWidth - 40), Math.min(460, screenHeight - 60)));
	}

	/** Every time the window opens it shows the oldest postcard, message side up. */
	@Override
	public void setVisible(boolean visible)
	{
		if (visible)
		{
			reload();
		}

		super.setVisible(visible);
	}

	private void reload()
	{
		model.clear();

		// The plugin keeps them newest first; the window lists them oldest first, so they read in order.
		java.util.List<Postcard> cards = plugin.postcards();

		for (int i = cards.size() - 1; i >= 0; i--)
		{
			model.addElement(cards.get(i));
		}

		if (model.isEmpty())
		{
			showCard(null);
		}
		else
		{
			list.clearSelection();
			select(0);
		}
	}

	private void select(int index)
	{
		if (index < 0 || index >= model.getSize())
		{
			return;
		}

		list.setSelectedIndex(index);
		list.ensureIndexIsVisible(index);
	}

	private void showCard(Postcard card)
	{
		view.show(card);

		if (card != null)
		{
			plugin.markPostcardRead(card);
		}

		refreshNav();
		list.repaint();
	}

	private void refreshNav()
	{
		int total = model.getSize();
		int index = list.getSelectedIndex();
		int unread = plugin.unreadPostcards();
		summary.setText(total + (total == 1 ? " postcard" : " postcards") + (unread > 0 ? ", " + unread + " new" : ""));
		countLabel.setText(total == 0 ? "No postcards yet" : "Postcard " + (index + 1) + " of " + total);
		oldestButton.setEnabled(index > 0);
		backButton.setEnabled(index > 0);
		nextButton.setEnabled(index >= 0 && index < total - 1);
		newestButton.setEnabled(index >= 0 && index < total - 1);
		turnButton.setEnabled(index >= 0);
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

	/** The About postcards box under the list. Click its title to hide or show it, like the Quick Guide. */
	private static JPanel guide()
	{
		String[][] lines = {
			{"- Postcards help build lore", "0"},
			{"around Monster Log", "1"},
			{"- Death writes to you when the", "0"},
			{"log has new updates or news", "1"},
			{"- New postcards are marked New", "0"},
			{"- Click a postcard to read it", "0"},
			{"- Click the card to turn it", "0"},
			{"over and see the picture", "1"},
		};

		JPanel box = new JPanel(new GridLayout(0, 1, 0, 2));
		box.setOpaque(false);
		Font plain = new JLabel().getFont().deriveFont(Font.PLAIN, 16f);
		int dash = new JLabel().getFontMetrics(plain).stringWidth("- ");

		for (String[] line : lines)
		{
			JLabel label = new JLabel(line[0]);
			label.setFont(plain);
			label.setForeground(OsrsStyle.TEXT);
			label.setBorder(BorderFactory.createEmptyBorder("1".equals(line[1]) ? 0 : 4, "1".equals(line[1]) ? dash : 0, 0, 0));
			box.add(label);
		}

		JLabel title = new JLabel("About postcards");
		title.setIcon(new MonsterLogPanel.HintArrowIcon(true));
		title.setIconTextGap(8);
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
		title.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		title.setToolTipText("Click to show or hide");
		title.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));

		JPanel section = new JPanel(new BorderLayout());
		section.setBackground(OsrsStyle.WELL);
		section.setBorder(BorderFactory.createCompoundBorder(OsrsStyle.sunken(), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
		section.add(title, BorderLayout.NORTH);
		section.add(box, BorderLayout.CENTER);

		title.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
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

	/** One postcard in the list: its title and date, with New on the ones not read yet. */
	private final class Row extends JPanel implements ListCellRenderer<Postcard>
	{
		private final JLabel name = new JLabel();
		private final JLabel date = new JLabel();
		private final JLabel tag = new JLabel();

		Row()
		{
			super(new BorderLayout(8, 2));
			setOpaque(true);
			setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, OsrsStyle.OUTLINE),
				BorderFactory.createEmptyBorder(8, 14, 8, 14)));
			name.setFont(name.getFont().deriveFont(Font.BOLD, 16f));
			date.setFont(date.getFont().deriveFont(Font.PLAIN, 14f));
			tag.setFont(tag.getFont().deriveFont(Font.BOLD, 14f));
			tag.setForeground(NEW_RED);
			JPanel words = new JPanel(new GridLayout(2, 1, 0, 2));
			words.setOpaque(false);
			words.add(name);
			words.add(date);
			add(words, BorderLayout.CENTER);
			add(tag, BorderLayout.EAST);
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Postcard> list, Postcard card, int index,
			boolean selected, boolean focus)
		{
			setBackground(selected ? OsrsStyle.BUTTON_HOVER : OsrsStyle.WELL);
			// The list runs oldest first, so the first postcard is #1.
			name.setText("#" + (index + 1) + "  " + card.title);
			name.setForeground(selected ? OsrsStyle.ORANGE : OsrsStyle.WHITE);
			date.setText(card.shownDate());
			date.setForeground(OsrsStyle.TEXT);
			tag.setText(plugin.isPostcardRead(card) ? "" : "New");
			return this;
		}
	}

	/** The dark well with the postcard lying on it, a little crooked. Click the card to turn it over. */
	private static final class PostcardView extends JPanel
	{
		private static final int FLIP_MILLIS = 360;
		private static final double TILT = Math.toRadians(-1.6);

		private Postcard card;
		private boolean front;
		private Timer flip;
		private long flipStart;
		private boolean flipSwapped;
		private double squeeze = 1;
		private final Rectangle2D.Double cardBounds = new Rectangle2D.Double();

		// Each side is drawn once into a picture, and redrawn only when the card or the size changes.
		private BufferedImage backImage;
		private BufferedImage frontImage;
		private int imageWidth = -1;

		PostcardView()
		{
			setOpaque(true);
			addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					if (card != null && cardBounds.contains(e.getPoint()))
					{
						turnOver();
					}
				}
			});
			addMouseMotionListener(new MouseAdapter()
			{
				@Override
				public void mouseMoved(MouseEvent e)
				{
					setCursor(Cursor.getPredefinedCursor(card != null && cardBounds.contains(e.getPoint())
						? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
				}
			});
		}

		void show(Postcard next)
		{
			if (flip != null)
			{
				flip.stop();
			}

			card = next;
			front = false;
			squeeze = 1;
			backImage = null;
			frontImage = null;
			repaint();
		}

		/** Squeezes the card to nothing and back out with the other side up. */
		void turnOver()
		{
			if (card == null || (flip != null && flip.isRunning()))
			{
				return;
			}

			flipStart = System.currentTimeMillis();
			flipSwapped = false;
			flip = new Timer(15, e -> flipStep());
			flip.start();
		}

		private void flipStep()
		{
			double t = Math.min(1, (System.currentTimeMillis() - flipStart) / (double) FLIP_MILLIS);

			if (t >= 0.5 && !flipSwapped)
			{
				flipSwapped = true;
				front = !front;
			}

			squeeze = Math.max(0.02, Math.abs(Math.cos(Math.PI * t)));

			if (t >= 1)
			{
				squeeze = 1;
				flip.stop();
			}

			repaint();
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			int w = getWidth();
			int h = getHeight();
			g.setColor(OsrsStyle.WELL);
			g.fillRect(0, 0, w, h);
			OsrsStyle.bevel(g, 0, 0, w, h, 3, true);

			if (card == null)
			{
				g.setFont(getFont().deriveFont(Font.PLAIN, 20f));
				g.setColor(OsrsStyle.TEXT);
				String none = "No postcards yet.";
				FontMetrics fm = g.getFontMetrics();
				g.drawString(none, (w - fm.stringWidth(none)) / 2, h / 2);
				g.dispose();
				return;
			}

			int cw = (int) Math.min(w * 0.86, (h - 40) * 1.5);
			int ch = (int) Math.round(cw / 1.5);

			if (cw < 60)
			{
				g.dispose();
				return;
			}

			if (cw != imageWidth)
			{
				imageWidth = cw;
				backImage = null;
				frontImage = null;
			}

			BufferedImage side;

			if (front)
			{
				if (frontImage == null)
				{
					frontImage = drawSide(cw, ch, true);
				}

				side = frontImage;
			}
			else
			{
				if (backImage == null)
				{
					backImage = drawSide(cw, ch, false);
				}

				side = backImage;
			}

			cardBounds.setRect((w - cw) / 2.0, (h - ch) / 2.0, cw, ch);
			g.translate(w / 2.0, h / 2.0);
			g.rotate(TILT);
			g.scale(squeeze, 1);
			g.drawImage(side, -cw / 2 - SHADOW_PAD, -ch / 2 - SHADOW_PAD, null);
			g.dispose();
		}

		private BufferedImage drawSide(int cw, int ch, boolean frontSide)
		{
			BufferedImage img = new BufferedImage(cw + SHADOW_PAD * 2, ch + SHADOW_PAD * 2, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.translate(SHADOW_PAD, SHADOW_PAD);

			if (frontSide)
			{
				paintFront(g, cw, ch, getFont());
			}
			else
			{
				paintBack(g, cw, ch, card, getFont());
			}

			g.dispose();
			return img;
		}
	}

	// ---- Drawing the postcard ----

	private static final int SHADOW_PAD = 12;
	private static final Color POST_INK = new Color(38, 30, 34);
	private static BufferedImage logo;
	private static boolean logoTried;

	/** The Monster Log book from the logo, for the stamp. Null if it can't be loaded. */
	private static synchronized BufferedImage logo()
	{
		if (!logoTried)
		{
			logoTried = true;

			try (InputStream in = NotesWindow.class.getResourceAsStream("monsterlog_logo.png"))
			{
				if (in != null)
				{
					logo = ImageIO.read(in);
				}
			}
			catch (IOException | RuntimeException e)
			{
				logo = null;
			}
		}

		return logo;
	}

	/** The card itself: shadow, parchment with the same grain as the Monster Log's pages, and a darker edge. */
	private static void paper(Graphics2D g, int cw, int ch)
	{
		g.setColor(new Color(0, 0, 0, 110));
		g.fillRect(6, 9, cw, ch);
		g.setColor(MonsterLogBook.PAPER);
		g.fillRect(0, 0, cw, ch);
		g.setPaint(MonsterLogBook.grain());
		g.fillRect(0, 0, cw, ch);

		for (int i = 0; i < 9; i++)
		{
			g.setColor(new Color(115, 85, 40, 11));
			g.drawRect(i, i, cw - 1 - i * 2, ch - 1 - i * 2);
		}

		g.setColor(MonsterLogBook.PAGE_DARK);
		g.setStroke(new BasicStroke(1.3f));
		g.drawRect(0, 0, cw - 1, ch - 1);
	}

	/** The message side: Death's writing on the left; stamp, postmark and address on the right. */
	private static void paintBack(Graphics2D g, int cw, int ch, Postcard card, Font base)
	{
		paper(g, cw, ch);
		double k = cw / 790.0;
		int pad = (int) Math.round(34 * k);
		int divider = (int) (cw * 0.56);

		// "POST CARD" printed across the top, like a real one.
		g.setFont(base.deriveFont(Font.BOLD, (float) (15 * k)));
		g.setColor(MonsterLogBook.PAGE_DARK);
		String printed = "P O S T   C A R D";
		g.drawString(printed, divider - g.getFontMetrics().stringWidth(printed) / 2, pad - (int) (6 * k));
		g.setStroke(new BasicStroke(1.6f));
		g.drawLine(divider, pad + (int) (12 * k), divider, ch - pad);

		// An old blood stain under the writing.
		Graphics2D sg = (Graphics2D) g.create();
		sg.clipRect(0, 0, cw, ch);
		MonsterLogBook.paintStain(sg, cw * 0.1, ch * 0.86, ch * 0.075, new Random(card.id.hashCode()), 70);
		sg.dispose();

		// Death's message, as big as fits (21 at full size, smaller for a long message).
		int textW = divider - pad * 2;
		int top = pad + (int) (28 * k);
		int bottom = ch - pad - (int) (44 * k);
		float size = (float) (21 * k);
		List<List<String>> paragraphs;
		Font bold;
		Font plain;

		while (true)
		{
			bold = base.deriveFont(Font.BOLD, size + 3);
			plain = base.deriveFont(Font.PLAIN, size);
			paragraphs = new ArrayList<>();
			FontMetrics pm = g.getFontMetrics(plain);
			int height = card.heading == null ? 0 : g.getFontMetrics(bold).getHeight() + 10;

			for (String paragraph : card.message)
			{
				List<String> lines = wrap(paragraph == null ? "" : paragraph, pm, textW);
				paragraphs.add(lines);
				height += lines.size() * (pm.getHeight() + 3) + 10;
			}

			if (top + height <= bottom || size <= 11)
			{
				break;
			}

			size -= 1;
		}

		FontMetrics bm = g.getFontMetrics(bold);
		FontMetrics pm = g.getFontMetrics(plain);
		int y = top + bm.getAscent();

		if (card.heading != null)
		{
			g.setFont(bold);
			g.setColor(MonsterLogBook.LETTER_INK);
			g.drawString(card.heading, pad, y);
			y += bm.getHeight() + 10;
		}
		else
		{
			y = top + pm.getAscent();
		}

		g.setFont(plain);
		g.setColor(MonsterLogBook.BROWN_INK);

		for (List<String> lines : paragraphs)
		{
			for (String line : lines)
			{
				g.drawString(line, pad, y);
				y += pm.getHeight() + 3;
			}

			y += 10;
		}

		if (card.sign != null)
		{
			Font signFont = base.deriveFont(Font.BOLD, (float) (24 * k));
			FontMetrics sm = g.getFontMetrics(signFont);
			g.setFont(signFont);
			g.setColor(MonsterLogBook.LETTER_INK);
			g.drawString(card.sign, divider - pad - sm.stringWidth(card.sign), ch - pad - sm.getDescent());
		}

		// The stamp in the top right corner, with the postmark half over it.
		int sw = (int) (cw * 0.13);
		int sh = (int) (sw * 1.22);
		int sx = cw - pad - sw;
		int sy = pad + (int) (8 * k);
		paintStamp(g, sx, sy, sw, sh, base);
		Graphics2D mg = (Graphics2D) g.create();
		mg.clipRect(0, 0, cw, ch);
		paintPostmark(mg, sx - sw * 0.3, sy + sh * 0.52, sh * 0.42, card.sentDay(), base);
		mg.dispose();

		// The address, in slanted writing on ruled lines.
		int ax = divider + (int) (30 * k);
		int ay = (int) (ch * 0.56);
		int gap = (int) (ch * 0.1);
		g.setColor(MonsterLogBook.PAGE_LINE.darker());
		g.setStroke(new BasicStroke(1.2f));

		for (int i = 0; i < 4; i++)
		{
			g.drawLine(ax, ay + i * gap, cw - pad, ay + i * gap);
		}

		Font addressBold = base.deriveFont(Font.BOLD, (float) (20 * k));
		Font slanted = base.deriveFont(Font.PLAIN, (float) (21 * k)).deriveFont(AffineTransform.getShearInstance(-0.22, 0));
		int lift = (int) (8 * k);
		g.setColor(MonsterLogBook.BROWN_INK);
		g.setFont(addressBold);
		g.drawString("To:", ax, ay - lift);
		int toW = g.getFontMetrics().stringWidth("To: ");
		g.setFont(slanted);
		g.drawString("The Adventurer", ax + toW, ay - lift);
		g.drawString("Keeper of the Monster Log", ax, ay + gap - lift);
		g.drawString("Somewhere in Gielinor", ax, ay + gap * 2 - lift);

		flipHint(g, cw, ch, base, MonsterLogBook.PAGE_DARK, null);
	}

	/** "Click to flip over postcard", printed small in the lower right corner. */
	private static void flipHint(Graphics2D g, int cw, int ch, Font base, Color ink, Color outline)
	{
		double k = cw / 790.0;
		String hint = "Click to flip over postcard";
		g.setFont(base.deriveFont(Font.BOLD, (float) (18 * k)));
		FontMetrics fm = g.getFontMetrics();
		int x = cw - (int) Math.round(34 * k) - fm.stringWidth(hint);
		int y = ch - (int) Math.round((outline != null ? 34 : 12) * k) - fm.getDescent();

		if (outline != null)
		{
			// On the picture: a soft shadow so it reads over the dark ground.
			g.setColor(outline);
			g.drawString(hint, x + 1, y + 1);
			g.drawString(hint, x + 1, y);
			g.setColor(ink);
			g.drawString(hint, x, y);
		}
		else
		{
			g.setColor(ink);
			g.drawString(hint, x, y);
		}
	}

	/** A 1 gp stamp with a perforated edge and the Monster Log book on it. */
	private static void paintStamp(Graphics2D g, int x, int y, int w, int h, Font base)
	{
		BufferedImage img = new BufferedImage(w + 8, h + 8, BufferedImage.TYPE_INT_ARGB);
		Graphics2D ig = img.createGraphics();
		ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		ig.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		ig.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		ig.translate(4, 4);
		ig.setColor(new Color(244, 236, 214));
		ig.fillRect(0, 0, w, h);

		int inset = Math.max(6, w / 11);
		int iw = w - inset * 2;
		int ih = h - inset * 2;
		ig.setPaint(new GradientPaint(0, inset, new Color(120, 135, 150), 0, inset + ih, new Color(60, 66, 80)));
		ig.fillRect(inset, inset, iw, ih);

		BufferedImage book = logo();

		if (book != null)
		{
			double scale = Math.min(iw * 0.7 / book.getWidth(), ih * 0.66 / book.getHeight());
			int bw = (int) (book.getWidth() * scale);
			int bh = (int) (book.getHeight() * scale);
			ig.drawImage(book, inset + (iw - bw) / 2, inset + 4, bw, bh, null);
		}

		ig.setFont(base.deriveFont(Font.BOLD, Math.max(10f, w / 8.5f)));
		FontMetrics fm = ig.getFontMetrics();
		ig.setColor(new Color(240, 220, 160));
		String value = "1 gp";
		ig.drawString(value, inset + (iw - fm.stringWidth(value)) / 2, inset + ih - 5);
		ig.setColor(new Color(40, 30, 30));
		ig.setStroke(new BasicStroke(1f));
		ig.drawRect(inset, inset, iw - 1, ih - 1);

		// Perforations: little bites out of all four edges.
		ig.setComposite(AlphaComposite.getInstance(AlphaComposite.DST_OUT));
		double r = Math.max(2.4, w / 30.0);
		int nx = (int) Math.round(w / (r * 3.2));
		int ny = (int) Math.round(h / (r * 3.2));

		for (int i = 0; i <= nx; i++)
		{
			double px = i * (double) w / nx;
			ig.fill(new Ellipse2D.Double(px - r, -r, r * 2, r * 2));
			ig.fill(new Ellipse2D.Double(px - r, h - r, r * 2, r * 2));
		}

		for (int i = 0; i <= ny; i++)
		{
			double py = i * (double) h / ny;
			ig.fill(new Ellipse2D.Double(-r, py - r, r * 2, r * 2));
			ig.fill(new Ellipse2D.Double(w - r, py - r, r * 2, r * 2));
		}

		ig.dispose();

		// A faint shadow the same shape as the stamp, then the stamp, both a little crooked.
		BufferedImage shadow = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);

		for (int yy = 0; yy < img.getHeight(); yy++)
		{
			for (int xx = 0; xx < img.getWidth(); xx++)
			{
				shadow.setRGB(xx, yy, ((img.getRGB(xx, yy) >>> 24) * 60 / 255) << 24);
			}
		}

		Graphics2D sg = (Graphics2D) g.create();
		sg.rotate(Math.toRadians(2.5), x + w / 2.0, y + h / 2.0);
		sg.drawImage(shadow, x - 2, y - 1, null);
		sg.drawImage(img, x - 4, y - 4, null);
		sg.dispose();
	}

	/** A round postmark: Postie Pete and Edgeville around the ring, the date inside, wavy lines over the stamp. */
	private static void paintPostmark(Graphics2D g, double cx, double cy, double r, java.time.LocalDate day, Font base)
	{
		int size = (int) (r * 2 + 12);
		int waveW = (int) (r * 3.0);
		BufferedImage img = new BufferedImage(size + waveW, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D ig = img.createGraphics();
		ig.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		ig.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		double ox = size / 2.0;
		double oy = size / 2.0;
		ig.setColor(POST_INK);
		ig.setStroke(new BasicStroke(2.2f));
		ig.draw(new Ellipse2D.Double(ox - r, oy - r, r * 2, r * 2));
		ig.setStroke(new BasicStroke(1.1f));
		ig.draw(new Ellipse2D.Double(ox - r * 0.62, oy - r * 0.62, r * 1.24, r * 1.24));

		Font ring = base.deriveFont(Font.BOLD, (float) (r * 0.215));
		ringText(ig, "POSTIE PETE", ring, ox, oy, r * 0.81, true);
		ringText(ig, "EDGEVILLE", ring, ox, oy, r * 0.81, false);

		if (day != null)
		{
			ig.setFont(base.deriveFont(Font.BOLD, (float) (r * 0.25)));
			FontMetrics fm = ig.getFontMetrics();
			String dayMonth = day.getDayOfMonth() + " " + day.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)
				.toUpperCase(Locale.ENGLISH);
			String year = String.valueOf(day.getYear());
			ig.drawString(dayMonth, (float) (ox - fm.stringWidth(dayMonth) / 2.0), (float) (oy - 2));
			ig.drawString(year, (float) (ox - fm.stringWidth(year) / 2.0), (float) (oy + fm.getAscent() - 1));
		}

		// Wavy cancel lines to the right.
		ig.setStroke(new BasicStroke(1.8f));

		for (int i = 0; i < 5; i++)
		{
			double ly = oy - r * 0.6 + i * r * 0.3;
			Path2D.Double wave = new Path2D.Double();
			wave.moveTo(ox + r + 6, ly);

			for (double t = 0; t <= waveW - 8; t += 2)
			{
				wave.lineTo(ox + r + 6 + t, ly + Math.sin(t / (r * 0.28)) * r * 0.07);
			}

			ig.draw(wave);
		}

		// Worn spots where the ink didn't take.
		ig.setComposite(AlphaComposite.getInstance(AlphaComposite.DST_OUT));
		Random random = new Random(5);

		for (int i = 0; i < img.getWidth() * img.getHeight() / 7; i++)
		{
			ig.setColor(new Color(0, 0, 0, 40 + random.nextInt(180)));
			int s = random.nextInt(4) == 0 ? 2 : 1;
			ig.fillRect(random.nextInt(img.getWidth()), random.nextInt(img.getHeight()), s, s);
		}

		ig.dispose();

		Graphics2D sg = (Graphics2D) g.create();
		sg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		sg.rotate(Math.toRadians(-9), cx, cy);
		sg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.72f));
		sg.drawImage(img, (int) (cx - ox), (int) (cy - oy), null);
		sg.dispose();
	}

	/** Writes words around the top or bottom of a circle, letter by letter. */
	private static void ringText(Graphics2D g, String text, Font font, double cx, double cy, double radius, boolean top)
	{
		g.setFont(font);
		FontMetrics fm = g.getFontMetrics();
		double total = 0;

		for (char c : text.toCharArray())
		{
			total += fm.charWidth(c) + 1;
		}

		double angle = top ? -Math.PI / 2 - total / radius / 2 : Math.PI / 2 + total / radius / 2;

		for (char c : text.toCharArray())
		{
			double width = fm.charWidth(c) + 1;
			double half = width / 2 / radius;
			double a = top ? angle + half : angle - half;
			Graphics2D cg = (Graphics2D) g.create();
			cg.translate(cx + Math.cos(a) * radius, cy + Math.sin(a) * radius);
			cg.rotate(top ? a + Math.PI / 2 : a - Math.PI / 2);
			cg.drawString(String.valueOf(c), (float) (-fm.charWidth(c) / 2.0), fm.getAscent() / 2.6f);
			cg.dispose();
			angle = top ? angle + width / radius : angle - width / radius;
		}
	}

	/** The picture side: "Greetings from Death's Domain" beside Death holding the log. */
	private static void paintFront(Graphics2D g, int cw, int ch, Font base)
	{
		paper(g, cw, ch);
		int m = (int) Math.round(cw * 0.028);
		int pw = cw - m * 2;
		int ph = ch - m * 2;
		Shape frame = new RoundRectangle2D.Double(m, m, pw, ph, 10, 10);
		Graphics2D pg = (Graphics2D) g.create();
		pg.clip(frame);
		pg.setPaint(new GradientPaint(0, m, new Color(54, 24, 70), 0, m + ph, new Color(18, 12, 22)));
		pg.fill(frame);

		// A soft glow behind Death and dark ground under him.
		pg.setPaint(new RadialGradientPaint(new Point2D.Double(m + pw * 0.7, m + ph * 0.55), (float) (ph * 0.6),
			new float[]{0f, 1f}, new Color[]{new Color(150, 120, 190, 90), new Color(150, 120, 190, 0)}));
		pg.fill(frame);
		pg.setColor(new Color(10, 8, 12, 170));
		pg.fill(new Ellipse2D.Double(m - pw * 0.2, m + ph * 0.86, pw * 1.4, ph * 0.5));

		BufferedImage death = MonsterLogBook.deathPicture();

		if (death != null)
		{
			double scale = ph * 0.94 / death.getHeight();
			int dw = (int) (death.getWidth() * scale);
			int dh = (int) (death.getHeight() * scale);
			pg.drawImage(death, (int) (m + pw * 0.7 - dw / 2.0), m + ph - dh + 4, dw, dh, null);
		}

		// The greeting on the left.
		Font small = base.deriveFont(Font.BOLD, (float) (ph * 0.085));
		Font big = base.deriveFont(Font.BOLD, (float) (ph * 0.17));
		int tx = m + (int) (pw * 0.06);
		int ty = m + (int) (ph * 0.3);
		pg.setFont(small);
		outlined(pg, "Greetings from", tx, ty, new Color(235, 220, 180));
		pg.setFont(big);
		outlined(pg, "DEATH'S", tx, ty + (int) (ph * 0.19), OsrsStyle.ORANGE);
		outlined(pg, "DOMAIN", tx, ty + (int) (ph * 0.37), OsrsStyle.ORANGE);
		pg.setFont(base.deriveFont(Font.BOLD, (float) (ph * 0.06)));
		outlined(pg, "Wish you were dead.", tx, m + (int) (ph * 0.86), new Color(220, 205, 170));
		pg.dispose();

		flipHint(g, cw, ch, base, new Color(220, 205, 170), new Color(0, 0, 0, 200));

		g.setColor(new Color(40, 25, 20));
		g.setStroke(new BasicStroke(1.5f));
		g.draw(frame);
	}

	/** Words with a dark outline, like the game's own titles. */
	private static void outlined(Graphics2D g, String s, int x, int y, Color fill)
	{
		g.setColor(new Color(10, 6, 8));

		for (int dx = -2; dx <= 2; dx++)
		{
			for (int dy = -2; dy <= 2; dy++)
			{
				if (dx != 0 || dy != 0)
				{
					g.drawString(s, x + dx, y + dy);
				}
			}
		}

		g.setColor(fill);
		g.drawString(s, x, y);
	}

	/** Splits words into lines that fit the width. */
	private static List<String> wrap(String text, FontMetrics fm, int width)
	{
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();

		for (String word : text.split(" "))
		{
			String next = line.length() == 0 ? word : line + " " + word;

			if (fm.stringWidth(next) > width && line.length() > 0)
			{
				lines.add(line.toString());
				line = new StringBuilder(word);
			}
			else
			{
				line = new StringBuilder(next);
			}
		}

		if (line.length() > 0)
		{
			lines.add(line.toString());
		}

		return lines;
	}
}
