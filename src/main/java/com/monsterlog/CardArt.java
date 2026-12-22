package com.monsterlog;

import com.google.gson.Gson;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import net.runelite.client.util.Filepath;

/**
 * Card pictures. A picture comes from a saved copy on the player's computer if there is one. Otherwise, if the
 * player allows it, it is downloaded once from the OSRS Wiki, shrunk to card size, and saved for next time.
 * If there is no picture (or no connection), the card just shows a plain placeholder. Each name is tried at most
 * once per session, and at most two cards are looked up on the wiki at a time, the newest first, so the wiki is never
 * hammered. Only the most recently shown pictures are kept in memory; the rest load again from their saved copies.
 */
@Slf4j
final class CardArt
{
	// The biggest a saved picture gets. Cards are drawn smaller than this.
	private static final int MAX_WIDTH = 160;
	private static final int MAX_HEIGHT = 160;
	private static final long MAX_DOWNLOAD_BYTES = 2_000_000;
	private static final HttpUrl API_URL = HttpUrl.parse("https://oldschool.runescape.wiki/api.php");
	private static final HttpUrl IMAGE_BASE = HttpUrl.parse("https://oldschool.runescape.wiki/images/");

	/** The facts printed on a card, from the monster's wiki page. Zero / null means the wiki had nothing. */
	static final class Info
	{
		final int combat;
		final int hitpoints;
		final int maxHit;
		final String examine;

		Info(int combat, int hitpoints, int maxHit, String examine)
		{
			this.combat = combat;
			this.hitpoints = hitpoints;
			this.maxHit = maxHit;
			this.examine = examine;
		}
	}

	// Saved pictures are tiny JSON files so they go through the same safe file helpers as everything else.
	private static final class Stored
	{
		String name;
		String png;
		int combat;
		int hitpoints;
		int maxHit;
		String examine;
		// When this copy was saved (milliseconds since 1970). 0 in copies saved by older versions.
		long savedAt;
	}

	/** A saved card is checked against the wiki again once it is this old: about 60 days. */
	private static final long REFRESH_AFTER_MS = 60L * 24 * 60 * 60 * 1000;

	private final OkHttpClient okHttpClient;
	private final Gson gson;
	private final Executor executor;
	private final BooleanSupplier downloadsAllowed;
	private final Filepath directory;

	// Pictures kept in memory. Flipping through every card would otherwise keep all of them (about 100 MB).
	private static final int MAX_IN_MEMORY = 200;
	// Cards looked up on the wiki at once, and how many more may wait their turn.
	private static final int MAX_RUNNING = 2;
	private static final int MAX_QUEUED = 36;

	private final Set<String> tried = ConcurrentHashMap.newKeySet();
	// Pictures ready to draw, by lower-case name, the most recently shown last. Read on the Swing thread, written from
	// other threads. When it is full the oldest is dropped, and it loads again from its saved copy if it is shown again.
	private final Map<String, BufferedImage> ready = java.util.Collections.synchronizedMap(
		new java.util.LinkedHashMap<String, BufferedImage>(256, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest)
			{
				if (size() <= MAX_IN_MEMORY)
				{
					return false;
				}

				tried.remove(eldest.getKey());
				return true;
			}
		});
	private final Map<String, Info> infos = new ConcurrentHashMap<>();

	// Cards waiting to be looked up on the wiki, newest first, and the ones being looked up now. Guarded by queued.
	private final java.util.Deque<Job> queued = new java.util.ArrayDeque<>();
	private final Set<String> running = new java.util.HashSet<>();

	private static final class Job
	{
		final String name;
		final String key;
		final Runnable onReady;

		Job(String name, String key, Runnable onReady)
		{
			this.name = name;
			this.key = key;
			this.onReady = onReady;
		}
	}

	// Saved cards that are old enough to check again. The saved copy is shown meanwhile.
	private final Set<String> stale = ConcurrentHashMap.newKeySet();
	// Everyone waiting for a picture that is still loading, so each of them is told when it arrives.
	private final Map<String, java.util.List<Runnable>> waiting = new ConcurrentHashMap<>();
	private static final int MAX_WAITING = 20;

	CardArt(OkHttpClient okHttpClient, Gson gson, Executor executor, BooleanSupplier downloadsAllowed, Filepath pluginDirectory)
	{
		this.okHttpClient = okHttpClient;
		this.gson = gson;
		this.executor = executor;
		this.downloadsAllowed = downloadsAllowed;
		// v5: pictures now come from the monster's info box. The v4 pictures (some were in-game screenshots) are
		// thrown away, so each one is downloaded again the first time it is shown.
		this.directory = pluginDirectory.joinSegment("cards-v5");
		Filepath old = pluginDirectory.joinSegment("cards-v4");
		executor.execute(() ->
		{
			try
			{
				if (old.isDirectory())
				{
					old.deleteRecursively();
				}
			}
			catch (IOException | RuntimeException e)
			{
				log.debug("Monster Log: could not remove the old saved card pictures", e);
			}
		});
	}

	/**
	 * The picture if it is ready, otherwise null. The first time a name is asked for, loading starts in the
	 * background and onReady runs on the Swing thread when a picture arrives.
	 */
	BufferedImage get(String name, Runnable onReady)
	{
		String key = name.toLowerCase(Locale.ROOT);
		BufferedImage image = ready.get(key);

		if (image != null)
		{
			return image;
		}

		if (onReady != null)
		{
			java.util.List<Runnable> list = waiting.computeIfAbsent(key, k -> new java.util.concurrent.CopyOnWriteArrayList<>());

			if (list.size() < MAX_WAITING)
			{
				list.add(onReady);
			}

			// It may have arrived while we were signing up.
			image = ready.get(key);

			if (image != null)
			{
				return image;
			}
		}

		if (tried.add(key))
		{
			executor.execute(() -> load(name, key, onReady));
		}

		return null;
	}

	/** The card's facts if they are known yet, otherwise null. Loaded together with the picture. */
	Info info(String name)
	{
		return infos.get(name.toLowerCase(Locale.ROOT));
	}

	private void load(String name, String key, Runnable onReady)
	{
		BufferedImage saved = readSaved(name, key);

		if (saved != null)
		{
			finish(key, saved, onReady);

			// Old enough: look the card up again. If that fails, the saved copy simply stays.
			if (stale.remove(key) && downloadsAllowed.getAsBoolean())
			{
				queueDownload(name, key, null);
			}

			return;
		}

		if (!downloadsAllowed.getAsBoolean())
		{
			// Not allowed right now. Let a later request try again if the player turns downloads on.
			tried.remove(key);
			return;
		}

		queueDownload(name, key, onReady);
	}

	/**
	 * Puts a card in line to be looked up on the wiki. The newest goes first, so the cards on screen load before the
	 * ones flipped past. When too many are waiting the oldest are dropped; they are tried again if shown again.
	 */
	private void queueDownload(String name, String key, Runnable onReady)
	{
		synchronized (queued)
		{
			queued.addFirst(new Job(name, key, onReady));

			while (queued.size() > MAX_QUEUED)
			{
				tried.remove(queued.removeLast().key);
			}
		}

		startNext();
	}

	/** Starts waiting lookups while fewer than MAX_RUNNING are going. */
	private void startNext()
	{
		while (true)
		{
			Job job;

			synchronized (queued)
			{
				if (running.size() >= MAX_RUNNING || queued.isEmpty())
				{
					return;
				}

				job = queued.removeFirst();
				running.add(job.key);
			}

			if (!downloadsAllowed.getAsBoolean())
			{
				// Turned off while it waited. Let a later request try again if the player turns downloads on.
				tried.remove(job.key);
				done(job.key);
				continue;
			}

			try
			{
				download(job.name, job.key, job.onReady);
			}
			catch (RuntimeException e)
			{
				log.debug("Monster Log: could not start the card picture lookup for {}", job.name, e);
				done(job.key);
			}
		}
	}

	/** A card's lookup has finished, one way or another: its place goes to the next card waiting. */
	private void done(String key)
	{
		synchronized (queued)
		{
			if (!running.remove(key))
			{
				return;
			}
		}

		startNext();
	}

	private void finish(String key, BufferedImage image, Runnable onReady)
	{
		ready.put(key, image);

		notifyWaiting(key, true);
	}

	private void notifyWaiting(String key, boolean done)
	{
		java.util.List<Runnable> list = done ? waiting.remove(key) : waiting.get(key);

		if (list != null)
		{
			for (Runnable runnable : list)
			{
				SwingUtilities.invokeLater(runnable);
			}
		}
	}

	/** The wiki's file name for a monster picture: first letter capital, spaces as underscores. */
	static String fileName(String name, String suffix)
	{
		String clean = name.trim().replace(' ', '_');

		if (clean.isEmpty())
		{
			return "Unknown" + suffix + ".png";
		}

		return Character.toUpperCase(clean.charAt(0)) + clean.substring(1) + suffix + ".png";
	}

	/** Tries the picture in the monster's info box, then the wiki's own pick for the page, then guesses at file names. */
	private void download(String name, String key, Runnable onReady)
	{
		String[] files = {fileName(name, ""), fileName(name, "_chathead")};
		Runnable guesses = () -> download(name, key, onReady, files, 0);

		String titles = name + " (monster)|" + name;
		String alias = ALIASES.get(name);

		if (alias != null)
		{
			titles = alias + "|" + titles;
		}

		HttpUrl url = lookupUrl().addQueryParameter("titles", titles).build();

		Request request = new Request.Builder()
			.url(url)
			.header("User-Agent", MonsterListService.USER_AGENT)
			.build();

		okHttpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Monster Log: card picture lookup failed for {}", name, e);
				guarded(key, guesses);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				guarded(key, () -> lookedUp(name, key, onReady, response, guesses));
			}
		});
	}

	/** Runs the next step of a card's lookup. If it fails unexpectedly, the card's place goes to the next one. */
	private void guarded(String key, Runnable step)
	{
		try
		{
			step.run();
		}
		catch (RuntimeException e)
		{
			log.debug("Monster Log: card picture lookup stopped", e);
			done(key);
		}
	}

	/** The wiki's answer to the first lookup: the card's facts, and where its picture is if there is one. */
	private void lookedUp(String name, String key, Runnable onReady, Response response, Runnable guesses)
	{
		HttpUrl picture = null;
		HttpUrl render = null;
		boolean haveInfo = false;

		try (response)
		{
			ResponseBody body = response.body();

			if (response.isSuccessful() && body != null)
			{
				JsonObject root = gson.fromJson(body.string(), JsonObject.class);
				JsonObject monsters = onlyMonsterPages(root);
				boolean anyMonster = monsters != null && monsters.getAsJsonObject("query").getAsJsonArray("pages").size() > 0;
				picture = pickPicture(anyMonster ? monsters : root, name);
				render = infoboxPicture(root);
				Info info = pickInfo(root);

				if (info != null)
				{
					haveInfo = true;
					infos.put(key, info);
					notifyWaiting(key, false);
				}
			}
		}
		catch (IOException | RuntimeException e)
		{
			log.debug("Monster Log: could not read the picture lookup for {}", name, e);
		}

		if (!haveInfo)
		{
			// No monster page by that exact name (for example "Servant" is a list of several
			// pages), so search for pages that start with the name and use the first monster one.
			searchByPrefix(name, key, onReady, picture, guesses);
			return;
		}

		fetchBest(render, picture, name, key, onReady, guesses);
	}

	/**
	 * Downloads the info-box picture if the page has one, else the wiki's own pick for the page. If one isn't
	 * usable, the next is tried, and orElse runs when none is.
	 */
	private void fetchBest(HttpUrl render, HttpUrl picture, String name, String key, Runnable onReady, Runnable orElse)
	{
		Runnable wikiPick = picture == null ? orElse : () -> fetch(picture, name, key, onReady, orElse);

		if (render != null)
		{
			fetch(render, name, key, onReady, wikiPick);
		}
		else
		{
			wikiPick.run();
		}
	}

	private static final java.util.regex.Pattern FIELD = java.util.regex.Pattern.compile(
		"(?m)^\\s*\\|\\s*(combat|hitpoints|max ?hit|examine)(\\d*)\\s*=\\s*(.*)$", java.util.regex.Pattern.CASE_INSENSITIVE);
	private static final java.util.regex.Pattern NUMBER = java.util.regex.Pattern.compile("\\d[\\d,]*");

	/** The card facts from the monster's page (the "(monster)" page if there is one). Takes the highest number of each kind. */
	/** Names whose wiki page is not simply "Name" or "Name (monster)". */
	private static final Map<String, String> ALIASES = Map.of("Servant", "Servant (Burthorpe)");

	private static HttpUrl.Builder lookupUrl()
	{
		return API_URL.newBuilder()
			.addQueryParameter("action", "query")
			.addQueryParameter("prop", "pageimages|revisions")
			.addQueryParameter("piprop", "thumbnail")
			.addQueryParameter("rvprop", "content")
			.addQueryParameter("rvslots", "main")
			.addQueryParameter("rvsection", "0")
			.addQueryParameter("pithumbsize", String.valueOf(MAX_WIDTH * 2))
			.addQueryParameter("redirects", "1")
			.addQueryParameter("formatversion", "2")
			.addQueryParameter("format", "json");
	}

	private void searchByPrefix(String name, String key, Runnable onReady, HttpUrl firstPicture, Runnable guesses)
	{
		Runnable fallBack = () ->
		{
			if (firstPicture == null)
			{
				guesses.run();
			}
			else
			{
				fetch(firstPicture, name, key, onReady, guesses);
			}
		};

		HttpUrl url = lookupUrl()
			.addQueryParameter("generator", "prefixsearch")
			.addQueryParameter("gpssearch", name + " (")
			.addQueryParameter("gpslimit", "10")
			.build();

		Request request = new Request.Builder().url(url).header("User-Agent", MonsterListService.USER_AGENT).build();

		okHttpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				guarded(key, fallBack);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				guarded(key, () -> searched(name, key, onReady, response, fallBack, guesses));
			}
		});
	}

	/** The wiki's answer to the page search: the first monster page's facts and picture. */
	private void searched(String name, String key, Runnable onReady, Response response, Runnable fallBack, Runnable guesses)
	{
		HttpUrl picture = null;
		HttpUrl render = null;

		try (response)
		{
			ResponseBody body = response.body();

			if (response.isSuccessful() && body != null)
			{
				JsonObject root = onlyMonsterPages(gson.fromJson(body.string(), JsonObject.class));
				picture = pickPicture(root, name);
				render = infoboxPicture(root);
				Info info = pickInfo(root);

				if (info != null)
				{
					infos.put(key, info);
					notifyWaiting(key, false);
				}
			}
		}
		catch (IOException | RuntimeException e)
		{
			log.debug("Monster Log: could not read the page search for {}", name, e);
		}

		if (picture == null && render == null)
		{
			fallBack.run();
		}
		else
		{
			fetchBest(render, picture, name, key, onReady, guesses);
		}
	}

	/** Keeps only the pages that have a monster infobox, in the order the wiki ranked them. */
	static JsonObject onlyMonsterPages(JsonObject root)
	{
		if (root == null || !root.has("query") || !root.getAsJsonObject("query").has("pages"))
		{
			return null;
		}

		java.util.List<JsonObject> pages = new java.util.ArrayList<>();

		for (JsonElement element : root.getAsJsonObject("query").getAsJsonArray("pages"))
		{
			JsonObject page = element.getAsJsonObject();
			String content = pageText(page);

			if (content != null && content.toLowerCase(Locale.ROOT).contains("infobox monster"))
			{
				pages.add(page);
			}
		}

		pages.sort(java.util.Comparator.comparingInt(p -> p.has("index") ? p.get("index").getAsInt() : 0));
		com.google.gson.JsonArray array = new com.google.gson.JsonArray();
		pages.forEach(array::add);
		JsonObject query = new JsonObject();
		query.add("pages", array);
		JsonObject result = new JsonObject();
		result.add("query", query);
		return result;
	}

	static Info pickInfo(JsonObject root)
	{
		String text = monsterText(root);
		return text == null ? null : parseInfo(text);
	}

	private static final java.util.regex.Pattern IMAGE = java.util.regex.Pattern.compile(
		"(?m)^\\s*\\|\\s*image\\d*\\s*=\\s*\\[\\[\\s*(?:File|Image)\\s*:\\s*([^|\\]]+)", java.util.regex.Pattern.CASE_INSENSITIVE);

	/**
	 * The picture in the monster's info box (the "image" line), or null if there isn't one. This is the monster on
	 * its own, unlike the wiki's automatic pick for the page, which can be an in-game screenshot.
	 */
	static HttpUrl infoboxPicture(JsonObject root)
	{
		String text = monsterText(root);
		java.util.regex.Matcher m = text == null ? null : IMAGE.matcher(text);

		if (m == null || !m.find())
		{
			return null;
		}

		String file = m.group(1).trim().replace(' ', '_');

		if (file.isEmpty())
		{
			return null;
		}

		file = Character.toUpperCase(file.charAt(0)) + file.substring(1);
		return IMAGE_BASE.newBuilder().addPathSegment(file).build();
	}

	/** The text of the monster's page (the "(monster)" page if there is one), or null. */
	private static String monsterText(JsonObject root)
	{
		if (root == null || !root.has("query") || !root.getAsJsonObject("query").has("pages"))
		{
			return null;
		}

		String text = null;
		boolean monsterPage = false;

		for (JsonElement element : root.getAsJsonObject("query").getAsJsonArray("pages"))
		{
			JsonObject page = element.getAsJsonObject();
			String content = pageText(page);

			if (content == null || !content.toLowerCase(Locale.ROOT).contains("infobox monster"))
			{
				continue;
			}

			boolean isMonster = page.has("title") && page.get("title").getAsString().toLowerCase(Locale.ROOT).endsWith("(monster)");

			if (text == null || (isMonster && !monsterPage))
			{
				text = content;
				monsterPage = isMonster;
			}
		}

		return text;
	}

	private static String pageText(JsonObject page)
	{
		try
		{
			return page.getAsJsonArray("revisions").get(0).getAsJsonObject()
				.getAsJsonObject("slots").getAsJsonObject("main").get("content").getAsString();
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	static Info parseInfo(String wikitext)
	{
		int combat = 0;
		int hitpoints = 0;
		int maxHit = 0;
		String examine = null;
		int examineVersion = Integer.MAX_VALUE;

		java.util.regex.Matcher m = FIELD.matcher(wikitext);

		while (m.find())
		{
			String key = m.group(1).toLowerCase(Locale.ROOT).replace(" ", "");
			String value = m.group(3);

			if (key.equals("examine"))
			{
				// The lowest version number is the main form of the monster.
				int version = m.group(2).isEmpty() ? 0 : Integer.parseInt(m.group(2));
				String clean = cleanText(value);

				if (!clean.isEmpty() && version < examineVersion)
				{
					examine = clean;
					examineVersion = version;
				}

				continue;
			}

			int number = highestNumber(value);

			if (key.equals("combat"))
			{
				combat = Math.max(combat, number);
			}
			else if (key.equals("hitpoints"))
			{
				hitpoints = Math.max(hitpoints, number);
			}
			else
			{
				maxHit = Math.max(maxHit, number);
			}
		}

		return new Info(combat, hitpoints, maxHit, examine);
	}

	private static int highestNumber(String value)
	{
		int best = 0;
		java.util.regex.Matcher m = NUMBER.matcher(value);

		while (m.find())
		{
			try
			{
				int n = Integer.parseInt(m.group().replace(",", ""));

				if (n < 10_000_000)
				{
					best = Math.max(best, n);
				}
			}
			catch (NumberFormatException ignored)
			{
				// Not a usable number; skip it.
			}
		}

		return best;
	}

	/** Plain text from a wiki field: links, templates, bold/italic marks and tags removed. */
	static String cleanText(String value)
	{
		String t = value;
		t = t.replaceAll("<ref[^>]*>.*?</ref>", "").replaceAll("<ref[^>]*/>", "");
		t = t.replaceAll("\\{\\{[^{}]*}}", "");
		t = t.replaceAll("\\[\\[(?:[^\\]|]*\\|)?([^\\]]*)]]", "$1");
		t = t.replaceAll("<[^>]*>", "").replace("''", "").replace("&nbsp;", " ").replace("&amp;", "&");
		return t.replaceAll("\\s+", " ").trim();
	}

	/** From the lookup answer, the thumbnail of the "(monster)" page if there is one, otherwise the plain page. */
	private static HttpUrl pickPicture(JsonObject root, String name)
	{
		if (root == null || !root.has("query") || !root.getAsJsonObject("query").has("pages"))
		{
			return null;
		}

		String source = null;
		boolean monsterPage = false;

		for (JsonElement element : root.getAsJsonObject("query").getAsJsonArray("pages"))
		{
			JsonObject page = element.getAsJsonObject();

			if (!page.has("thumbnail") || !page.has("title"))
			{
				continue;
			}

			String title = page.get("title").getAsString();
			String thumb = page.getAsJsonObject("thumbnail").get("source").getAsString();
			boolean isMonster = title.toLowerCase(Locale.ROOT).endsWith("(monster)");

			if (source == null || (isMonster && !monsterPage))
			{
				source = thumb;
				monsterPage = isMonster;
			}
		}

		HttpUrl url = source == null ? null : HttpUrl.parse(source);

		// Only ever fetch from the wiki itself.
		return url != null && url.isHttps() && "oldschool.runescape.wiki".equals(url.host()) ? url : null;
	}

	private void download(String name, String key, Runnable onReady, String[] files, int index)
	{
		if (index >= files.length)
		{
			log.debug("Monster Log: no card picture found for {}", name);
			done(key);
			return;
		}

		HttpUrl url = IMAGE_BASE.newBuilder().addPathSegment(files[index]).build();
		fetch(url, name, key, onReady, () -> download(name, key, onReady, files, index + 1));
	}

	/** Downloads one picture. If it isn't usable, orElse runs (to try the next idea). */
	private void fetch(HttpUrl url, String name, String key, Runnable onReady, Runnable orElse)
	{
		Request request = new Request.Builder()
			.url(url)
			.header("User-Agent", MonsterListService.USER_AGENT)
			.build();

		okHttpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Monster Log: card picture request failed for {}", name, e);
				guarded(key, orElse);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				guarded(key, () -> fetched(name, key, onReady, response, orElse));
			}
		});
	}

	/** The downloaded picture: shrunk, saved and shown. If it isn't usable, orElse tries the next idea. */
	private void fetched(String name, String key, Runnable onReady, Response response, Runnable orElse)
	{
		try (response)
		{
			ResponseBody body = response.body();

			if (!response.isSuccessful() || body == null || body.contentLength() > MAX_DOWNLOAD_BYTES)
			{
				orElse.run();
				return;
			}

			BufferedImage original = ImageIO.read(new ByteArrayInputStream(body.bytes()));

			if (original == null)
			{
				orElse.run();
				return;
			}

			BufferedImage small = shrink(original);
			write(name, key, small);
			finish(key, small, onReady);
			done(key);
		}
		catch (IOException | RuntimeException e)
		{
			log.debug("Monster Log: could not use the card picture for {}", name, e);
			done(key);
		}
	}

	/** Shrinks a picture to fit the saved size, keeping its shape. Pictures already small enough are kept as they are. */
	static BufferedImage shrink(BufferedImage original)
	{
		double scale = Math.min(1.0, Math.min((double) MAX_WIDTH / original.getWidth(), (double) MAX_HEIGHT / original.getHeight()));
		int w = Math.max(1, (int) Math.round(original.getWidth() * scale));
		int h = Math.max(1, (int) Math.round(original.getHeight() * scale));
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(original, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	private Filepath fileFor(String key)
	{
		// A short code from the name keeps the file name safe whatever characters the monster name has.
		return directory.joinSegment("card-" + Integer.toHexString(key.hashCode()) + "-" + key.length() + ".json");
	}

	private BufferedImage readSaved(String name, String key)
	{
		try
		{
			Stored stored = SafeFiles.readJson(gson, fileFor(key), Stored.class);

			if (stored == null || stored.png == null || stored.name == null || !stored.name.equalsIgnoreCase(name))
			{
				return null;
			}

			infos.put(key, new Info(stored.combat, stored.hitpoints, stored.maxHit, stored.examine));
			long now = System.currentTimeMillis();

			if (stored.savedAt <= 0)
			{
				// Saved by an older version: count its age from now, so it is checked again in about 60 days.
				stored.savedAt = now;
				SafeFiles.writeAtomically(gson, fileFor(key), gson.toJson(stored));
			}
			else if (now - stored.savedAt > REFRESH_AFTER_MS)
			{
				stale.add(key);
			}

			return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(stored.png)));
		}
		catch (IOException | RuntimeException e)
		{
			log.debug("Monster Log: could not read the saved card picture for {}", name, e);
			return null;
		}
	}

	private void write(String name, String key, BufferedImage image)
	{
		try
		{
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			ImageIO.write(image, "png", bytes);

			Stored stored = new Stored();
			stored.name = name;
			stored.png = Base64.getEncoder().encodeToString(bytes.toByteArray());
			stored.savedAt = System.currentTimeMillis();
			Info info = infos.get(key);

			if (info != null)
			{
				stored.combat = info.combat;
				stored.hitpoints = info.hitpoints;
				stored.maxHit = info.maxHit;
				stored.examine = info.examine;
			}

			SafeFiles.writeAtomically(gson, fileFor(key), gson.toJson(stored));
		}
		catch (IOException | RuntimeException e)
		{
			log.debug("Monster Log: could not save the card picture for {}", name, e);
		}
	}
}
