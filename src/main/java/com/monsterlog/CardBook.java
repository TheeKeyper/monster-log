package com.monsterlog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * One account's trading cards and points. No RuneLite code in here, so the rules can be tested on their own.
 *
 * Rules:
 * - Each monster on the official list earns 1 point, once, ever (the "pointed" set is never cleared).
 * - 5 points buy one random card the player doesn't own yet.
 * - Points left = monsters that earned a point - 5 x cards bought (free starter cards cost nothing).
 * - As often as they like, the player can give up one card and roll a different new one in its place.
 * - Both can also be done by name, but only for monsters the player has green logged.
 * - Every player is given five free starter cards once: a graded Giant rat, a Goblin and three random cards.
 */
final class CardBook
{
	static final int POINTS_PER_CARD = 5;
	/** Every card drawn or traded for has this chance to come graded: a Gem Mint 10 in a protective case. */
	static final double GRADED_CHANCE = 0.10;
	/** The free cards every player starts with, once. The first one comes graded. */
	static final String[] STARTER_CARDS = {"Giant rat", "Goblin"};
	/** How many random free cards every player also starts with, once, on top of the fixed starter cards. */
	static final int RANDOM_STARTER_CARDS = 3;
	/** The most free cards an account can be given. */
	static final int MAX_FREE_CARDS = STARTER_CARDS.length + RANDOM_STARTER_CARDS;

	/** A graded card: the year it was drawn and its collector number at that moment. Saved with the log. */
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

	enum ExchangeStatus
	{
		OK, NOT_OWNED, NOT_AVAILABLE, NOTHING_TO_ROLL
	}

	static final class ExchangeResult
	{
		final ExchangeStatus status;
		final String newCard;

		ExchangeResult(ExchangeStatus status, String newCard)
		{
			this.status = status;
			this.newCard = newCard;
		}
	}

	// Monsters that have already earned their point. Never cleared, so resetting or removing can't earn it twice.
	final Set<String> pointed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The cards the player owns.
	final Set<String> cards = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The owned cards that are graded (always a subset of the owned cards).
	final java.util.Map<String, Graded> graded = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// How many cards have been traded in, ever.
	int cardsTraded = 0;

	// How many free starter cards were given. They don't cost points, even after one is traded in for another card.
	int freeCards = 0;

	// Whether the starter cards have been given yet. Only ever once per account.
	boolean starterGiven = false;

	// Whether the three random starter cards have been given yet. Kept apart so accounts that already
	// had the Giant rat and Goblin still get them, once.
	boolean randomStarterGiven = false;

	void clear()
	{
		pointed.clear();
		cards.clear();
		graded.clear();
		cardsTraded = 0;
		freeCards = 0;
		starterGiven = false;
		randomStarterGiven = false;
	}

	void load(Collection<String> pointedNames, Collection<String> cardNames, int traded,
		java.util.Map<String, Graded> gradedCards, int free, boolean starter, boolean randomStarter)
	{
		clear();

		if (pointedNames != null)
		{
			pointed.addAll(pointedNames);
		}

		if (cardNames != null)
		{
			cards.addAll(cardNames);
		}

		if (gradedCards != null)
		{
			for (java.util.Map.Entry<String, Graded> entry : gradedCards.entrySet())
			{
				// Only cards you own can be graded.
				if (entry.getValue() != null && cards.contains(entry.getKey()))
				{
					graded.put(entry.getKey(), entry.getValue());
				}
			}
		}

		cardsTraded = Math.max(0, traded);
		freeCards = Math.max(0, Math.min(MAX_FREE_CARDS, free));
		starterGiven = starter;
		randomStarterGiven = randomStarter;
	}

	/**
	 * Gives the starter cards the first time an account is loaded. A card the player already owns isn't given again
	 * (no duplicates), and only the cards actually given count as free. Returns the names given.
	 */
	List<String> giveStarterCards()
	{
		List<String> given = new ArrayList<>();

		if (starterGiven)
		{
			return given;
		}

		starterGiven = true;

		for (String name : STARTER_CARDS)
		{
			if (!cards.contains(name))
			{
				cards.add(name);
				freeCards++;
				given.add(name);
			}
		}

		return given;
	}

	/**
	 * Gives the three random starter cards the first time an account is loaded: monsters from the whole list that the
	 * player doesn't own yet, no duplicates. They are free like the other starter cards. Waits for a later load if the
	 * list is empty. Returns the names given.
	 */
	List<String> giveRandomStarterCards(Collection<String> allNames, Random random)
	{
		List<String> given = new ArrayList<>();

		if (randomStarterGiven || pool(allNames, null).isEmpty())
		{
			return given;
		}

		randomStarterGiven = true;

		for (int i = 0; i < RANDOM_STARTER_CARDS; i++)
		{
			List<String> pool = pool(allNames, null);

			if (pool.isEmpty())
			{
				break;
			}

			String card = pool.get(random.nextInt(pool.size()));
			cards.add(card);
			freeCards++;
			given.add(card);
		}

		return given;
	}

	/** Gives a point to each green logged monster on the official list that hasn't earned one. Returns how many were new. */
	int awardPoints(Collection<String> greenNames, Predicate<String> isOfficial)
	{
		int added = 0;

		for (String name : greenNames)
		{
			if (!pointed.contains(name) && isOfficial.test(name))
			{
				pointed.add(name);
				added++;
			}
		}

		return added;
	}

	int points()
	{
		return Math.max(0, pointed.size() - POINTS_PER_CARD * Math.max(0, cards.size() - freeCards));
	}

	/** Rolls the 10% chance for a freshly drawn card to be graded. */
	boolean rollsGraded(Random random)
	{
		return random.nextDouble() < GRADED_CHANCE;
	}

	/** Names the player could roll right now: on the list and not owned. */
	List<String> pool(Collection<String> allNames, String exclude)
	{
		List<String> pool = new ArrayList<>();

		for (String name : allNames)
		{
			if (!cards.contains(name) && (exclude == null || !exclude.equalsIgnoreCase(name)))
			{
				pool.add(name);
			}
		}

		return pool;
	}

	boolean canRoll(Collection<String> allNames)
	{
		return points() >= POINTS_PER_CARD && !pool(allNames, null).isEmpty();
	}

	/** Spends 5 points on a random new card. Null if there aren't enough points or nothing is left to roll. */
	String roll(Collection<String> allNames, Random random)
	{
		if (points() < POINTS_PER_CARD)
		{
			return null;
		}

		List<String> pool = pool(allNames, null);

		if (pool.isEmpty())
		{
			return null;
		}

		String card = pool.get(random.nextInt(pool.size()));
		cards.add(card);
		return card;
	}

	/** Spends 5 points on the card the player chose. False if it isn't in the allowed names, is owned, or costs too much. */
	boolean drawNamed(String name, Collection<String> allowed)
	{
		return points() >= POINTS_PER_CARD && pool(allowed, null).contains(name) && cards.add(name);
	}

	/**
	 * Gives up one card and gets a different random new one. The 5 points from giving it up are spent on the new
	 * roll, so the points total doesn't change.
	 */
	ExchangeResult exchange(String give, Collection<String> allNames, Random random)
	{
		if (give == null || !cards.contains(give))
		{
			return new ExchangeResult(ExchangeStatus.NOT_OWNED, null);
		}

		List<String> pool = pool(allNames, give);

		if (pool.isEmpty())
		{
			return new ExchangeResult(ExchangeStatus.NOTHING_TO_ROLL, null);
		}

		return swap(give, pool.get(random.nextInt(pool.size())));
	}

	/** Gives up one card for the one the player chose, if it is in the allowed names and not owned yet. */
	ExchangeResult exchangeNamed(String give, String want, Collection<String> allowed)
	{
		if (give == null || !cards.contains(give))
		{
			return new ExchangeResult(ExchangeStatus.NOT_OWNED, null);
		}

		if (!pool(allowed, give).contains(want))
		{
			return new ExchangeResult(ExchangeStatus.NOT_AVAILABLE, null);
		}

		return swap(give, want);
	}

	private ExchangeResult swap(String give, String card)
	{
		cards.remove(give);
		graded.remove(give);
		cards.add(card);
		cardsTraded++;
		return new ExchangeResult(ExchangeStatus.OK, card);
	}
}
