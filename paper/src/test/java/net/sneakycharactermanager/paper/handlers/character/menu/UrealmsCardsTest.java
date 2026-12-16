package net.sneakycharactermanager.paper.handlers.character.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class UrealmsCardsTest {

	private static final List<String> IDS = IntStream.range(0, 190).mapToObj(i -> "card" + i).toList();

	@Test
	void onlyDragonsHaveCards() {
		assertTrue(UrealmsCards.hasCards("Dragon"));
		for (String race : new String[] {"Elf", "Believer", "-", "?", null}) assertFalse(UrealmsCards.hasCards(race));
	}

	@Test
	void aCharacterKeepsItsTwoCardsWhateverTheOrder() {
		String id = UUID.nameUUIDFromBytes("a".getBytes()).toString();
		List<String> cards = UrealmsCards.draw(IDS, id);
		assertEquals(2, cards.size());
		assertNotEquals(cards.get(0), cards.get(1));
		List<String> reversed = new ArrayList<>(IDS);
		Collections.reverse(reversed);
		assertEquals(cards, UrealmsCards.draw(reversed, id));
	}

	@Test
	void charactersGetDifferentCards() {
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < 400; i++) seen.addAll(UrealmsCards.draw(IDS, UUID.nameUUIDFromBytes(("c" + i).getBytes()).toString()));
		assertTrue(seen.size() > 150, "only " + seen.size() + " cards ever drawn");
	}
}
