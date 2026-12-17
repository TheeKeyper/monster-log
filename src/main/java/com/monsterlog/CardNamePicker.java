package com.monsterlog;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Locale;
import javax.swing.AbstractAction;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** The pop-up for choosing a card by name: type part of a name and the matching monsters are listed under it. */
final class CardNamePicker extends JPanel
{
	private final List<String> names;
	private final JTextField field = new JTextField(24);
	private DefaultListModel<String> matches = new DefaultListModel<>();
	private final JList<String> list = new JList<String>(matches)
	{
		// Clicking the empty space under the names picks nothing (normally it would pick the last name).
		@Override
		public int locationToIndex(Point location)
		{
			int index = super.locationToIndex(location);
			Rectangle row = index < 0 ? null : getCellBounds(index, index);
			return row == null || location.y >= row.y + row.height ? -1 : index;
		}
	};
	private final JLabel picked = new JLabel();

	private CardNamePicker(String prompt, String warning, List<String> names)
	{
		super(new BorderLayout(0, 8));
		this.names = names;

		JPanel top = new JPanel(new BorderLayout(0, 8));
		JPanel words = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
		words.add(line(prompt, OsrsStyle.WHITE));

		if (warning != null)
		{
			words.add(line(warning, OsrsStyle.RED));
		}

		OsrsStyle.styleField(field);
		field.setFont(field.getFont().deriveFont(16f));
		top.add(words, BorderLayout.NORTH);
		top.add(field, BorderLayout.CENTER);

		list.setFont(list.getFont().deriveFont(Font.PLAIN, 16f));
		list.setBackground(OsrsStyle.WELL);
		list.setForeground(OsrsStyle.TEXT);
		list.setSelectionBackground(OsrsStyle.BUTTON_HOVER);
		list.setSelectionForeground(OsrsStyle.ORANGE);
		list.setFixedCellHeight(24);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setFocusable(false);
		list.setBorder(javax.swing.BorderFactory.createEmptyBorder(2, 6, 2, 6));
		JScrollPane scroll = new JScrollPane(list,
			ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(OsrsStyle.sunken());
		scroll.getViewport().setBackground(OsrsStyle.WELL);
		scroll.setPreferredSize(new Dimension(360, 220));

		picked.setFont(picked.getFont().deriveFont(Font.BOLD, 16f));
		picked.setForeground(OsrsStyle.ORANGE);

		add(top, BorderLayout.NORTH);
		add(scroll, BorderLayout.CENTER);
		add(picked, BorderLayout.SOUTH);

		field.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				showMatches();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				showMatches();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				showMatches();
			}
		});
		list.addListSelectionListener(e -> showPicked());
		list.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				JButton ok = getRootPane().getDefaultButton();

				// Double-clicking a name is the same as picking it and pressing the first button.
				if (e.getClickCount() == 2 && list.locationToIndex(e.getPoint()) >= 0 && ok != null)
				{
					ok.doClick();
				}
			}
		});
		bindArrow("UP", -1);
		bindArrow("DOWN", 1);

		// Ready to type as soon as the pop-up opens.
		addHierarchyListener(e ->
		{
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing())
			{
				SwingUtilities.invokeLater(field::requestFocusInWindow);
			}
		});

		showMatches();
	}

	/** Asks for one of the names. Returns it exactly as it is in the list, or null if cancelled. */
	static String pick(Component parent, String title, String prompt, String warning, List<String> names, String yes)
	{
		CardNamePicker picker = new CardNamePicker(prompt, warning, names);

		while (OsrsStyle.confirm(parent, title, picker, yes, "Cancel"))
		{
			String name = picker.list.getSelectedValue();

			if (name != null)
			{
				return name;
			}

			OsrsStyle.info(parent, title, "Pick a monster from the list first. You can only pick monsters you've green logged "
				+ "and don't have a card for yet.");
		}

		return null;
	}

	private static JLabel line(String text, java.awt.Color color)
	{
		JLabel label = new JLabel(text);
		label.setForeground(color);
		label.setFont(label.getFont().deriveFont(16f));
		return label;
	}

	/** Names starting with what was typed come first, then names that have it anywhere. The top one is picked. */
	private void showMatches()
	{
		String typed = NameUtil.normalize(field.getText()).toLowerCase(Locale.ROOT);
		// A new list each time: filling the one on screen name by name is slow when the log is nearly finished.
		matches = new DefaultListModel<>();

		for (String name : names)
		{
			if (name.toLowerCase(Locale.ROOT).startsWith(typed))
			{
				matches.addElement(name);
			}
		}

		for (String name : names)
		{
			String lower = name.toLowerCase(Locale.ROOT);

			if (!lower.startsWith(typed) && lower.contains(typed))
			{
				matches.addElement(name);
			}
		}

		list.setModel(matches);

		// Nothing is picked until something is typed or clicked.
		if (!typed.isEmpty() && !matches.isEmpty())
		{
			select(0);
		}

		showPicked();
	}

	private void showPicked()
	{
		String name = list.getSelectedValue();
		picked.setText(name != null ? "Picked: " + name : matches.isEmpty() ? "No match" : "Nothing picked yet");
	}

	private void select(int index)
	{
		list.setSelectedIndex(index);
		list.ensureIndexIsVisible(index);
	}

	/** The up and down arrow keys move through the names while the cursor stays in the text box. */
	private void bindArrow(String key, int step)
	{
		field.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), key);
		field.getActionMap().put(key, new AbstractAction()
		{
			@Override
			public void actionPerformed(ActionEvent e)
			{
				if (!matches.isEmpty())
				{
					select(Math.max(0, Math.min(matches.size() - 1, list.getSelectedIndex() + step)));
				}
			}
		});
	}
}
