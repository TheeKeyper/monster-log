# Monster Log

*Death keeps count, so should you*

A collection-log-style checklist of every killable monster and NPC in Old School RuneScape. Every name on the list starts out red. When you kill a monster/NPC, the name turns green and tracks how many of each you've killed. Things you can't kill (shopkeepers, some quest NPCs, etc.) aren't on the list. It's called **Monster Log** when you search for it in RuneLite, and **Death's Monster Log** in game.

![The Monster Log side panel](docs/side-panel.png)

## What it does

* Shows every killable monster/NPC in a side panel: names on the list are red until you kill that monster/NPC, then turn green with a kill count after.
* Pops up a banner, like the collection log, and plays a sound the first time you kill a new monster.
* Adds up the Grand Exchange value of the loot each monster drops for you, including boss chests, with a total for your whole log.
* Counts how many times you die and works out which monster killed you.
* Draws a thin colored circle on the ground under monsters/NPCs you haven't green logged yet, so you can spot new ones in game. Green logged monsters show nothing.
* Shows a tracker above the chat box while you play, with how much of your log is done, your total kills, loot value and deaths. You can turn it off or move it.
* Gives you the card of every new monster/NPC you log, and points to have your cards graded.
* Brings you postcards from Death with lore, updates and news about the Monster Log.
* Keeps a separate log for each of your OSRS accounts.

![The new entry banner](docs/new-entry-banner.png)

![Red circles under monsters you haven't logged yet](docs/ground-circles.png)

![The on-screen tracker above the chat box](docs/tracker.png)

## Using it

* **Overview:** click the **Overview** button, the book logo or the title at the top of the panel to open a window with your progress, total kills, deaths, total loot value and top 10 monsters.

![The Overview window](docs/overview.png)

* **Search and filter:** type in the search box, pick All, Done or To do, and choose a sort: A to Z (in letter groups), Most, Least or Recent.
* **Right-click an entry:** this opens a small menu. You can mark a monster as done or reset its kills, open its wiki page, look at its card, fix its kill, loot or death count, or remove it from your list. Resetting kills also clears that monster's loot total.
* **Death's Monster Log:** the big button at the top of the panel opens your log in a bigger window, in the style of the game's collection log. Use the tabs across the top to pick what you see: **A to Z**, **Done**, **To do**, **Most kills**, **Most loot**, **Most deaths** and **Most recent**.

![Death's Monster Log, open on the A to Z tab with monster pictures](docs/log-book-open.png)

![Death's Monster Log up close: logged monsters show their picture, kills and loot](docs/log-book-boxes.png)

* **Postcards from Death:** click **More...**, then **Death's Postcards**, to read them. New ones come with plugin updates.

![Postcards from Death](docs/postcards.png)

* **Refresh:** checks for new monsters right away.
* **Settings:** opens a window with all of Monster Log's settings.
* **More...:** opens a menu with Death's Postcards, Quick Guide and Tips, Add monster (for adding something that isn't on the list), Export log, Import log and Report a problem (opens the plugin's GitHub page in your browser).

## What counts as a kill

For most monsters, a kill only counts if you hit it at least once before it dies, so other players' kills nearby don't turn entries green. A few can't be killed with normal hits (Wintertodt, the Penance Queen, etc.). Those count when you or your team beats them.

## Deaths

Every time you die, the Monster Log counts it against the monster that killed you. The game doesn't say what killed you, so the plugin makes its best guess, in this order:

1. The monster attacking you when the hit that killed you landed.
2. A monster attacking you when you died: the one you were fighting, if it was fighting back, or else the nearest one attacking you (never your pet).
3. If poison, venom, burn, bleed or disease killed you, the last monster that hit you, if that was in the last 2 minutes.

If it can't tell, the death counts as Unknown. If a count is wrong, right-click the monster and pick **Edit death count...**. To change the Unknown count, open the **Most deaths** tab in Death's Monster Log, right-click **Unknown Deaths** at the end and pick **Edit unknown death count...**.

## The list only changes when you change it

* If a monster is renamed or dropped from the wiki, your copy keeps it until you remove it.
* The one exception: a plugin update can take off names that can't be killed in the normal game. Any you have killed or added yourself stay on your list.
* Entries you removed stay removed until you manually add them back to the list or kill them in game.
* Anything you kill that isn't on the list is added automatically.

## Card collection

Every new monster/NPC you log gives you **its card and 1 point**. You only get them once for each monster. This also counts monsters that are already green in your log and ones you mark as done.

* **Starter cards:** every new player starts with five free cards.
* **Grading:** spend 5 points to have one of your cards **graded**. Press **Grade a card**, click the card, then press **Grade it**. It comes back as a Gem Mint 10 in a clear protective case.
* **Ungrading:** changed your mind? You can ungrade a card any time. You keep the card and get all 5 points back.

![A graded Gem Mint 10 card](docs/graded-card.png)

* Press **Cards** in the panel to open **Death's Card Collection**, where you can see all your cards.
* Use the tabs across the top to see all the cards, the ones you have, the ones you don't have yet, or your graded cards.
* Cards come in five tiers, based on the monster's combat level: **Bronze** (0-49), **Amethyst** (50-99), **Ruby** (100-199), **Gold** (200-350) and **Rainbow** (351 and up).
* There is a card for every monster/NPC on the list, and more are added as the game grows.

![Death's Card Collection, open, with a graded card enlarged](docs/card-binder-open.png)

* Each card shows the monster's name, picture and hitpoints, its combat level and max hit, its examine text, and your kill count.

![A Goblin card](docs/trading-card.png)

* Cards live only on your computer. There is no trading with other players at this time.

## Settings

Click **Settings** in the side panel to open Monster Log's own settings window. You can also find the same settings in RuneLite: click the wrench icon, then search for Monster Log.

* **Download updated monster list** (on by default): checks the OSRS Wiki once a week for new monsters and adds them to your list.

**Notifications**

* **Show banner** and **Banner duration**: shows a banner when you log a new monster. You can pick how long it stays up (2-10 seconds), and hold Alt and drag it to move it.
* **Chat message**: sends you a chat message when you log a new monster.
* **Play sound** and **Sound**: plays a sound when you log a new monster. You can pick Low Alchemy, Magic tree shimmer or Unique drop.

**Ground markers**

* **Circle unlogged monsters** (on by default): draws a thin circle under monsters/NPCs you haven't green logged yet. You can change its color, brightness and thickness, or turn on **Fill circle** to lightly fill it in. Some friendly NPCs have the same name as a monster (Duke the dog in Varrock, Derwen the elf, Jeff from Mahogany Homes, etc.). Those don't get a circle.

**Card collection**

* **Show card collection** (on by default): shows the Cards button, the card book and other card info. When off, you still earn cards and points.
* **Download card pictures** (on by default): gets the monster pictures for your cards from the OSRS Wiki.
* **Card grading animation** (on by default): plays a short animation when you grade a card.

**Postcards from Death**

* **Show Postcards from Death** (on by default): shows Death's Postcards in the More... menu. When off, new postcards are still saved for you.

**Deaths**

* **Show deaths** (on by default): shows your deaths in the side panel, the Overview, Death's Monster Log and the tracker. Deaths are still counted while it's off.

**On-screen tracker**

* **Show on-screen tracker** (on by default): shows a line right above your chat box with how much of your log is done, your total kills, loot value and deaths. Hold Alt and drag it to move it, or hold Alt and right-click it to put it back. If you use split private chat, your private messages show right above the tracker.

**Windows** (only in Monster Log's own Settings window)

* **Skip Monster Log book opening** and **Skip Card Collection book opening** (off by default): opens the window right away, without the book opening first.

![Monster Log's Settings window](docs/settings.png)

## Network use

The plugin only connects to the OSRS Wiki (oldschool.runescape.wiki). It does this for two things, and each one has its own setting you can turn off. The wiki's server can see your IP address, but no account, character or game data is sent.

* **Download updated monster list** (on by default): looks for new monsters/NPCs about once a week, or when you press **Refresh**. If you turn it off, the plugin uses the list it came with and the one saved on your computer.
* **Download card pictures** (on by default): gets a monster's picture, combat level, hitpoints, max hit and examine text the first time they're needed, then saves them on your computer. They're checked again after about 60 days in case the wiki has changed. Death's Monster Log and the Overview use the same pictures. If you turn it off, cards you don't have a picture for yet show a plain placeholder.

## Your data

* Each OSRS account has its own log (kills, loot totals, deaths, cards and points, monsters you removed, monsters you added). It is stored in RuneLite's per-account settings.
* A few seconds after a change, a safety copy is saved in the plugin's own data folder inside your RuneLite folder. If your settings are ever empty, unreadable or older than that copy (for example after RuneLite crashed or was closed suddenly), the log is restored from it. Nothing is removed, and the higher kill count wins.
* Which postcards you have read is saved in RuneLite's settings, for all your accounts together.
* Export log and Import log (under More...) save and load a backup file. Import merges: nothing is removed, and the higher kill count wins.
* If you aren't logged in yet, the panel asks you to log in, since the log belongs to an account.

## Contributing

Building and running the plugin yourself is covered in [CONTRIBUTING.md](CONTRIBUTING.md).
