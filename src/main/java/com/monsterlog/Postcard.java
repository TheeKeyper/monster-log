package com.monsterlog;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;

/**
 * One of Death's postcards in the Postcards from Death window. They come with the plugin in postcards.json, so a new
 * postcard reaches players with a plugin update and nothing is downloaded.
 */
@Slf4j
final class Postcard
{
	private static final DateTimeFormatter SHOWN = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

	// Never change a postcard's id once it is out: it is how the plugin remembers which ones you have read.
	String id;
	String title;
	// When it was written, as year-month-day (2026-12-12). Only used to order postcards that arrive together;
	// the date shown is the day this player got it.
	String date;
	String heading;
	String[] message;
	String sign;

	private transient LocalDate day;
	// The day this player first got the postcard (installed the plugin, or updated to the version that brought it).
	transient LocalDate received;

	/** The date it was sent, or null if the date can't be read. */
	LocalDate day()
	{
		if (day == null && date != null)
		{
			try
			{
				day = LocalDate.parse(date.trim());
			}
			catch (DateTimeParseException e)
			{
				return null;
			}
		}

		return day;
	}

	/** The date on the postcard and its postmark: the day this player got it. */
	LocalDate sentDay()
	{
		return received != null ? received : day();
	}

	/** The date as it is shown: 12 Dec 2026. */
	String shownDate()
	{
		LocalDate d = sentDay();
		return d == null ? "" : SHOWN.format(d);
	}

	/** Reads the postcards that come with the plugin, newest first. Broken entries are skipped. */
	static List<Postcard> load(Gson gson)
	{
		List<Postcard> cards = new ArrayList<>();

		try (InputStream in = Postcard.class.getResourceAsStream("postcards.json"))
		{
			if (in == null)
			{
				return cards;
			}

			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				Postcard[] read = gson.fromJson(reader, Postcard[].class);

				if (read != null)
				{
					for (Postcard card : read)
					{
						if (card != null && card.id != null && !card.id.trim().isEmpty() && card.day() != null)
						{
							if (card.title == null)
							{
								card.title = "";
							}

							if (card.message == null)
							{
								card.message = new String[0];
							}

							cards.add(card);
						}
					}
				}
			}
		}
		catch (IOException | JsonParseException e)
		{
			log.warn("Monster Log: could not read the postcards", e);
		}

		// Newest first. New postcards go at the end of the file, so on the same day the later one counts as newer.
		java.util.Collections.reverse(cards);
		cards.sort((a, b) -> b.day().compareTo(a.day()));
		return cards;
	}
}
