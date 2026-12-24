package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.kyori.adventure.text.TextComponent;

import net.sneakycharactermanager.paper.handlers.character.CharacterOptionsMenu.Card;
import net.sneakycharactermanager.paper.handlers.character.CharacterOptionsMenu.Screen;

/** The card screens behind /char hold any number of choices. */
class CharacterOptionsMenuTest {

	@Test
	void moreRacesTakeMorePages() {
		assertEquals(1, CharacterOptionsMenu.pages(CharacterOptionsMenu.RACES.size()));
		assertEquals(1, CharacterOptionsMenu.pages(0));
		assertEquals(2, CharacterOptionsMenu.pages(7));
		assertEquals(3, CharacterOptionsMenu.pages(14));
		assertEquals(0, CharacterOptionsMenu.pageOfCurrent(cards(14, -1)));
		assertEquals(0, CharacterOptionsMenu.pageOfCurrent(cards(14, 5)));
		assertEquals(2, CharacterOptionsMenu.pageOfCurrent(cards(14, 12)));
	}

	@Test
	void cardsNeverShareASlotWithEachOtherTheBoxOrTheLastRow() {
		Set<Integer> seen = new HashSet<>();
		for (int n = 0; n < 6; n++)
			for (int i = 0; i < 6; i++) {
				int slot = CharacterOptionsMenu.cardSlot(n) + 9 * (i / 3) + i % 3;
				assertTrue(slot >= 9 && slot < 45 && seen.add(slot), "slot " + slot);
			}
	}

	@Test
	void aPageShowsItsOwnCardsAndTheArrowsThatLeadSomewhere() {
		Screen screen = new Screen("Choose a race", "Bob", "Your race", "Race8", cards(14, 8));
		String first = drawn(screen, 0), middle = drawn(screen, 1), last = drawn(screen, 2);
		assertTrue(first.contains("Race5") && !first.contains("Race6"));
		assertTrue(middle.contains("2/3") && middle.contains("Race6") && middle.contains("Race11"));
		assertTrue(last.contains("Race13") && !last.contains("Race11"));
		assertFalse(first.contains("\uE234"));
		assertTrue(first.contains("\uE235"));
		assertTrue(middle.contains("\uE234") && middle.contains("\uE235"));
		assertFalse(last.contains("\uE235"));
		// the third card of the middle page is the current one: lit, in the first card row
		assertEquals(1, middle.chars().filter(c -> c == '\uE232').count());
		assertFalse(first.contains("\uE232") || last.contains("\uE232"));
	}

	private static List<Card> cards(int count, int current) {
		List<Card> cards = new ArrayList<>();
		for (int i = 0; i < count; i++) cards.add(new Card("race", "Race" + i, i == current, List.of(), p -> {}));
		return cards;
	}

	private static String drawn(Screen screen, int page) {
		StringBuilder text = new StringBuilder();
		CharacterOptionsMenu.title(screen, page).children().forEach(part -> text.append(((TextComponent) part).content()));
		return text.toString().replace("\uE120", "");
	}
}
