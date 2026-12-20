package com.monsterlog;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Filepath;

/**
 * Saves each OSRS account's log in RuneLite's per-account settings (so it
 * follows RuneLite's profile sync), plus a safety copy on disk that is
 * rewritten after every change. If the settings are ever empty, damaged or
 * older than that copy (RuneLite can lose its last few minutes of settings if
 * it is closed suddenly, for example by a crash or IntelliJ's Stop button),
 * the log is restored from that copy.
 */
@Slf4j
@Singleton
public class MonsterLogStorage
{
	private static final String GROUP = "monsterlog";
	private static final String KEY_KILLS = "kills";
	private static final String KEY_HIDDEN = "hidden";
	private static final String KEY_CUSTOM = "custom";
	private static final String KEY_DONE_AT = "doneAt";
	private static final String KEY_LOOT = "loot";
	private static final String KEY_POINTED = "pointed";
	private static final String KEY_CARDS = "cards";
	private static final String KEY_GRADED = "gradedCards";
	private static final String KEY_FREE_GRADES = "freeGrades";
	private static final String KEY_STARTER_GIVEN = "starterCardsGiven";
	private static final String KEY_JARS = "implingJars";
	private static final String KEY_DEATHS = "deaths";
	private static final String KEY_UNKNOWN_DEATHS = "unknownDeaths";
	// When the log was last saved, to compare with the safety copy on disk.
	private static final String KEY_SAVED_AT = "savedAt";
	// Which of Death's postcards have been read. Shared by every account, since it's the player who reads them.
	private static final String KEY_POSTCARDS_READ = "postcardsRead";
	// The day each postcard first arrived (as a day number), so its date stays the same.
	private static final String KEY_POSTCARDS_RECEIVED = "postcardsReceived";

	private static final Type KILLS_TYPE = new TypeToken<Map<String, Integer>>()
	{
	}.getType();
	private static final Type TIMES_TYPE = new TypeToken<Map<String, Long>>()
	{
	}.getType();
	private static final Type GRADED_TYPE = new TypeToken<Map<String, CardBook.Graded>>()
	{
	}.getType();
	private static final Type SET_TYPE = new TypeToken<Set<String>>()
	{
	}.getType();

	private final ConfigManager configManager;
	private final ScheduledExecutorService executor;
	private final Gson gson;
	private Filepath backupDir;
	private final Map<Filepath, String> pendingBackups = new HashMap<>();
	private boolean flushScheduled = false;

	@Inject
	public MonsterLogStorage(ConfigManager configManager, ScheduledExecutorService executor, Gson gson)
	{
		this.configManager = configManager;
		this.executor = executor;
		this.gson = gson;
	}

	/** Sets the plugin's data folder (from Plugin#getPluginDirectory). Call once at startup. */
	void init(Filepath pluginDirectory)
	{
		this.backupDir = pluginDirectory.joinSegment("backups");
	}

	/** True once RuneLite knows which OSRS account is logged in. */
	boolean hasAccount()
	{
		return configManager.getRSProfileKey() != null;
	}

	/** Loads the current account's log, restoring from the safety copy if needed. */
	LogData load()
	{
		LogData data = new LogData();

		String killsJson = get(KEY_KILLS);
		String hiddenJson = get(KEY_HIDDEN);
		String customJson = get(KEY_CUSTOM);

		boolean empty = killsJson == null && hiddenJson == null && customJson == null;
		boolean damaged = false;

		if (killsJson != null)
		{
			try
			{
				Map<String, Integer> loaded = gson.fromJson(killsJson, KILLS_TYPE);
				if (loaded != null)
				{
					for (Map.Entry<String, Integer> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.kills.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				damaged = true;
				stash(KEY_KILLS, killsJson);
			}
		}

		// The first-done dates are a nice extra: if they can't be read, the rest still loads.
		String doneAtJson = get(KEY_DONE_AT);

		if (doneAtJson != null)
		{
			try
			{
				Map<String, Long> loaded = gson.fromJson(doneAtJson, TIMES_TYPE);

				if (loaded != null)
				{
					for (Map.Entry<String, Long> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.doneAt.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				stash(KEY_DONE_AT, doneAtJson);
			}
		}

		// Loot values are a nice extra too: if they can't be read, the rest still loads.
		String lootJson = get(KEY_LOOT);

		if (lootJson != null)
		{
			try
			{
				Map<String, Long> loaded = gson.fromJson(lootJson, TIMES_TYPE);

				if (loaded != null)
				{
					for (Map.Entry<String, Long> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.loot.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				stash(KEY_LOOT, lootJson);
			}
		}

		// Impling jars the player caught and hasn't looted yet.
		String jarsJson = get(KEY_JARS);

		if (jarsJson != null)
		{
			try
			{
				Map<String, Integer> loaded = gson.fromJson(jarsJson, KILLS_TYPE);

				if (loaded != null)
				{
					for (Map.Entry<String, Integer> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.jars.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				damaged = true;
				stash(KEY_JARS, jarsJson);
			}
		}

		// How many times each monster has killed the player, and the deaths that weren't put on a monster.
		String deathsJson = get(KEY_DEATHS);

		if (deathsJson != null)
		{
			try
			{
				Map<String, Integer> loaded = gson.fromJson(deathsJson, KILLS_TYPE);

				if (loaded != null)
				{
					for (Map.Entry<String, Integer> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.deaths.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				damaged = true;
				stash(KEY_DEATHS, deathsJson);
			}
		}

		String unknownDeathsText = get(KEY_UNKNOWN_DEATHS);

		if (unknownDeathsText != null)
		{
			try
			{
				data.unknownDeaths = Math.max(0, Integer.parseInt(unknownDeathsText.trim()));
			}
			catch (NumberFormatException e)
			{
				damaged = true;
				stash(KEY_UNKNOWN_DEATHS, unknownDeathsText);
			}
		}

		data.starterGiven = "true".equalsIgnoreCase(get(KEY_STARTER_GIVEN));

		// Graded cards.
		String gradedJson = get(KEY_GRADED);

		if (gradedJson != null)
		{
			try
			{
				Map<String, CardBook.Graded> loaded = gson.fromJson(gradedJson, GRADED_TYPE);

				if (loaded != null)
				{
					for (Map.Entry<String, CardBook.Graded> entry : loaded.entrySet())
					{
						if (entry.getValue() != null)
						{
							data.graded.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				damaged = true;
				stash(KEY_GRADED, gradedJson);
			}
		}

		// Missing in a log from before points paid for grading: then it stays null.
		String freeGradesJson = get(KEY_FREE_GRADES);

		if (freeGradesJson != null)
		{
			data.freeGrades = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
			damaged |= readSet(KEY_FREE_GRADES, freeGradesJson, data.freeGrades);
		}

		damaged |= readSet(KEY_POINTED, get(KEY_POINTED), data.pointed);
		damaged |= readSet(KEY_CARDS, get(KEY_CARDS), data.cards);
		damaged |= readSet(KEY_HIDDEN, hiddenJson, data.hidden);
		damaged |= readSet(KEY_CUSTOM, customJson, data.custom);

		long settingsSavedAt = 0;
		String savedAtText = get(KEY_SAVED_AT);

		if (savedAtText != null)
		{
			try
			{
				settingsSavedAt = Math.max(0, Long.parseLong(savedAtText.trim()));
			}
			catch (NumberFormatException e)
			{
				stash(KEY_SAVED_AT, savedAtText);
			}
		}

		data.savedAt = settingsSavedAt;

		// The safety copy is written a few seconds after every change. If RuneLite was closed suddenly, its own
		// settings can be minutes older than that copy, so the copy is checked every time, not only when the
		// settings are empty or damaged. Merging never removes anything and the higher kill count wins.
		Filepath file = backupFile();
		LogData backup = file == null ? null : SafeFiles.readJson(gson, file, LogData.class);

		if (backup != null && (empty || damaged || backup.savedAt > settingsSavedAt))
		{
			log.info("Monster Log: restoring from safety copy (settings saved at {}, copy saved at {})",
				settingsSavedAt, backup.savedAt);
			merge(data, backup);
			save(data);
		}

		return data;
	}

	/** Saves to the account's settings and refreshes the safety copy. */
	void save(LogData data)
	{
		if (!hasAccount())
		{
			return;
		}

		// Stamped so the next load can tell whether the safety copy is newer than these settings.
		data.savedAt = System.currentTimeMillis();
		set(KEY_SAVED_AT, String.valueOf(data.savedAt));
		set(KEY_KILLS, gson.toJson(data.kills));
		set(KEY_DONE_AT, gson.toJson(data.doneAt));
		set(KEY_LOOT, gson.toJson(data.loot));
		set(KEY_POINTED, gson.toJson(data.pointed));
		set(KEY_CARDS, gson.toJson(data.cards));
		set(KEY_GRADED, gson.toJson(data.graded));
		set(KEY_FREE_GRADES, gson.toJson(freeGradesOf(data)));
		set(KEY_STARTER_GIVEN, String.valueOf(data.starterGiven));
		set(KEY_JARS, gson.toJson(data.jars));
		set(KEY_DEATHS, gson.toJson(data.deaths));
		set(KEY_UNKNOWN_DEATHS, String.valueOf(Math.max(0, data.unknownDeaths)));
		set(KEY_HIDDEN, gson.toJson(data.hidden));
		set(KEY_CUSTOM, gson.toJson(data.custom));

		// The safety copy is written a few seconds later, so a burst of kills
		// causes one disk write instead of many. The path is captured now, so a
		// later account switch can't send it to the wrong file.
		Filepath file = backupFile();
		String json = gson.toJson(data);

		if (file == null)
		{
			return;
		}

		synchronized (pendingBackups)
		{
			pendingBackups.put(file, json);

			if (!flushScheduled)
			{
				flushScheduled = true;
				executor.schedule(() ->
				{
					synchronized (pendingBackups)
					{
						flushScheduled = false;
					}

					flushBackups();
				}, 5, TimeUnit.SECONDS);
			}
		}
	}

	/** Writes any safety copies still waiting. Also called on logout and shutdown. */
	void flushBackups()
	{
		Map<Filepath, String> toWrite;

		synchronized (pendingBackups)
		{
			toWrite = new HashMap<>(pendingBackups);
			pendingBackups.clear();
		}

		for (Map.Entry<Filepath, String> entry : toWrite.entrySet())
		{
			try
			{
				SafeFiles.writeAtomically(gson, entry.getKey(), entry.getValue());
			}
			catch (IOException e)
			{
				log.warn("Monster Log: could not write safety copy", e);
			}
		}
	}

	void export(Filepath file, LogData data) throws IOException
	{
		file.write(gson.toJson(data));
	}

	LogData readExport(Filepath file) throws IOException
	{
		LogData data;

		try (Reader reader = file.openBufferedReader())
		{
			data = gson.fromJson(reader, LogData.class);
		}

		if (data == null)
		{
			throw new JsonParseException("The file is empty");
		}

		return data;
	}

	/** The cards a log has graded for free. In a log from before points paid for grading, that is every graded card. */
	private static Set<String> freeGradesOf(LogData data)
	{
		Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

		if (data.freeGrades != null)
		{
			names.addAll(data.freeGrades);
		}
		else if (data.graded != null)
		{
			names.addAll(data.graded.keySet());
		}

		return names;
	}

	/**
	 * Merges "from" into "into": higher kill count wins, additions are kept, nothing is removed. Only when "from" was
	 * saved later (the safety copy after a crash) does it decide which of its cards are graded and how many impling
	 * jars are left, since cards can be ungraded and jars looted.
	 */
	static void merge(LogData into, LogData from)
	{
		boolean newer = from.savedAt > into.savedAt;

		if (from.kills != null)
		{
			for (Map.Entry<String, Integer> entry : from.kills.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.kills.merge(entry.getKey(), entry.getValue(), Math::max);
				}
			}
		}

		// Card points and cards are never lost either: everything from both is kept.
		if (from.pointed != null)
		{
			into.pointed.addAll(from.pointed);
		}

		if (from.cards != null)
		{
			into.cards.addAll(from.cards);
		}

		into.starterGiven = into.starterGiven || from.starterGiven;

		// Worked out before the graded cards are merged, since it depends on them in older logs.
		Set<String> freeGrades = freeGradesOf(into);
		freeGrades.addAll(freeGradesOf(from));
		into.freeGrades = freeGrades;

		if (newer && from.cards != null)
		{
			for (String name : from.cards)
			{
				into.graded.remove(name);
			}
		}

		if (from.graded != null)
		{
			for (Map.Entry<String, CardBook.Graded> entry : from.graded.entrySet())
			{
				if (entry.getValue() != null)
				{
					into.graded.putIfAbsent(entry.getKey(), entry.getValue());
				}
			}
		}

		if (newer)
		{
			into.jars.clear();
		}

		if (from.jars != null)
		{
			for (Map.Entry<String, Integer> entry : from.jars.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.jars.merge(entry.getKey(), entry.getValue(), Math::max);
				}
			}
		}

		// Deaths are kept like kills: the higher count wins.
		if (from.deaths != null)
		{
			for (Map.Entry<String, Integer> entry : from.deaths.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.deaths.merge(entry.getKey(), entry.getValue(), Math::max);
				}
			}
		}

		into.unknownDeaths = Math.max(into.unknownDeaths, from.unknownDeaths);

		// Loot totals only grow, so the higher one wins.
		if (from.loot != null)
		{
			for (Map.Entry<String, Long> entry : from.loot.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.loot.merge(entry.getKey(), entry.getValue(), Math::max);
				}
			}
		}

		// The earlier date wins.
		if (from.doneAt != null)
		{
			for (Map.Entry<String, Long> entry : from.doneAt.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.doneAt.merge(entry.getKey(), entry.getValue(), Math::min);
				}
			}
		}

		if (from.custom != null)
		{
			into.custom.addAll(from.custom);
		}

		if (from.hidden != null)
		{
			for (String name : from.hidden)
			{
				if (!into.kills.containsKey(name) && !into.custom.contains(name))
				{
					into.hidden.add(name);
				}
			}
		}
	}

	private boolean readSet(String key, String json, Set<String> into)
	{
		if (json == null)
		{
			return false;
		}

		try
		{
			Set<String> loaded = gson.fromJson(json, SET_TYPE);
			if (loaded != null)
			{
				into.addAll(loaded);
			}
			return false;
		}
		catch (JsonParseException e)
		{
			stash(key, json);
			return true;
		}
	}

	/** Keeps a copy of unreadable settings so nothing is silently thrown away. */
	private void stash(String key, String raw)
	{
		log.warn("Monster Log: setting '{}' was unreadable; kept a copy", key);
		set(key + ".unreadable", raw);
	}

	private Filepath backupFile()
	{
		String key = configManager.getRSProfileKey();

		if (key == null || backupDir == null)
		{
			return null;
		}

		try
		{
			return backupDir.joinSegment(key.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
		}
		catch (IllegalArgumentException e)
		{
			// Filepath refuses some names (e.g. Windows reserved ones).
			log.warn("Monster Log: could not name a safety copy for this account", e);
			return null;
		}
	}

	/** The ids of the postcards already read. Not tied to an account. */
	Set<String> loadPostcardsRead()
	{
		Set<String> read = new java.util.TreeSet<>();
		String json = configManager.getConfiguration(GROUP, KEY_POSTCARDS_READ);

		if (json != null)
		{
			try
			{
				Set<String> loaded = gson.fromJson(json, SET_TYPE);

				if (loaded != null)
				{
					read.addAll(loaded);
				}
			}
			catch (JsonParseException e)
			{
				log.warn("Monster Log: could not read which postcards were read", e);
			}
		}

		return read;
	}

	/** The day each postcard first arrived, by id. Not tied to an account. */
	Map<String, Long> loadPostcardsReceived()
	{
		Map<String, Long> received = new HashMap<>();
		String json = configManager.getConfiguration(GROUP, KEY_POSTCARDS_RECEIVED);

		if (json != null)
		{
			try
			{
				Map<String, Long> loaded = gson.fromJson(json, TIMES_TYPE);

				if (loaded != null)
				{
					received.putAll(loaded);
				}
			}
			catch (JsonParseException e)
			{
				log.warn("Monster Log: could not read when the postcards arrived", e);
			}
		}

		return received;
	}

	void savePostcardsReceived(Map<String, Long> received)
	{
		configManager.setConfiguration(GROUP, KEY_POSTCARDS_RECEIVED, gson.toJson(received));
	}

	void savePostcardsRead(Set<String> read)
	{
		configManager.setConfiguration(GROUP, KEY_POSTCARDS_READ, gson.toJson(read));
	}

	private String get(String key)
	{
		return configManager.getRSProfileConfiguration(GROUP, key);
	}

	private void set(String key, String value)
	{
		configManager.setRSProfileConfiguration(GROUP, key, value);
	}
}
