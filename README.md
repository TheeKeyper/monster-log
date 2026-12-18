# Monster Log

A collection-log-style checklist of every killable monster and NPC in Old School
RuneScape. Every name on the list starts out red. When you kill a monster/NPC, the name turns green and
tracks how many of each you've killed. Things you can't kill (shopkeepers, some quest NPCs, etc.)
aren't on the list. It's called **Monster Log** when you search for it in RuneLite, and **Death's Monster Log** in game.

![The Monster Log side panel](docs/side-panel.png)


## What it does

* Shows every killable monster/NPC in a side panel: names on the list are red until you kill that monster/NPC, then turn green
with a kill count after.
* Pops up a banner, like the collection log, and plays a sound the first time you kill a new monster. It can also post a chat message.
* Adds up the Grand Exchange value of the loot each monster drops for you, with a total for
your whole log, including loot from Harvesting sea monsters and from looting impling jars you caught. Values
are priced when the loot drops (with the High Alchemy value if there is no Grand Exchange price) and start counting from the update that added them. Click
**click to switch** above the side panel list to show loot values instead of kill counts.
* Catching an impling (in a jar or with bare hands) counts as a kill of that impling. The loot from a jar only counts if you
caught the impling yourself (see What counts as a kill).
* Draws a thin colored circle on the ground under monsters/NPCs you haven't green logged yet, so you can spot new ones in game. Green logged monsters show nothing.
* Gives you the card of every new monster/NPC you log, and points to have your cards graded (see Card collection).
* Brings you postcards from Death with lore, updates and news about the Monster Log.
* Keeps a separate log for each of your OSRS accounts.

![The new entry banner](docs/new-entry-banner.png)

![Red circles under monsters you haven't logged yet](docs/ground-circles.png)


## Using it

* **Overview:** click the book logo or the title at the top of the panel to open
a window with your progress, how many monsters are done and to do, your
total kills, the points and cards you have earned, how many of your
cards are graded, your total loot value, and your top 10 monsters, sorted
by Most kills or Most loot.

![The Overview window](docs/overview.png)

* **Search and filter:** type in the search box, pick All, Done or To do, and
choose a sort: A to Z (in letter groups), Most, Least or Recent.
* **Right-click an entry:** Mark as done (or Reset kills), Open wiki page, View
card (a preview of that monster's card, even if you don't own it),
Edit kill count..., Edit loot value... (for green monsters, and any monster that already has loot; you can type amounts like 500k or 1.2m), or Remove from list. Mark as done always asks first, since the card and point it gives are yours for good. Reset kills also clears that monster's loot total.
* **Death's Monster Log:** the big button at the top opens a bigger window with
your monsters written in a purple book called Death's Monster Log. The book starts shut, with a note from
Death taped to the cover, and opens by itself after 12 seconds (or click the
cover, or press **Open log**). Each page lists the monsters/NPCs in the log, in alphabetical order by default. Each letter starts on a new page with its letter at the top, count and progress bar, and letter tabs down the page edges show which letters are behind
you and which are still to come. Turn pages with **First page**, **Back**,
**Next** and **Last page** under the book, the arrows at the page corners, by
clicking a page's outer edge, with the mouse wheel or the left and right arrow
keys. Click a letter or a tab to flip to it, or type a page number or a letter
and press **Go**. Going back from the first pages, or **Close log**, shuts the
book. The window has the same search, filter, sort, right-click menu, Refresh
list and Add monster as the panel, and its own Quick Guide and Tips. Empty
pages show a faded picture of Death, and the pages carry the odd old bloodstain.

![Death's Monster Log, closed](docs/log-book-closed.png)

![Death's Monster Log, open on the B pages, with a loot value](docs/log-book-open.png)

* **Postcards from Death:** the **Postcards** button under it opens Death's postcards, numbered #1, #2 and so on, oldest first. The window opens on the oldest postcard. When some are unread, the button says how many, like "Postcards (1)", and the unread ones are marked New. Pick a postcard on the left to
read it, and click the card or press **Turn over** to see the picture on the
front. New postcards come with plugin updates, so nothing is downloaded. Each
postcard is dated the day you got it: the day you installed the plugin, or the
day an update brought it.

![Postcards from Death](docs/postcards.png)

* **Card collection:** the button next to Postcards opens Death's Card Collection (see
Card collection).
* **Expand all / Collapse all** (in the panel): one button that opens or closes
every letter group. It says Collapse all when every group is open, and Expand
all otherwise.
* **Refresh list:** checks for new monsters now (see Network use).
* **Settings:** shows where the plugin's settings are in RuneLite.
* **More...:** Add monster (adds anything by name, for something that isn't on
the list), Export log and Import log.

The panel's hints under the buttons also remind you: every new monster/NPC logged
gives you its card and 1 point, and 5 points pay to grade a card.

## What counts as a kill

A kill only counts if you hit the NPC at least once before it dies, so other players' kills nearby don't
turn entries green.

Catching an impling counts as a kill. Looting an impling jar only adds its loot if you caught the impling yourself. Jars you
caught and jars you bought are exactly the same item, so the plugin keeps count: every impling it sees you catch in a jar
lets the loot of one jar of that kind count. Any more than that were bought. Jars you already had before this was
added don't count either (you can add their loot yourself with Edit loot value...).

## The list only changes when you change it

* Updates only add names. If a monster is renamed or dropped from the wiki,
your copy keeps it until you remove it.
* Entries you removed stay removed until you manually add them back to the list or kill them in game.
* Anything you kill that isn't on the list is added automatically.

## Card collection

Every new monster/NPC you log gives you **its card and 1 point**, once ever. Monsters that are already green in your log,
and ones you mark as done, count too.
Resetting or removing a monster never takes its card or point away, and logging it again never gives them a second time.
A name you add yourself gives its card and point only once that name appears on the
official list.

* **Starter cards:** every new player starts with five free cards: a graded Gem Mint 10
Giant rat, a Goblin, a Man, a Woman and a Chicken. Logging one of them later
still earns its point, but you don't get a second card.
* **Grading:** 5 points pay to have any of your cards **graded**. Press **Grade a card**, click the card, then press **Grade it**.
It comes back as a Gem Mint 10 in a clear protective case, with a grading label across
the top (the year you graded it, a collector number, the card's name and color,
a barcode, a certificate number and four subgrades, all 10). The card inside
keeps its own color.
* **Ungrading:** changed your mind? Click a graded card and press **Ungrade (receive 5 points back)**. The card comes out of its
case and stays yours, you get all 5 points back, and you can grade it again later.

![A graded Gem Mint 10 card](docs/graded-card.png)

* Open **Card collection** in the panel to see **Death's Card Collection**, a card binder
in the same style as the Monster Log book. It starts shut (stamped "Property of
Death", with a note asking for it back) and opens by itself after 12 seconds,
or click the cover, or press **Open log**. Inside are nine cards on each parchment page, three across and three down, with two pages side by side (one page if the window is narrow).
Empty slots show the back of a card: Death holding the Monster Log. Turn pages
with **First page**, **Back**, **Next** and **Last page**, the arrow keys or the
mouse wheel, or type a page number and press Go. The binder has as many pages as your cards need and gets
two more whenever they are full. There is a card for every monster/NPC on the list, and more are added as the game grows. Click a card
to enlarge it, and use **Sort by** to order the cards by name, combat level,
kills, hitpoints or max hit, or to see your graded cards first.
* The top of the window shows your points, how many of all the cards you have collected, how many are graded, and how many you have of
each tier.

![Death's Card Collection, closed](docs/card-binder-closed.png)

![Death's Card Collection, open, with a graded card enlarged](docs/card-binder-open.png)

* Each card shows the monster's name, picture and hitpoints, its combat level and
max hit (the highest if it has several forms), its examine text, and your
kill count. A monster with no combat level shows "Combat level N/A".

![A Goblin card](docs/trading-card.png)

* Card frames are colored by combat level, with gold stars out of five: bronze (0-49) has one star, amethyst (50-99) two, ruby
(100-199) three and gold (200-350) four. Empty star outlines show the missing ones. Gold cards have a
gold foil shine. Cards above combat level 350 are rainbow holo cards with all five stars.
* The plugin's side panel, windows, menus and pop-ups use a stone-and-parchment look inspired by the game's own interface,
drawn in code with no game artwork.
* **Coming from an older version?** You keep all your cards, graded ones too, you get the card of every monster you had green logged, and the
points you spent on draws come back for you to spend on grading. Cards are no longer drawn or traded in.
* Cards live only on your computer. There is no trading with other players at this time.

## Settings

The settings are in four sections, with one setting above them:

* **Download updated monster list** (on by default): once a week, checks the OSRS Wiki
for new monsters and adds them. You can turn it off. See Network use below.

**Notifications**

* New-entry banner on or off, and how long it stays (2-10 seconds). Hold Alt
and drag it to move it.
* Chat message on a new kill.
* Play sound, and a Sound choice (Low Alchemy, Magic tree shimmer or Unique
drop). These are the game's own sound effects, so they follow your in-game
sound effect volume.

**Ground markers**

* **Circle unlogged monsters** (on by default): a thin circle under monsters/NPCs
that aren't green logged yet. Pick the **Circle color** (Red, Purple, Blue, Green, Yellow,
White or Black) and the
**Circle brightness** (1 faintest to 5 brightest) and **Circle thickness**
(1 thinnest to 5 thickest), and turn on **Fill circle** for a very faint fill.
A few friendly NPCs that only share a monster's name (Duke the dog in Varrock and the Lost City adventurers in
Lumbridge Swamp) don't get a circle.

**Card collection**

* **Hide card collection** (off by default): hides the Card collection button,
the card book and other card info. You still earn cards and points, and they stay saved.
* **Download card pictures** (on by default, and you can turn it off).
* **Card grading animation** (on by default): a short animation when you grade a card.

**Postcards from Death**

* **Hide Postcards from Death** (off by default): hides the Postcards button.
New postcards are still saved for you.

![Monster Log settings in RuneLite](docs/settings.png)


## Network use

The plugin makes two kinds of requests, both only to the OSRS Wiki
(oldschool.runescape.wiki), and each has its own setting you can turn off.
**Download updated monster list** is on by default: about once a week the plugin looks up
new monster/NPC names. With it off, the plugin uses only the starter list that comes
with it and your saved list. The wiki's server can see your IP address. No
account, character or game data is sent.

**Download card pictures** is also on by default. It can be turned off. When on, the
plugin fetches a card's picture, combat level, hitpoints, max hit and examine text from the OSRS Wiki the first time it is shown and
saves them on your computer, so each is downloaded once and only checked
again after about 60 days, in case the wiki has changed (the saved copy shows
in the meantime). Turn it off and
cards use a plain placeholder picture, with the combat level, hitpoints and max hit from the list that comes
with the plugin (no examine text).

## Your data

* Each OSRS account has its own log (kills, loot totals, cards and points, monsters you removed,
monsters you added). It is stored in RuneLite's per-account settings.
* A few seconds after a change, a safety copy is saved in the plugin's own
data folder inside your RuneLite folder. If your settings are ever empty,
unreadable or older than that copy (for example after RuneLite crashed or was
closed suddenly), the log is restored from it. Nothing is removed, and the
higher kill count wins.
* Which postcards you have read is saved in RuneLite's settings, for all your
accounts together.
* Export log and Import log (under More...) save and load a backup file.
Import merges: nothing is removed, and the higher kill count wins.
* If you aren't logged in yet, the panel asks you to log in, since the log
belongs to an account.

## Contributing

Building and running the plugin yourself is covered in
[CONTRIBUTING.md](CONTRIBUTING.md).

