package com.monsterlog;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * One account's card collection and points. No RuneLite code in here, so the rules can be tested on their own.
 *
 * Rules:
 * - Green logging a monster on the official list gives its card and 1 point. Each is given only once, ever: the
 *   "pointed" set is never cleared and cards are never taken away.
 * - 5 points pay for grading a card, which turns it into a Gem Mint 10 in a protective case.
 * - Ungrading a card gives 5 points back, even if the card was graded for free.
 * - Points left = monsters that earned a point + 5 x cards graded for free - 5 x cards graded now.
 * - Every new player is given five starter cards once: a graded Giant rat, a Goblin, a Man, a Woman and a Chicken.
 */
final class CardBook
{
	static final int POINTS_PER_GRADE = 5;
	/** The cards every new player starts with, once. The first one comes graded. */
	static final String[] STARTER_CARDS = {"Giant rat", "Goblin", "Man", "Woman", "Chicken"};

	/** A graded card: the year it was graded and its collector number at that moment. Saved with the log. */
	static final class Graded
	{
		int year;
		int number;

		Graded()
		{
		}

		Graded(int year, int number)
		{
			this.year = year;
			this.number = number;
		}
	}

	// Monsters that have already earned their point. Never cleared, so resetting or removing can't earn it twice.
	final Set<String> pointed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The cards the player owns.
	final Set<String> cards = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The owned cards that are graded (always a subset of the owned cards).
	final Map<String, Graded> graded = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// Cards that were graded for free, whether they are still graded or not. Ungrading one still gives 5 points.
	final Set<String> freeGrades = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// Whether the starter cards have been given yet. Only ever once per account.
	boolean starterGiven = false;

	void clear()
	{
		pointed.clear();
		cards.clear();
		graded.clear();
		freeGrades.clear();
		starterGiven = false;
	}

	/** Takes over a saved log's cards. freeNames is null for a log from before points paid for grading: all its grades were free. */
	void load(Collection<String> pointedNames, Collection<String> cardNames, Map<String, Graded> gradedCards,
		Collection<String> freeNames, boolean starter)
	{
		clear();
		pointed.addAll(pointedNames);
		cards.addAll(cardNames);

		for (Map.Entry<String, Graded> entry : gradedCards.entrySet())
		{
			// Only cards you own can be graded.
			if (entry.getValue() != null && cards.contains(entry.getKey()))
			{
				graded.put(entry.getKey(), entry.getValue());
			}
		}

		freeGrades.addAll(freeNames == null ? graded.keySet() : freeNames);

		// Importing another log can bring in more graded cards than there are points for. The extra ones are then
		// free, so the points never go below zero.
		for (String name : graded.keySet())
		{
			if (balance() >= 0)
			{
				break;
			}

			freeGrades.add(name);
		}

		starterGiven = starter;
	}

	/**
	 * Gives a new player the starter cards. A card that is already owned isn't given again. Returns false if this
	 * account was given its starter cards before.
	 */
	boolean giveStarterCards(int year, int number)
	{
		if (starterGiven)
		{
			return false;
		}

		starterGiven = true;

		for (String name : STARTER_CARDS)
		{
			if (cards.add(name) && name.equals(STARTER_CARDS[0]))
			{
				graded.put(name, new Graded(year, number));
				freeGrades.add(name);
			}
		}

		return true;
	}

	/**
	 * Gives the card and the point of every green logged monster on the official list that hasn't given them yet.
	 * Returns whether there was anything new.
	 */
	boolean award(Collection<String> greenNames, Predicate<String> isOfficial)
	{
		boolean changed = false;

		for (String name : greenNames)
		{
			if (isOfficial.test(name))
			{
				changed |= pointed.add(name);
				changed |= cards.add(name);
			}
		}

		return changed;
	}

	private int balance()
	{
		return pointed.size() + POINTS_PER_GRADE * (freeGrades.size() - graded.size());
	}

	/** Points left to spend. */
	int points()
	{
		return Math.max(0, balance());
	}

	/** Whether there are enough points and a card to grade. */
	boolean canGrade()
	{
		return points() >= POINTS_PER_GRADE && graded.size() < cards.size();
	}

	/** Spends 5 points on grading a card. False if it isn't owned, is graded already or costs too much. */
	boolean grade(String name, int year, int number)
	{
		if (points() < POINTS_PER_GRADE || !cards.contains(name) || graded.containsKey(name))
		{
			return false;
		}

		graded.put(name, new Graded(year, number));
		return true;
	}

	/** Takes a card out of its case and gives 5 points back. False if it isn't graded. */
	boolean ungrade(String name)
	{
		return graded.remove(name) != null;
	}
}
