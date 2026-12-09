package com.monsterlog;

import java.util.regex.Pattern;

/**
 * Makes names from the wiki, the starter list and the game comparable, so an
 * entry doesn't miss turning green over invisible differences: color tags,
 * non-breaking spaces, curly apostrophes, fancy dashes, doubled spaces.
 * Has no RuneLite dependencies so it can be tested on its own.
 */
final class NameUtil
{
	private static final Pattern TAGS = Pattern.compile("<[^>]*>");
	private static final Pattern SPACES = Pattern.compile("\\s+");

	private NameUtil()
	{
	}

	static String normalize(String name)
	{
		if (name == null)
		{
			return "";
		}

		String s = TAGS.matcher(name).replaceAll("");

		s = s.replace('\u00A0', ' ').replace('\u2007', ' ').replace('\u202F', ' ');
		s = s.replace('\u2018', '\'').replace('\u2019', '\'').replace('\u02BC', '\'');
		s = s.replace('\u2013', '-').replace('\u2014', '-');

		return SPACES.matcher(s).replaceAll(" ").trim();
	}
}
