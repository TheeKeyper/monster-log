#!/usr/bin/env python3
"""Builds the Monster Log list file from the OSRS Wiki.

Run it whenever you want to refresh the starter list, with --out pointing at
src/main/resources/com/monsterlog/monster-snapshot.json (the list bundled
inside the plugin).

What goes on the list:
  * Every page that uses the Monster or NPC infobox AND has a hitpoints value
    above zero. Monsters and NPCs with no hitpoints are left off (they can't
    be killed). Every run looks at them again, so an NPC that gains
    hitpoints later joins the list on its own.
  * Plus every name in overrides.json "include".
  * Minus every name in overrides.json "exclude".
The wiki's own "removed content" tags are NOT used: you decide what to
exclude. Names left off are written to the "excluded" list in the output, so
the plugin's own weekly wiki check doesn't add them back.
"""
import argparse
import datetime
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request

API = "https://oldschool.runescape.wiki/api.php"
TEMPLATES = ["Template:Infobox Monster", "Template:Infobox NPC"]
BATCH = 50  # most pages the wiki returns per request when asking for page text


def api_get(params, user_agent):
    url = API + "?" + urllib.parse.urlencode(params)
    request = urllib.request.Request(url, headers={"User-Agent": user_agent})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)


def normalize(name):
    """Same cleanup as NameUtil.java in the plugin."""
    name = re.sub(r"<[^>]*>", "", name)
    name = name.translate({0xA0: " ", 0x2007: " ", 0x202F: " ",
                           0x2018: "'", 0x2019: "'", 0x2BC: "'",
                           0x2013: "-", 0x2014: "-"})
    return re.sub(r"\s+", " ", name).strip()


def strip_disambiguation(title):
    # "Zulrah (serpentine)" -> "Zulrah"
    return re.sub(r"\s*\([^)]*\)$", "", title).strip()


_HITPOINTS = re.compile(r"\|\s*hitpoints\d*\s*=([^|\n]*)", re.IGNORECASE)
_INFINITY = re.compile(r"\u221e|&infin;|&#8734;|\binfinit(?:y|e)\b", re.IGNORECASE)


def has_hitpoints(wikitext):
    """True if any hitpoints field (hitpoints, hitpoints1, ...) holds a number above
    zero, or an infinity sign (some monsters, like the Gemstone Crab, show that)."""
    for value in _HITPOINTS.findall(wikitext or ""):
        value = re.sub(r"<!--.*?-->", "", value)
        value = value.replace(",", "")
        if _INFINITY.search(value):
            return True
        match = re.search(r"\d+", value)
        if match and int(match.group()) > 0:
            return True
    return False


def load_overrides(path):
    if not path or not os.path.exists(path):
        return set(), set()
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    include = {normalize(n) for n in data.get("include", []) if normalize(n)}
    exclude = {normalize(n) for n in data.get("exclude", []) if normalize(n)}
    return include, exclude


def fetch_pages(user_agent, get=api_get, pause=0.5):
    """Yields (title, wikitext) for every page using the Monster or NPC infobox."""
    for template in TEMPLATES:
        yield from fetch_template_pages(template, user_agent, get, pause)


def fetch_template_pages(template, user_agent, get, pause):
    params = {
        "action": "query",
        "generator": "embeddedin",
        "geititle": template,
        "geinamespace": "0",
        "geilimit": str(BATCH),
        "prop": "revisions",
        "rvprop": "content",
        "rvslots": "main",
        "format": "json",
        "formatversion": "2",
    }
    cont = {}
    while True:
        data = get(dict(params, **cont), user_agent)
        for page in data.get("query", {}).get("pages", []):
            revisions = page.get("revisions") or [{}]
            text = revisions[0].get("slots", {}).get("main", {}).get("content", "")
            yield page.get("title", ""), text
        cont = data.get("continue")
        if not cont:
            return
        time.sleep(pause)


def build(user_agent, include=frozenset(), exclude=frozenset(), get=api_get, pause=0.5):
    """Returns (names, excluded), both sorted lists that don't overlap."""
    with_hp, without_hp = set(), set()

    for title, text in fetch_pages(user_agent, get, pause):
        name = normalize(strip_disambiguation(title))
        if not name:
            continue
        (with_hp if has_hitpoints(text) else without_hp).add(name)

    # A name with several pages (versions) stays if any of them has hitpoints.
    without_hp -= with_hp

    names = (with_hp | set(include)) - set(exclude)
    excluded = (without_hp | set(exclude)) - names

    key = str.casefold
    return sorted(names, key=key), sorted(excluded, key=key)


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    # Double-clicking the file runs it with no options: use sensible defaults and
    # wait at the end so the window doesn't vanish.
    double_clicked = len(sys.argv) == 1
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", default=os.path.join(here, "monsters-test.json"),
                        help="where to write the JSON file (default: monsters-test.json next to this script)")
    parser.add_argument("--user-agent", default="MonsterLogListBuilder/1.0 (github.com/monster-log)",
                        help="identifies you to the wiki, e.g. 'MonsterLogListBuilder/1.0 (you@example.com)'")
    parser.add_argument("--overrides", default=os.path.join(here, "overrides.json"),
                        help="your include/exclude file (default: overrides.json next to this script)")
    parser.add_argument("--min-names", type=int, default=500,
                        help="refuse to write a list smaller than this (guards against a broken run)")
    args = parser.parse_args()

    if double_clicked:
        print("Making the monster list. This takes a few minutes. Please wait...")
        print()

    try:
        include, exclude = load_overrides(args.overrides)
        names, excluded = build(args.user_agent, include, exclude)

        if len(names) < args.min_names:
            raise SystemExit("Only %d names found (expected at least %d). Not writing %s."
                             % (len(names), args.min_names, args.out))

        with open(args.out, "w", encoding="utf-8") as f:
            json.dump({"generated": datetime.date.today().isoformat(), "names": names, "excluded": excluded},
                      f, ensure_ascii=False, indent=1)
            f.write("\n")

        print("Wrote %d names to %s (%d left off: no hitpoints or in your exclude list)"
              % (len(names), args.out, len(excluded)))
    except BaseException as error:
        if double_clicked and not isinstance(error, SystemExit):
            print("Something went wrong:", repr(error))
        elif not double_clicked:
            raise
        else:
            print(error)
    finally:
        if double_clicked:
            print()
            print("---- Finished. Take a picture of this window and send it to Claude. ----")
            try:
                input("Press Enter to close this window.")
            except EOFError:
                pass


if __name__ == "__main__":
    main()
