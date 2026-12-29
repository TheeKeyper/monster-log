package com.monsterlog;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Keeps the list of every monster and NPC name up to date from two places:
 * <ol>
 * <li>A starter list bundled with the plugin (monster-snapshot.json), which the
 * developer updates by hand now and then. It is read every time the plugin
 * starts, so a newer starter list reaches existing players too.</li>
 * <li>The OSRS Wiki itself, checked weekly if the player turned downloads on.
 * Only brand-new names are looked at, and only those whose wiki page shows
 * hitpoints (a number above zero, or an infinity sign) are added. Names the
 * starter list marks "excluded" are skipped without a lookup.</li>
 * </ol>
 * Results are always merged INTO the saved list, never swapped in, so a name
 * that disappears from the sources stays until the player removes it. The one
 * exception is the starter list's "retired" names, which the developer took off
 * by hand because they are no longer in the game.
 */
@Slf4j
@Singleton
public class MonsterListService
{
	private static final String API_BASE = "https://oldschool.runescape.wiki/api.php";
	// Both the Monster and NPC lists. Names the starter list marks "excluded" are skipped.
	private static final String[] INFOBOX_TEMPLATES = {"Template:Infobox Monster", "Template:Infobox NPC"};

	private static final String SNAPSHOT_RESOURCE = "monster-snapshot.json";

	private static final long WIKI_INTERVAL_MILLIS = TimeUnit.DAYS.toMillis(7);
	// New names with no hitpoints are not looked up again for this long.
	private static final long NO_HITPOINTS_RECHECK_MILLIS = TimeUnit.DAYS.toMillis(30);

	// Page lookups are limited so one check can't turn into a flood of requests.
	private static final int PAGES_PER_REQUEST = 50;
	private static final int MAX_NEW_NAMES_PER_CHECK = 500;

	private static final Pattern HITPOINTS = Pattern.compile("\\|\\s*hitpoints\\d*\\s*=([^|\\n]*)", Pattern.CASE_INSENSITIVE);
	private static final Pattern INFINITY = Pattern.compile("\u221e|&infin;|&#8734;|\\binfinit(?:y|e)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern NUMBER = Pattern.compile("\\d+");
	private static final Pattern ID = Pattern.compile("\\|\\s*id\\d*\\s*=([^|\\n]*)", Pattern.CASE_INSENSITIVE);
	private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

	// Wiki etiquette: identify the client making requests.
	static final String USER_AGENT =
		"MonsterLog-RuneLite-Plugin/1.0 (+https://github.com/TheeKeyper/monster-log)";

	private final OkHttpClient okHttpClient;
	private final Gson gson;
	private Filepath cacheFile;

	@Inject
	public MonsterListService(OkHttpClient okHttpClient, Gson gson)
	{
		this.okHttpClient = okHttpClient;
		this.gson = gson;
	}

	/** Sets the plugin's data folder (from Plugin#getPluginDirectory). Call once at startup. */
	void init(Filepath pluginDirectory)
	{
		this.cacheFile = pluginDirectory.joinSegment("master-list.json");
	}

	/** What a refresh found. */
	static final class RefreshOutcome
	{
		/** Everything known so far plus anything newly found. */
		final Set<String> names;
		/** True if at least one source was due and checked. */
		final boolean attempted;
		/** True if at least one source answered. */
		final boolean succeeded;

		RefreshOutcome(Set<String> names, boolean attempted, boolean succeeded)
		{
			this.names = names;
			this.attempted = attempted;
			this.succeeded = succeeded;
		}
	}

	/** The saved list, or an empty set if there isn't one yet. */
	public Set<String> loadCached()
	{
		CachedList cached = readCache();
		return cached != null && cached.names != null ? cleaned(cached.names) : new LinkedHashSet<>();
	}

	/** The starter list bundled inside the plugin. Empty until the snapshot file is generated. */
	public Set<String> loadSnapshot()
	{
		StarterList list = readSnapshot();
		return list.names == null ? new LinkedHashSet<>() : cleaned(list.names);
	}

	/** The highest combat level, hitpoints and max hit (in that order) of the monsters on the starter list, by name. */
	public Map<String, int[]> loadSnapshotFacts()
	{
		Map<String, int[]> facts = new LinkedHashMap<>();
		StarterList list = readSnapshot();

		if (list.names == null || list.combat == null || list.hitpoints == null || list.maxHit == null
			|| list.combat.length != list.names.size() || list.hitpoints.length != list.names.size()
			|| list.maxHit.length != list.names.size())
		{
			return facts;
		}

		int i = 0;

		for (String name : list.names)
		{
			int[] numbers = {list.combat[i], list.hitpoints[i], list.maxHit[i]};
			i++;

			// All zeros means nothing is known about it yet.
			if (numbers[0] > 0 || numbers[1] > 0 || numbers[2] > 0)
			{
				facts.put(NameUtil.normalize(name), numbers);
			}
		}

		return facts;
	}

	/** Names the starter list leaves off on purpose (no hitpoints, or on the developer's exclude list). */
	private Set<String> loadSnapshotExcluded()
	{
		StarterList list = readSnapshot();
		return list.excluded == null ? new LinkedHashSet<>() : cleaned(list.excluded);
	}

	/**
	 * Monsters the developer took off the list because they are no longer in the game. They come off players' saved lists
	 * too. Ones a player has killed or added by hand are kept by the plugin.
	 */
	Set<String> loadRetired()
	{
		StarterList list = readSnapshot();
		return list.retired == null ? new LinkedHashSet<>() : cleaned(list.retired);
	}

	private StarterList readSnapshot()
	{
		try (InputStream in = MonsterListService.class.getResourceAsStream(SNAPSHOT_RESOURCE))
		{
			if (in == null)
			{
				return new StarterList();
			}

			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				StarterList list = gson.fromJson(reader, StarterList.class);
				return list == null ? new StarterList() : list;
			}
		}
		catch (IOException | JsonParseException e)
		{
			log.warn("Monster Log: could not read the bundled snapshot", e);
			return new StarterList();
		}
	}

	/** True when the wiki (checked weekly) is due for a check. */
	public boolean isRefreshDue()
	{
		CachedList cached = readCache();

		if (cached == null)
		{
			return true;
		}

		long now = System.currentTimeMillis();

		return now - cached.wikiCheckedAt >= WIKI_INTERVAL_MILLIS;
	}

	/**
	 * Checks the wiki if it is due (or when force is true), merges what it
	 * returns into "known", and saves the result. Never throws: a source that
	 * fails is skipped and reported through the outcome. Blocks on network
	 * I/O, so call it off the client and Swing threads.
	 */
	public RefreshOutcome refresh(Set<String> known, boolean force)
	{
		CachedList cached = readCache();
		if (cached == null)
		{
			cached = new CachedList();
		}

		long now = System.currentTimeMillis();
		boolean doWiki = force || now - cached.wikiCheckedAt >= WIKI_INTERVAL_MILLIS;

		Set<String> merged = new LinkedHashSet<>(known);
		boolean succeeded = false;

		boolean checkedEverything = true;

		if (doWiki)
		{
			try
			{
				if (cached.noHitpoints == null || now - cached.noHitpointsSince > NO_HITPOINTS_RECHECK_MILLIS)
				{
					cached.noHitpoints = new LinkedHashSet<>();
					cached.noHitpointsSince = now;
				}

				// Names we already have, were left off on purpose, or recently found to have no hitpoints.
				Set<String> skip = new HashSet<>();
				addLowercase(skip, known);
				addLowercase(skip, loadSnapshotExcluded());
				addLowercase(skip, cached.noHitpoints);

				Map<String, List<String>> candidates = new LinkedHashMap<>();

				for (Map.Entry<String, List<String>> entry : fetchFromWiki().entrySet())
				{
					if (!skip.contains(entry.getKey().toLowerCase(Locale.ROOT)))
					{
						candidates.put(entry.getKey(), entry.getValue());
					}
				}

				if (candidates.size() > MAX_NEW_NAMES_PER_CHECK)
				{
					// The rest are picked up on the next check.
					checkedEverything = false;
					Map<String, List<String>> firstPart = new LinkedHashMap<>();

					for (Map.Entry<String, List<String>> entry : candidates.entrySet())
					{
						if (firstPart.size() >= MAX_NEW_NAMES_PER_CHECK)
						{
							break;
						}

						firstPart.put(entry.getKey(), entry.getValue());
					}

					candidates = firstPart;
				}

				// Only names whose page shows hitpoints get added.
				Set<String> withHitpoints = fetchNamesWithHitpoints(candidates);
				merged.addAll(withHitpoints);

				for (String name : candidates.keySet())
				{
					if (!withHitpoints.contains(name))
					{
						cached.noHitpoints.add(name);
					}
				}

				if (checkedEverything)
				{
					cached.wikiCheckedAt = now;
				}

				succeeded = true;
				log.info("Monster Log: wiki check looked at {} new names, added {}", candidates.size(), withHitpoints.size());
			}
			catch (IOException | JsonParseException | IllegalStateException e)
			{
				log.warn("Monster Log: could not read the wiki", e);
			}
		}

		if (succeeded)
		{
			cached.names = merged;

			try
			{
				if (cacheFile != null)
				{
					SafeFiles.writeAtomically(gson, cacheFile, gson.toJson(cached));
				}
			}
			catch (IOException e)
			{
				log.warn("Monster Log: could not save the monster list", e);
			}
		}

		return new RefreshOutcome(merged, doWiki, succeeded);
	}

	private static void addLowercase(Set<String> target, Set<String> names)
	{
		for (String name : names)
		{
			target.add(name.toLowerCase(Locale.ROOT));
		}
	}

	/**
	 * Opens the wiki page(s) behind each name and keeps the names where any page
	 * shows hitpoints. Blocks on network I/O.
	 */
	private Set<String> fetchNamesWithHitpoints(Map<String, List<String>> candidates) throws IOException
	{
		Set<String> result = new LinkedHashSet<>();

		// Page title -> the name it belongs to.
		Map<String, String> nameOfTitle = new LinkedHashMap<>();

		for (Map.Entry<String, List<String>> entry : candidates.entrySet())
		{
			for (String title : entry.getValue())
			{
				nameOfTitle.put(title, entry.getKey());
			}
		}

		List<String> titles = new ArrayList<>(nameOfTitle.keySet());

		for (int i = 0; i < titles.size(); i += PAGES_PER_REQUEST)
		{
			List<String> batch = titles.subList(i, Math.min(i + PAGES_PER_REQUEST, titles.size()));

			HttpUrl url = HttpUrl.parse(API_BASE).newBuilder()
				.addQueryParameter("action", "query")
				.addQueryParameter("prop", "revisions")
				.addQueryParameter("rvprop", "content")
				.addQueryParameter("rvslots", "main")
				.addQueryParameter("formatversion", "2")
				.addQueryParameter("format", "json")
				.addQueryParameter("titles", String.join("|", batch))
				.build();

			Request request = new Request.Builder()
				.url(url)
				.header("User-Agent", USER_AGENT)
				.build();

			try (Response response = okHttpClient.newCall(request).execute())
			{
				if (!response.isSuccessful() || response.body() == null)
				{
					throw new IOException("Unexpected response fetching wiki pages: " + response);
				}

				JsonObject root = gson.fromJson(response.body().string(), JsonObject.class);

				for (Map.Entry<String, String> page : pageContents(root).entrySet())
				{
					String name = nameOfTitle.get(page.getKey());

					if (name != null && hasHitpoints(page.getValue()) && isInGame(page.getValue()))
					{
						result.add(name);
					}
				}
			}
		}

		return result;
	}

	/** Reads page title -> page text out of a "prop=revisions" answer (formatversion 2). */
	static Map<String, String> pageContents(JsonObject root)
	{
		Map<String, String> pages = new LinkedHashMap<>();

		if (root == null || !root.has("query") || !root.getAsJsonObject("query").has("pages"))
		{
			return pages;
		}

		JsonArray array = root.getAsJsonObject("query").getAsJsonArray("pages");

		for (int i = 0; i < array.size(); i++)
		{
			JsonObject page = array.get(i).getAsJsonObject();

			if (!page.has("title") || !page.has("revisions"))
			{
				continue;
			}

			JsonArray revisions = page.getAsJsonArray("revisions");

			if (revisions.size() == 0)
			{
				continue;
			}

			JsonObject main = revisions.get(0).getAsJsonObject().getAsJsonObject("slots");
			main = main == null ? null : main.getAsJsonObject("main");

			if (main != null && main.has("content"))
			{
				pages.put(page.get("title").getAsString(), main.get("content").getAsString());
			}
		}

		return pages;
	}

	/**
	 * True if any hitpoints field (hitpoints, hitpoints1, ...) holds a number
	 * above zero, or an infinity sign (a few monsters, like the Gemstone Crab,
	 * show that). The same rule as tools/generate_monster_list.py.
	 */
	static boolean hasHitpoints(String wikitext)
	{
		if (wikitext == null)
		{
			return false;
		}

		Matcher fields = HITPOINTS.matcher(wikitext);

		while (fields.find())
		{
			String value = COMMENT.matcher(fields.group(1)).replaceAll("").replace(",", "");

			if (INFINITY.matcher(value).find())
			{
				return true;
			}

			Matcher number = NUMBER.matcher(value);

			if (number.find() && !number.group().matches("0+"))
			{
				return true;
			}
		}

		return false;
	}

	/**
	 * False if the wiki says this isn't in the normal game. A monster's id is a plain number there, but one that was only in
	 * a test world or a Leagues world has a word in front of it, like beta15086. A page without an id counts as in the game.
	 * The same rule as tools/generate_monster_list.py.
	 */
	static boolean isInGame(String wikitext)
	{
		Matcher ids = ID.matcher(wikitext);
		boolean elsewhere = false;

		while (ids.find())
		{
			for (String id : COMMENT.matcher(ids.group(1)).replaceAll("").split(","))
			{
				if (id.trim().matches("\\d+"))
				{
					return true;
				}

				elsewhere |= id.trim().matches("[A-Za-z]+\\d+");
			}
		}

		return !elsewhere;
	}

	/**
	 * Collects every monster and NPC page from the wiki: each cleaned-up name
	 * with the page title(s) behind it. Blocks on network I/O.
	 */
	private Map<String, List<String>> fetchFromWiki() throws IOException
	{
		Map<String, List<String>> names = new LinkedHashMap<>();

		for (String template : INFOBOX_TEMPLATES)
		{
			pageThrough(names, "embeddedin", "ei", "eititle", template);
		}

		return names;
	}

	private void pageThrough(Map<String, List<String>> names, String list, String prefix, String titleParam, String title)
		throws IOException
	{
		String continueToken = null;

		do
		{
			HttpUrl.Builder urlBuilder = HttpUrl.parse(API_BASE).newBuilder()
				.addQueryParameter("action", "query")
				.addQueryParameter("list", list)
				.addQueryParameter(titleParam, title)
				.addQueryParameter(prefix + "limit", "500")
				.addQueryParameter("format", "json");

			if (list.equals("embeddedin"))
			{
				// Main article namespace only.
				urlBuilder.addQueryParameter("einamespace", "0");
			}

			if (continueToken != null)
			{
				urlBuilder.addQueryParameter(prefix + "continue", continueToken);
			}

			Request request = new Request.Builder()
				.url(urlBuilder.build())
				.header("User-Agent", USER_AGENT)
				.build();

			try (Response response = okHttpClient.newCall(request).execute())
			{
				if (!response.isSuccessful() || response.body() == null)
				{
					throw new IOException("Unexpected response fetching " + title + ": " + response);
				}

				JsonObject root = gson.fromJson(response.body().string(), JsonObject.class);

				if (root == null)
				{
					throw new IOException("The wiki returned an empty answer");
				}
				JsonObject query = root.getAsJsonObject("query");

				if (query != null)
				{
					JsonArray members = query.getAsJsonArray(list);
					if (members != null)
					{
						for (int i = 0; i < members.size(); i++)
						{
							JsonObject member = members.get(i).getAsJsonObject();
							int ns = member.has("ns") ? member.get("ns").getAsInt() : 0;

							// Namespace 0 = main article namespace - skips File:/Category:/talk pages.
							if (ns != 0)
							{
								continue;
							}

							String pageTitle = member.get("title").getAsString();
							String name = NameUtil.normalize(stripDisambiguation(pageTitle));
							if (!name.isEmpty())
							{
								List<String> titlesForName = names.computeIfAbsent(name, k -> new ArrayList<>());

								if (!titlesForName.contains(pageTitle))
								{
									titlesForName.add(pageTitle);
								}
							}
						}
					}
				}

				JsonObject continueObj = root.getAsJsonObject("continue");
				continueToken = continueObj != null && continueObj.has(prefix + "continue")
					? continueObj.get(prefix + "continue").getAsString()
					: null;
			}
		}
		while (continueToken != null);
	}

	private static String stripDisambiguation(String title)
	{
		// "Zulrah (serpentine)" -> "Zulrah"; plain names pass through unchanged.
		return title.replaceAll("\\s*\\([^)]*\\)$", "").trim();
	}

	private static Set<String> cleaned(Set<String> names)
	{
		Set<String> result = new LinkedHashSet<>();

		for (String name : names)
		{
			String clean = NameUtil.normalize(name);

			if (!clean.isEmpty())
			{
				result.add(clean);
			}
		}

		return result;
	}

	private CachedList readCache()
	{
		return SafeFiles.readJson(gson, cacheFile, CachedList.class);
	}

	private static class CachedList
	{
		long wikiCheckedAt;
		Set<String> names;
		// New names found to have no hitpoints, so they aren't looked up every week.
		Set<String> noHitpoints;
		long noHitpointsSince;
	}

	/** The format of the bundled starter list. */
	private static class StarterList
	{
		String generated;
		Set<String> names;
		Set<String> excluded;
		Set<String> retired;
		// The highest combat level, hitpoints and max hit of each name, in the same order as the names (0 if it has none).
		int[] combat;
		int[] hitpoints;
		int[] maxHit;
	}
}
