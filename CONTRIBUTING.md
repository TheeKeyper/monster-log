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
- **Wiki check (optional, off by default):** pages using the Monster or NPC
  infobox. Only brand-new names are looked at, and a name is added only if its
  hitpoints are a number above zero or an infinity sign. At most 500 new names
  are looked up per check, in batches of 50 pages.
- `tools/overrides.json` has two lists: `include` (keep a name even without
  hitpoints, e.g. chinchompas) and `exclude` (always leave a name off).

## Code notes
- `NameUtil.java` cleans names from the wiki, the starter list, the game and
  imported files the same way, so entries don't miss a match over invisible
  differences.
- `BannerPainter.java` draws the new-entry and new-rank banners and has no
  RuneLite dependencies, so it can be test-rendered on its own.
- `Rank.java` holds the rank names, percents and trophy pictures.
