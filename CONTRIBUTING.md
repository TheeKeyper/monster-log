# Contributing

## Running it locally
1. Install JDK 11 and IntelliJ IDEA Community.
2. Open this project in IntelliJ as a Gradle project.
3. Run `MonsterLogPluginTest` (in `src/test/java/com/monsterlog`), or run
   `./gradlew run` from the project folder to start the RuneLite dev client
   with the plugin loaded.
4. Log in with the steps at
   https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts

## How the list is built
- **Starter list:** `monster-snapshot.json`, bundled in the plugin. It is read
  every time the plugin starts and only ever adds names. It is generated with
  the tools in `tools/` (see `tools/README.md`).
- **Wiki check (optional, on by default, can be turned off in the settings):** pages using the Monster or NPC
  infobox. Only brand-new names are looked at, and a name is added only if its
  hitpoints are a number above zero or an infinity sign. At most 500 new names
  are looked up per check, in batches of 50 pages.
- `tools/overrides.json` has two lists: `include` (keep a name even without
  hitpoints, e.g. chinchompas) and `exclude` (always leave a name off).

## Code notes
- `NameUtil.java` cleans names from the wiki, the starter list, the game and
  imported files the same way, so entries don't miss a match over invisible
  differences.
- `BannerPainter.java` draws the new-entry banner and has no
  RuneLite dependencies, so it can be test-rendered on its own.
- `Rank.java` keeps a hidden progress level for each account. It is not shown anywhere.

## Adding a postcard (Postcards from Death)
Death's postcards live in `src/main/resources/com/monsterlog/postcards.json` and
come with the plugin, so a new one reaches players with a plugin update. To add
one, copy an entry and change it:

```json
{
	"id": "unlimited-trades",
	"title": "Trade all you like",
	"date": "2026-12-20",
	"heading": "Dear mortal,",
	"message": ["First paragraph.", "Second paragraph."],
	"sign": "- Death"
}
```

- `id` must be new and never changed later: it is how the plugin remembers
  which postcards a player has read.
- `date` is year-month-day, the day you wrote it. Players see a different date:
  the day they got the postcard (their install day for postcards that come with
  the plugin, or the day they updated for new ones). `date` only orders
  postcards that arrive together (on the same date, the one lower in the file
  counts as newer). The window lists postcards oldest first and numbers them
  #1, #2 and so on, so a new postcard gets the next number.
- Add new postcards at the end of the file, with a comma after the one before.
  An entry with no id or a bad date is skipped.
- Long messages get smaller writing so they still fit on the card.
