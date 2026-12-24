package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import net.runelite.client.ui.FontManager;

/**
 * Every Monster Log setting in one window, in the side panel's stone style. These are the same settings as on
 * RuneLite's own settings page: a change in either place shows in the other.
 */
final class SettingsWindow extends JDialog
{
	private final MonsterLogPlugin plugin;
	// Puts each control back to what is saved, after a change on RuneLite's settings page or a reset.
	private final List<Runnable> loaders = new ArrayList<>();
	// The settings this window shows, for Reset to defaults.
	private final List<String> keys = new ArrayList<>();
	private boolean loading = false;

	SettingsWindow(Window owner, MonsterLogPlugin plugin)
	{
		super(owner, "Death's Monster Log settings", ModalityType.MODELESS);
		this.plugin = plugin;
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		MonsterLogConfig config = plugin.config();

		OsrsStyle.StonePanel content = new OsrsStyle.StonePanel(new BorderLayout(0, 12));
		content.setBorder(BorderFactory.createEmptyBorder(12, 16, 14, 16));

		// The title in the middle with the X on the right, like Death's Monster Log.
		JLabel title = new JLabel("Death's Monster Log Settings", SwingConstants.CENTER);
		title.setForeground(OsrsStyle.ORANGE);
		title.setFont(FontManager.getRunescapeBoldFont().deriveFont(34f));
		MonsterLogWindow.CloseButton close = new MonsterLogWindow.CloseButton();
		close.addActionListener(e -> dispose());
		JPanel closeHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
		closeHolder.setOpaque(false);
		closeHolder.add(close);
		closeHolder.setPreferredSize(new Dimension(44, 40));
		// A spacer as wide as the X keeps the title in the middle.
		JPanel spacer = new JPanel();
		spacer.setOpaque(false);
		spacer.setPreferredSize(new Dimension(44, 40));
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setOpaque(false);
		titleRow.add(spacer, BorderLayout.WEST);
		titleRow.add(title, BorderLayout.CENTER);
		titleRow.add(closeHolder, BorderLayout.EAST);
		content.add(titleRow, BorderLayout.NORTH);

		JPanel left = column();
		left.add(section("Monster list",
			tick("downloadList", "Download updated monster list",
				"Checks the OSRS Wiki for new monster and NPC names about once a week. "
					+ "The wiki's server can see your IP address. No account, character or game data is sent.",
				config::downloadList)));
		left.add(Box.createVerticalStrut(10));
		left.add(section("Notifications",
			tick("showBanner", "Show banner", "Show a banner on screen with the monster's name the first time you log it",
				config::showBanner),
			stepper("bannerSeconds", "Banner duration", "How long each banner stays on screen", config::bannerSeconds,
				2, 10, "s"),
			tick("announceNewKill", "Chat message", "Also send a chat message the first time you kill a new type of monster",
				config::announceNewKill),
			tick("playSound", "Play sound", "Play a sound the first time you log a monster. Uses the game's sound effect volume.",
				config::playSound),
			choice("soundChoice", "Sound", "Which sound to play. Picking one plays a preview.", NewEntrySound.values(),
				config::soundChoice, null)));
		left.add(Box.createVerticalStrut(10));
		left.add(section("Ground markers",
			tick("markUnlogged", "Circle unlogged monsters",
				"Draw a thin circle on the ground under monsters/NPCs that are on your log but not green logged yet",
				config::markUnlogged),
			choice("markColor", "Circle color", "The color of the circle", MonsterLogConfig.MarkColor.values(),
				config::markColor, MonsterLogConfig.MarkColor::getColor),
			stepper("markBrightness", "Circle brightness", "How bright the circle is, from 1 (faintest) to 5 (brightest)",
				config::markBrightness, 1, 5, ""),
			stepper("markThickness", "Circle thickness", "How thick the circle's ring is, from 1 (thinnest) to 5 (thickest)",
				config::markThickness, 1, 5, ""),
			tick("markFill", "Fill circle", "Also fill in the circle with a very faint shade of its color", config::markFill)));
		left.add(Box.createVerticalGlue());

		JPanel right = column();
		right.add(section("Card collection",
			tick("showCards", "Show card collection",
				"Shows the Cards button, the card book and other card info. "
					+ "When off, you still earn cards and points, and they stay saved.",
				config::showCards),
			tick("downloadCardArt", "Download card pictures",
				"Downloads each card's monster picture once from the OSRS Wiki and saves it on your computer. "
					+ "The wiki's server can see your IP address. No account, character or game data is sent.",
				config::downloadCardArt),
			tick("rollAnimation", "Card grading animation", "Play a short animation when you grade a card",
				config::rollAnimation)));
		right.add(Box.createVerticalStrut(10));
		right.add(section("Postcards from Death",
			tick("showPostcards", "Show Postcards from Death",
				"Shows Death's Postcards in the More... menu. When off, new postcards are still saved for you.", config::showPostcards)));
		right.add(Box.createVerticalStrut(10));
		right.add(section("Deaths",
			tick("showDeaths", "Show deaths",
				"Shows your deaths, and what killed you. Deaths are still counted while this is off.", config::showDeaths)));
		right.add(Box.createVerticalStrut(10));
		right.add(section("On-screen tracker",
			tick("showTracker", "Show on-screen tracker",
				"Shows a line above the chat box with your progress, total kills, loot value and deaths. "
					+ "Hold Alt and drag it to move it.", config::showTracker)));
		right.add(Box.createVerticalStrut(10));
		right.add(section("Windows",
			tick("skipBookOpening", "Skip Monster Log book opening", "Open Death's Monster Log straight to the log, without the book opening",
				config::skipBookOpening),
			tick("skipCardOpening", "Skip Card Collection book opening",
				"Open Death's Card Collection straight to the cards, without the book opening", config::skipCardOpening)));
		right.add(Box.createVerticalGlue());

		JPanel columns = new JPanel(new GridLayout(1, 2, 12, 0));
		columns.setOpaque(false);
		columns.add(left);
		columns.add(right);
		content.add(columns, BorderLayout.CENTER);

		// Where the same settings are in RuneLite, and the buttons.
		JLabel note = new JLabel("<html><body style='width: 800px'>These are the same settings as on RuneLite's own "
			+ "settings page. To find them there: click the wrench icon on RuneLite's side bar, type <b>Monster Log</b> "
			+ "in the search box, then click the gear next to it. A change in one place shows in the other.</body></html>");
		note.setForeground(OsrsStyle.TEXT);
		note.setFont(font(Font.PLAIN));

		JButton reset = new JButton("Reset to defaults");
		reset.addActionListener(e -> resetAll());
		JButton closeButton = new JButton("Close");
		closeButton.addActionListener(e -> dispose());
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 16, 0));
		buttons.setOpaque(false);
		buttons.add(reset);
		buttons.add(closeButton);
		OsrsStyle.styleButtons(buttons, null);
		reset.setFont(font(Font.PLAIN));
		closeButton.setFont(font(Font.PLAIN));

		JPanel bottom = new JPanel(new BorderLayout(0, 10));
		bottom.setOpaque(false);
		bottom.add(note, BorderLayout.CENTER);
		bottom.add(buttons, BorderLayout.SOUTH);
		content.add(bottom, BorderLayout.SOUTH);

		// Scrolls only if the screen is too small for everything.
		JScrollPane scroll = new JScrollPane(content, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
			ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
		scroll.setBorder(BorderFactory.createEmptyBorder());
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		setContentPane(scroll);

		reload();
		pack();
	}

	/** Whether this window shows that setting. */
	boolean shows(String key)
	{
		return keys.contains(key);
	}

	/** Shows what is saved now. Called after a change on RuneLite's settings page. */
	void reload()
	{
		loading = true;

		try
		{
			for (Runnable loader : loaders)
			{
				loader.run();
			}
		}
		finally
		{
			loading = false;
		}
	}

	/** Makes the window no taller than the screen (without the taskbar), then centers it on the side panel's window. */
	void placeOnScreen(Component near)
	{
		pack();
		GraphicsConfiguration screen = near != null ? near.getGraphicsConfiguration() : getGraphicsConfiguration();

		if (screen != null)
		{
			Rectangle bounds = screen.getBounds();
			Insets edges = Toolkit.getDefaultToolkit().getScreenInsets(screen);
			int width = Math.min(getWidth(), bounds.width - edges.left - edges.right);
			int height = Math.min(getHeight(), bounds.height - edges.top - edges.bottom);
			setSize(width, height);
		}

		setLocationRelativeTo(near);
	}

	private void resetAll()
	{
		if (!OsrsStyle.confirm(this, "Reset to defaults",
			"Put every Monster Log setting back to how it started? Your log, cards and postcards are not changed.",
			"Reset", "Cancel"))
		{
			return;
		}

		for (String key : keys)
		{
			plugin.resetSetting(key);
		}

		reload();
	}

	/** Saves a setting, unless it is only being shown or hasn't changed. */
	private void save(String key, Object value, Object saved)
	{
		if (!loading && !Objects.equals(value, saved))
		{
			plugin.setSetting(key, value);
		}
	}

	private static Font font(int style)
	{
		return FontManager.getRunescapeFont().deriveFont(style, 20f);
	}

	private static JPanel column()
	{
		JPanel column = new JPanel();
		column.setOpaque(false);
		column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
		return column;
	}

	/** A dark box with an orange heading and its settings under it. */
	private static JComponent section(String name, JComponent... rows)
	{
		OsrsStyle.WellPanel box = new OsrsStyle.WellPanel(new BorderLayout());
		box.setBorder(BorderFactory.createEmptyBorder(8, 4, 10, 4));
		JLabel heading = new JLabel(name);
		heading.setForeground(OsrsStyle.ORANGE);
		heading.setFont(font(Font.BOLD));
		heading.setBorder(BorderFactory.createEmptyBorder(0, 12, 4, 12));
		box.add(heading, BorderLayout.NORTH);

		JPanel list = new JPanel(new GridLayout(0, 1, 0, 0));
		list.setOpaque(false);
		for (JComponent row : rows)
		{
			list.add(row);
		}

		box.add(list, BorderLayout.CENTER);
		// Each box stays its own height, so the boxes in a column don't stretch.
		box.setMaximumSize(new Dimension(Integer.MAX_VALUE, box.getPreferredSize().height));
		box.setAlignmentX(Component.LEFT_ALIGNMENT);
		return box;
	}

	/** A setting's name on the left with its control on the right. The name shows the setting's description on hover. */
	private static JPanel row(String name, String description, JComponent control)
	{
		JPanel row = new JPanel(new BorderLayout(10, 0));
		row.setOpaque(false);
		row.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
		JLabel label = new JLabel(name);
		label.setForeground(OsrsStyle.TEXT);
		label.setFont(font(Font.PLAIN));
		label.setToolTipText(description);
		control.setToolTipText(description);
		row.add(label, BorderLayout.CENTER);
		row.add(control, BorderLayout.EAST);
		return row;
	}

	/** An on/off setting, with the same tick box as Death's Monster Log. Clicking its name ticks it too. */
	private JComponent tick(String key, String name, String description, Supplier<Boolean> saved)
	{
		JCheckBox box = new JCheckBox();
		box.setOpaque(false);
		box.setFocusPainted(false);
		box.setIcon(new Bigger(new MonsterLogWindow.TickIcon(false)));
		box.setSelectedIcon(new Bigger(new MonsterLogWindow.TickIcon(true)));
		box.setBorder(BorderFactory.createEmptyBorder());
		box.setPreferredSize(new Dimension(28, 28));
		box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		box.addActionListener(e -> save(key, box.isSelected(), saved.get()));

		keys.add(key);
		loaders.add(() -> box.setSelected(saved.get()));

		JPanel row = row(name, description, box);
		row.getComponent(0).addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				box.doClick(0);
			}
		});
		return row;
	}

	/** A number setting, with - and + buttons on either side of it. */
	private JComponent stepper(String key, String name, String description, IntSupplier saved, int min, int max, String unit)
	{
		JButton minus = new JButton("-");
		JButton plus = new JButton("+");
		JLabel value = new JLabel("", SwingConstants.CENTER);
		value.setForeground(OsrsStyle.WHITE);
		value.setFont(font(Font.PLAIN));

		OsrsStyle.WellPanel well = new OsrsStyle.WellPanel(new BorderLayout());
		well.setPreferredSize(new Dimension(84, 32));
		well.add(value);

		JPanel control = new JPanel(new BorderLayout(4, 0));
		control.setOpaque(false);
		control.add(minus, BorderLayout.WEST);
		control.add(well, BorderLayout.CENTER);
		control.add(plus, BorderLayout.EAST);
		OsrsStyle.styleButtons(control, null, 3, 10);
		minus.setFont(font(Font.BOLD));
		plus.setFont(font(Font.BOLD));
		minus.setToolTipText("Less");
		plus.setToolTipText("More");

		Runnable load = () ->
		{
			int number = Math.max(min, Math.min(max, saved.getAsInt()));
			value.setText(number + unit);
			minus.setEnabled(number > min);
			plus.setEnabled(number < max);
		};

		minus.addActionListener(e -> step(key, saved, min, max, -1, load));
		plus.addActionListener(e -> step(key, saved, min, max, 1, load));

		keys.add(key);
		loaders.add(load);
		return row(name, description, control);
	}

	private void step(String key, IntSupplier saved, int min, int max, int by, Runnable load)
	{
		int now = saved.getAsInt();
		int next = Math.max(min, Math.min(max, now + by));
		save(key, next, now);
		load.run();
	}

	/** A setting picked from a list. With colors, each choice shows a small square of its color. */
	private <E> JComponent choice(String key, String name, String description, E[] options, Supplier<E> saved,
		Function<E, Color> colorOf)
	{
		JComboBox<E> combo = new JComboBox<>(options);
		OsrsStyle.styleCombo(combo);
		combo.setFocusable(false);
		combo.setFont(font(Font.PLAIN));
		combo.setPreferredSize(new Dimension(190, 32));

		if (colorOf != null)
		{
			combo.setRenderer(new DefaultListCellRenderer()
			{
				@Override
				@SuppressWarnings("unchecked")
				public Component getListCellRendererComponent(JList<?> list, Object option, int index, boolean selected,
					boolean focus)
				{
					JLabel label = (JLabel) super.getListCellRendererComponent(list, option, index, selected, focus);
					label.setBackground(selected ? OsrsStyle.LIGHT : OsrsStyle.WELL);
					label.setForeground(OsrsStyle.WHITE);
					label.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
					label.setIcon(option == null ? null : new Swatch(colorOf.apply((E) option)));
					label.setIconTextGap(6);
					return label;
				}
			});
		}

		combo.addActionListener(e -> save(key, combo.getSelectedItem(), saved.get()));

		keys.add(key);
		loaders.add(() -> combo.setSelectedItem(saved.get()));
		return row(name, description, combo);
	}

	/** The tick box from Death's Monster Log, drawn a third bigger so it is easier to see here. */
	private static final class Bigger implements Icon
	{
		private static final double SCALE = 4 / 3.0;
		private final Icon icon;

		Bigger(Icon icon)
		{
			this.icon = icon;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.translate(x, y);
			g2.scale(SCALE, SCALE);
			icon.paintIcon(c, g2, 0, 0);
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return (int) Math.round(icon.getIconWidth() * SCALE);
		}

		@Override
		public int getIconHeight()
		{
			return (int) Math.round(icon.getIconHeight() * SCALE);
		}
	}

	/** A small square of a color, with a dark outline. */
	private static final class Swatch implements Icon
	{
		private final Color color;

		Swatch(Color color)
		{
			this.color = color;
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			g.setColor(color);
			g.fillRect(x, y + 1, 15, 15);
			g.setColor(OsrsStyle.OUTLINE);
			g.drawRect(x, y + 1, 15, 15);
		}

		@Override
		public int getIconWidth()
		{
			return 17;
		}

		@Override
		public int getIconHeight()
		{
			return 17;
		}
	}
}
