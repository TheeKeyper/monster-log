package com.monsterlog;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import javax.swing.Icon;

/** The little pictures beside the names of the Overview's number boxes, drawn dot by dot from the letters below. */
enum PixelIcon implements Icon
{
	CHECK(
		"..........kk.",
		".........kggk",
		"........kggGk",
		".......kggGk.",
		"kk....kggGk..",
		"kgk..kggGk...",
		"kggkkggGk....",
		".kggggGk.....",
		"..kggGk......",
		"...kGk.......",
		"....k........"),

	CROSS(
		"kkk.....kkk",
		"krrk...krrk",
		"kRrrk.krrRk",
		".kRrrkrrRk.",
		"..kRrrrRk..",
		"...krrrk...",
		"..krrRrrk..",
		".krrRkRrrk.",
		"krrRk.kRrrk",
		"krRk...kRrk",
		"kkk.....kkk"),

	SWORD(
		".............kk.",
		"............klsk",
		"...........klsk.",
		"..........klsSk.",
		".........klsSk..",
		"...k....klsSk...",
		"..kykk.klsSk....",
		"...kyyklsSk.....",
		"...kYyysSk......",
		"....kYyyk.......",
		"...kobYyyk......",
		"..kobBkYyk......",
		".kobBk.kkYk.....",
		"kYyBk....k......",
		".kYk............",
		"..k............."),

	COINS(
		"....kkkkk....",
		"..kkyyyyykk..",
		".kyyyyyyyyyk.",
		".kYyyyyyyyYk.",
		".kkYYYYYYYkk.",
		".kykkkkkkkyk.",
		".kYyyyyyyyYk.",
		".kkYYYYYYYkk.",
		".kykkkkkkkyk.",
		".kYyyyyyyyYk.",
		"..kkYYYYYkk..",
		"....kkkkk...."),

	SKULL(
		"...kkkkkkk...",
		"..kwwwwwwwk..",
		".kwwwwwwwwWk.",
		"kwwwwwwwwwwWk",
		"kwwwwwwwwwwWk",
		"kwkkkwwwkkkWk",
		"kwkkkwwwkkkWk",
		"kwkkkwwwkkkWk",
		"kwwwwwkwwwwWk",
		".kWwwkkkwwWk.",
		"..kwwwwwwWk..",
		"..kwkwkwkWk..",
		"..kWkWkWkWk..",
		"...kkkkkkk...");

	private final String[] rows;

	PixelIcon(String... rows)
	{
		this.rows = rows;
	}

	private static Color color(char dot)
	{
		switch (dot)
		{
			case 'b':
				return new Color(120, 80, 45); // wood
			case 'B':
				return new Color(82, 54, 30); // dark wood
			case 'G':
				return new Color(45, 130, 45); // dark green
			case 'g':
				return new Color(90, 200, 90); // green
			case 'k':
				return new Color(18, 14, 10); // outline
			case 'l':
				return new Color(225, 230, 238); // shine on steel
			case 'o':
				return new Color(150, 102, 60); // light wood
			case 'R':
				return new Color(140, 40, 36); // dark red
			case 'r':
				return new Color(220, 80, 80); // red
			case 's':
				return new Color(170, 175, 185); // steel
			case 'S':
				return new Color(105, 110, 122); // steel in shadow
			case 'W':
				return new Color(170, 160, 140); // bone in shadow
			case 'w':
				return new Color(235, 228, 210); // bone
			case 'y':
				return new Color(245, 200, 70); // gold
			case 'Y':
				return new Color(180, 130, 30); // dark gold
			default:
				return null;
		}
	}

	@Override
	public void paintIcon(Component c, Graphics g, int x, int y)
	{
		for (int row = 0; row < rows.length; row++)
		{
			for (int col = 0; col < rows[row].length(); col++)
			{
				Color color = color(rows[row].charAt(col));

				if (color != null)
				{
					g.setColor(color);
					g.fillRect(x + col, y + row, 1, 1);
				}
			}
		}
	}

	@Override
	public int getIconWidth()
	{
		return rows[0].length();
	}

	@Override
	public int getIconHeight()
	{
		return rows.length;
	}
}
