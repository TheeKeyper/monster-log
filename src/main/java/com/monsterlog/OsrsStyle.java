package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.TexturePaint;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicMenuItemUI;
import net.runelite.client.ui.FontManager;

/**
 * A stone-and-parchment look for the plugin's own windows and pop-ups, in the spirit of the game's interface.
 * Everything here is drawn in code (no copied game artwork): a grainy brown panel with a raised edge, flat brown buttons,
 * and orange, yellow and white text. The window frame itself (title bar and close button) stays the system's own.
 */
final class OsrsStyle
{
	static final Color STONE = new Color(64, 55, 43);
	static final Color LIGHT = new Color(98, 88, 70);
	static final Color DARK = new Color(28, 24, 18);
	static final Color WELL = new Color(40, 34, 26);
	static final Color OUTLINE = new Color(12, 10, 8);
	static final Color BUTTON = new Color(74, 66, 50);
	static final Color BUTTON_HOVER = new Color(88, 79, 60);
	static final Color BUTTON_OFF = new Color(56, 50, 40);

	static final Color ORANGE = new Color(255, 152, 31);
	static final Color YELLOW = new Color(255, 255, 0);
	static final Color WHITE = Color.WHITE;
	static final Color TEXT = new Color(200, 190, 170);
	static final Color TEXT_OFF = new Color(130, 110, 80);
	// A button's own text color (a Color as a client property); orange when it has none.
	static final String TEXT_COLOR = "monsterlog.textColor";
	/**
	 * A button with this client property (a String) is drawn like the gold title plate on the book's cover: gold, with
	 * its name in dark brown and this smaller line under it.
	 */
	static final String GOLD_PLATE = "monsterlog.goldPlate";
	private static final Color PLATE = new Color(166, 137, 59);
	private static final Color PLATE_HOVER = new Color(182, 152, 70);
	private static final Color PLATE_LIGHT = new Color(199, 172, 94);
	private static final Color PLATE_DARK = new Color(112, 88, 30);
	private static final Color PLATE_TEXT = new Color(50, 32, 8);
	static final Color RED = new Color(240, 100, 100);

	/** What kind of pop-up this is. It only changes the color of its heading. */
	enum Kind
	{
		INFO(ORANGE), WARNING(YELLOW), ERROR(RED);

		private final Color color;

		Kind(Color color)
		{
			this.color = color;
		}
	}

	private OsrsStyle()
	{
	}

	// ---- Drawing ----

	private static TexturePaint grain;

	/** A small tile of faint random speckle, the same every time, painted over the stone color. */
	private static synchronized TexturePaint grain()
	{
		if (grain == null)
		{
			int size = 96;
			BufferedImage tile = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
			Random random = new Random(4);

			for (int y = 0; y < size; y++)
			{
				for (int x = 0; x < size; x++)
				{
					int d = random.nextInt(15) - 7;
					tile.setRGB(x, y, new Color(
						clamp(STONE.getRed() + d), clamp(STONE.getGreen() + d), clamp(STONE.getBlue() + d)).getRGB());
				}
			}

			grain = new TexturePaint(tile, new Rectangle(0, 0, size, size));
		}

		return grain;
	}

	private static int clamp(int v)
	{
		return Math.max(0, Math.min(255, v));
	}

	/** A raised (or, if sunken, pressed-in) edge. */
	static void bevel(Graphics2D g, int x, int y, int w, int h, int thickness, boolean sunken)
	{
		Color top = sunken ? DARK : LIGHT;
		Color bottom = sunken ? LIGHT : DARK;

		for (int i = 0; i < thickness; i++)
		{
			g.setColor(top);
			g.drawLine(x + i, y + i, x + w - 1 - i, y + i);
			g.drawLine(x + i, y + i, x + i, y + h - 1 - i);
			g.setColor(bottom);
			g.drawLine(x + i, y + h - 1 - i, x + w - 1 - i, y + h - 1 - i);
			g.drawLine(x + w - 1 - i, y + i, x + w - 1 - i, y + h - 1 - i);
		}

		g.setColor(OUTLINE);
		g.drawRect(x, y, w - 1, h - 1);
	}

	/** Fills the whole area with grainy stone and a raised edge. */
	static void paintStone(Graphics2D g, int w, int h)
	{
		g.setPaint(grain());
		g.fillRect(0, 0, w, h);
		bevel(g, 0, 0, w, h, 3, false);
	}

	/** A panel with the stone look. Other panels placed on it should be non-opaque. */
	static class StonePanel extends JPanel
	{
		StonePanel(LayoutManager layout)
		{
			super(layout);
			setOpaque(true);
			setBackground(STONE);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			paintStone(g2, getWidth(), getHeight());
			g2.dispose();
		}
	}

	/** A pressed-in dark area, like the box around a text field or a heading. */
	static class WellPanel extends JPanel
	{
		WellPanel(LayoutManager layout)
		{
			super(layout);
			setOpaque(false);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setColor(WELL);
			g2.fillRect(0, 0, getWidth(), getHeight());
			bevel(g2, 0, 0, getWidth(), getHeight(), 1, true);
			g2.dispose();
		}
	}

	/** The pressed-in (or raised) edge for text boxes, drop-downs and menus. */
	private static final class EdgeBorder implements Border
	{
		private final boolean sunken;

		EdgeBorder(boolean sunken)
		{
			this.sunken = sunken;
		}

		@Override
		public void paintBorder(Component c, Graphics g, int x, int y, int width, int height)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			bevel(g2, x, y, width, height, 2, sunken);
			g2.dispose();
		}

		@Override
		public java.awt.Insets getBorderInsets(Component c)
		{
			return new java.awt.Insets(3, 5, 3, 5);
		}

		@Override
		public boolean isBorderOpaque()
		{
			return true;
		}
	}

	// ---- Buttons and fields ----

	/** Flat brown stone buttons with an orange label. */
	static final class StoneButtonUI extends BasicButtonUI
	{
		private final int padV;
		private final int padH;

		StoneButtonUI()
		{
			this(7, 16);
		}

		StoneButtonUI(int padV, int padH)
		{
			this.padV = padV;
			this.padH = padH;
		}

		@Override
		public void installUI(JComponent c)
		{
			super.installUI(c);
			AbstractButton b = (AbstractButton) c;
			b.setOpaque(false);
			b.setContentAreaFilled(false);
			b.setFocusPainted(false);
			b.setRolloverEnabled(true);
			b.setBorder(BorderFactory.createEmptyBorder(padV, padH, padV, padH));
			b.setForeground(ORANGE);
		}

		@Override
		public void paint(Graphics g, JComponent c)
		{
			AbstractButton b = (AbstractButton) c;
			ButtonModel model = b.getModel();
			Graphics2D g2 = (Graphics2D) g.create();
			boolean pressed = model.isArmed() && model.isPressed();
			g2.setColor(!c.isEnabled() ? BUTTON_OFF : model.isRollover() ? BUTTON_HOVER : BUTTON);
			g2.fillRect(0, 0, c.getWidth(), c.getHeight());
			Object plateLine = c.getClientProperty(GOLD_PLATE);

			if (plateLine instanceof String)
			{
				paintPlate(g2, b, (String) plateLine, pressed);
				g2.dispose();
				return;
			}

			bevel(g2, 0, 0, c.getWidth(), c.getHeight(), 2, pressed);
			g2.dispose();
			super.paint(g, c);
		}

		/** The gold plate look: gold with a lighter and a darker edge, the name in dark brown, and the small line under it. */
		private void paintPlate(Graphics2D g, AbstractButton b, String line, boolean pressed)
		{
			int w = b.getWidth();
			int h = b.getHeight();
			g.setColor(b.getModel().isRollover() ? PLATE_HOVER : PLATE);
			g.fillRect(0, 0, w, h);

			for (int i = 0; i < 2; i++)
			{
				g.setColor(pressed ? PLATE_DARK : PLATE_LIGHT);
				g.drawLine(i, i, w - 1 - i, i);
				g.drawLine(i, i, i, h - 1 - i);
				g.setColor(pressed ? PLATE_LIGHT : PLATE_DARK);
				g.drawLine(i, h - 1 - i, w - 1 - i, h - 1 - i);
				g.drawLine(w - 1 - i, i, w - 1 - i, h - 1 - i);
			}

			g.setColor(OUTLINE);
			g.drawRect(0, 0, w - 1, h - 1);

			Font name = b.getFont();
			Font small = FontManager.getRunescapeSmallFont().deriveFont(Font.PLAIN, 16f);
			FontMetrics nameMetrics = g.getFontMetrics(name);
			FontMetrics smallMetrics = g.getFontMetrics(small);
			int shift = pressed ? 1 : 0;
			// The small line sits near the bottom, and the name in the middle of the room above it.
			int smallY = h - 7 + shift;
			int room = smallY - smallMetrics.getAscent() - 2;
			int nameY = (room - nameMetrics.getAscent()) / 2 + nameMetrics.getAscent() + 1 + shift;
			g.setColor(PLATE_TEXT);
			g.setFont(name);
			g.drawString(b.getText(), (w - nameMetrics.stringWidth(b.getText())) / 2 + shift, nameY);
			g.setFont(small);
			g.drawString(line, (w - smallMetrics.stringWidth(line)) / 2 + shift, smallY);
		}

		@Override
		protected void paintText(Graphics g, JComponent c, Rectangle textRect, String text)
		{
			AbstractButton b = (AbstractButton) c;
			ButtonModel model = b.getModel();
			FontMetrics fm = g.getFontMetrics(b.getFont());
			int shift = model.isArmed() && model.isPressed() ? 1 : 0;
			int x = textRect.x + shift;
			int y = textRect.y + fm.getAscent() + shift;
			g.setFont(b.getFont());
			g.setColor(Color.BLACK);
			g.drawString(text, x + 1, y + 1);
			Object own = c.getClientProperty(TEXT_COLOR);
			g.setColor(!c.isEnabled() ? TEXT_OFF : own instanceof Color ? (Color) own : ORANGE);
			g.drawString(text, x, y);
		}
	}

	/** Gives every button inside the component (except those inside skip) the stone look. */
	static void styleButtons(Component c, Component skip)
	{
		styleButtons(c, skip, 7, 16);
	}

	/** Same, with the empty space inside each button (top and bottom, left and right) set by the caller. */
	static void styleButtons(Component c, Component skip, int padV, int padH)
	{
		if (c == skip)
		{
			return;
		}

		if (c instanceof JButton)
		{
			((JButton) c).setUI(new StoneButtonUI(padV, padH));
		}

		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				styleButtons(child, skip, padV, padH);
			}
		}
	}

	/** Menu entries: brown stone, white words, and an orange highlight under the mouse. */
	static final class StoneMenuItemUI extends BasicMenuItemUI
	{
		@Override
		protected void installDefaults()
		{
			super.installDefaults();
			selectionBackground = BUTTON_HOVER;
			selectionForeground = ORANGE;
			disabledForeground = TEXT_OFF;
			menuItem.setOpaque(true);
			menuItem.setBackground(BUTTON);
			menuItem.setForeground(WHITE);
			menuItem.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
		}
	}

	/** Gives a pop-up menu (the right-click and More... menus) the stone look. */
	static void styleMenu(JPopupMenu menu)
	{
		menu.setBackground(BUTTON);
		menu.setBorder(new EdgeBorder(false));

		for (Component c : menu.getComponents())
		{
			if (c instanceof JMenuItem)
			{
				((JMenuItem) c).setUI(new StoneMenuItemUI());
			}
		}
	}

	/** The pressed-in edge, for boxes that sit on the stone. */
	static Border sunken()
	{
		return new EdgeBorder(true);
	}

	static void styleField(JTextField field)
	{
		field.setBackground(WELL);
		field.setForeground(WHITE);
		field.setCaretColor(ORANGE);
		field.setSelectionColor(LIGHT);
		field.setSelectedTextColor(WHITE);
		field.setBorder(new EdgeBorder(true));
	}

	static void styleCombo(JComboBox<?> combo)
	{
		combo.setBackground(WELL);
		combo.setForeground(WHITE);
		combo.setRenderer(new DefaultListCellRenderer()
		{
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus)
			{
				JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
				l.setBackground(selected ? LIGHT : WELL);
				l.setForeground(WHITE);
				l.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
				return l;
			}
		});
	}

	/** Makes panels see-through (so the stone shows) and gives labels without a color of their own the white text color. */
	static void onStone(Component c)
	{
		if (c instanceof JPanel && !(c instanceof CardTile))
		{
			((JPanel) c).setOpaque(false);
		}

		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				onStone(child);
			}
		}
	}

	// ---- Pop-ups ----

	static void info(Component parent, String title, Object message)
	{
		show(parent, title, message, Kind.INFO, "OK", null);
	}

	static void warn(Component parent, String title, Object message)
	{
		show(parent, title, message, Kind.WARNING, "OK", null);
	}

	static void error(Component parent, String title, Object message)
	{
		show(parent, title, message, Kind.ERROR, "OK", null);
	}

	/** Two buttons. Returns true if the first was pressed (Enter), false for the second, Escape or closing the window. */
	static boolean confirm(Component parent, String title, Object message, String yes, String no)
	{
		return show(parent, title, message, Kind.INFO, yes, no) == 1;
	}

	/** An OK button and one more that does something. Returns true only if that other button was pressed. */
	static boolean infoOr(Component parent, String title, Object message, String other)
	{
		return show(parent, title, message, Kind.INFO, "OK", other) == 2;
	}

	/** Asks for a line of text. Returns null if cancelled. */
	static String input(Component parent, String title, String prompt, String initial)
	{
		JTextField field = new JTextField(initial == null ? "" : initial, 22);
		styleField(field);
		field.setFont(field.getFont().deriveFont(16f));
		JPanel body = new JPanel(new BorderLayout(0, 8));
		body.setOpaque(false);
		body.add(messageComponent(prompt), BorderLayout.NORTH);
		body.add(field, BorderLayout.CENTER);

		int[] pressed = {0};
		JDialog dialog = build(parent, title, body, Kind.INFO, "OK", "Cancel", pressed);
		dialog.addWindowListener(new WindowAdapter()
		{
			@Override
			public void windowOpened(WindowEvent e)
			{
				field.requestFocusInWindow();
				field.selectAll();
			}
		});
		dialog.setVisible(true);
		String text = field.getText();
		dialog.dispose();
		return pressed[0] == 1 ? text : null;
	}

	/** Returns which button was pressed: 1 for the first, 2 for the second, 0 for Escape or closing the window. */
	private static int show(Component parent, String title, Object message, Kind kind, String yes, String no)
	{
		int[] pressed = {0};
		JComponent body = message instanceof JComponent ? (JComponent) message : messageComponent(String.valueOf(message));
		JDialog dialog = build(parent, title, body, kind, yes, no, pressed);
		dialog.setVisible(true);
		dialog.dispose();
		return pressed[0];
	}

	/** Plain text (or text starting with &lt;html&gt;) as one wrapped, white, slightly larger label. */
	private static JComponent messageComponent(String text)
	{
		String shown = text.startsWith("<html>") ? text
			: "<html><body style='width: 340px'>" + text.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>") + "</body></html>";
		JLabel label = new JLabel(shown);
		label.setForeground(WHITE);
		label.setFont(label.getFont().deriveFont(16f));
		return label;
	}

	private static JDialog build(Component parent, String title, JComponent body, Kind kind, String yes, String no, int[] pressed)
	{
		Window owner = parent instanceof Window ? (Window) parent : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		dialog.setResizable(false);

		StonePanel root = new StonePanel(new BorderLayout(0, 14));
		root.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

		WellPanel heading = new WellPanel(new BorderLayout());
		heading.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
		JLabel headingLabel = new JLabel(title, JLabel.CENTER);
		headingLabel.setForeground(kind.color);
		headingLabel.setFont(headingLabel.getFont().deriveFont(Font.BOLD, 16f));
		heading.add(headingLabel, BorderLayout.CENTER);
		root.add(heading, BorderLayout.NORTH);

		onStone(body);
		root.add(body, BorderLayout.CENTER);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 0));
		buttons.setOpaque(false);
		JButton first = new JButton(yes);
		first.addActionListener(e ->
		{
			pressed[0] = 1;
			dialog.dispose();
		});
		buttons.add(first);

		JButton second = null;

		if (no != null)
		{
			second = new JButton(no);
			second.addActionListener(e ->
			{
				pressed[0] = 2;
				dialog.dispose();
			});
			buttons.add(second);
		}

		root.add(buttons, BorderLayout.SOUTH);
		styleButtons(buttons, null);

		dialog.setContentPane(root);
		dialog.getRootPane().setDefaultButton(first);
		dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
			KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
		return dialog;
	}
}
