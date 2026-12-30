package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;

import net.sneakycharactermanager.paper.handlers.character.menu.MenuRaces;
import net.sneakycharactermanager.paper.handlers.character.menu.MenuText;

class CharacterPanelTest {

	@Test
	void raceFollowsSneakyRacialsOrder() {
		assertEquals("Dwarf", CharacterPanel.raceOf(Map.of("race", "dwarf", "characterRace", 1.0)));
		assertEquals("Gnome", CharacterPanel.raceOf(Map.of("gnome", 1.0, "characterRace", 1.0)));
		assertEquals("Elf", CharacterPanel.raceOf(Map.of("characterRace", 1.0)));
		assertEquals("-", CharacterPanel.raceOf(Map.of("occupation", "smith")));
		assertEquals("Dragon", CharacterPanel.raceOf(Map.of("characterRace", 5.0)));
		assertEquals("Wildborne", CharacterPanel.raceOf(Map.of("characterRace", 6.0)));
		assertEquals("Sprite", CharacterPanel.raceOf(Map.of("characterRace", 12.0)));
		assertEquals("Mermaid", CharacterPanel.raceOf(Map.of("characterRace", 13.0)));
		assertEquals("Believer", CharacterPanel.raceOf(Map.of("characterRace", 0.0)));
		assertEquals("Devil", CharacterPanel.raceOf(Map.of("characterRace", 666.0)));
		assertEquals("Devil", CharacterPanel.raceOf(Map.of("race", "devil", "characterRace", 99.0)));
		assertEquals("-", CharacterPanel.raceOf(Map.of("characterRace", 99.0)));
	}

	@Test
	void readsPlaytimeFromTheGameplayFile() {
		assertEquals(4523, CharacterPanel.playtimeIn("playtime: 4523\ninventory: x\n"));
		assertEquals(0, CharacterPanel.playtimeIn("inventory: x\n"));
		assertEquals(0, CharacterPanel.playtimeIn(""));
	}

	@Test
	void stripsMarkupForTheLineFont() {
		assertEquals("Sir Bob", CharacterSelectionMenu.strip("&6Sir &lBob"));
		assertEquals("Bob", CharacterSelectionMenu.strip("<gold>Bob</gold>"));
	}

	@Test
	void lineFontWidthsCoverPrintableAscii() {
		assertEquals(5, MenuText.width("A"));
		assertEquals(4, MenuText.width("~"));
		assertEquals(3, MenuText.width(" "));
		assertEquals("Haber..", MenuText.fit("Haberdasher", MenuText.width("Haber..")));
	}

	@Test
	void moneySymbolsPassThroughWithTheirWidths() {
		// gold, silver, penny, Dragon Coin, Street Cred: 1 px gap + glyph + the client's 1 px gap
		assertEquals(10, MenuText.width("\uED60"));
		assertEquals(9, MenuText.width("\uED61"));
		assertEquals(8, MenuText.width("\uED62"));
		assertEquals(10, MenuText.width("\uED63"));
		assertEquals(10, MenuText.width("\uED64"));
		assertEquals(4 + 10 + 4 + 4 + 8, MenuText.width("5\uED6020\uED62"));
		assertEquals("?", visible(new MenuText().text(8, 6, "\uED65", 0).build()));

		Component title = new MenuText().text(64, 143, "13.1k\uED60", 0x123456).build();
		assertEquals("13.1k\uED60", visible(title));
		TextComponent symbol = find(title, "\uED60");
		assertEquals(Key.key("lom", "charmenu/money_143"), symbol.font());
		assertEquals(TextColor.color(0xFFFFFF), symbol.color());
		assertEquals(Key.key("lom", "leaderboards/menu/line_143"), find(title, "1").font());

		// right() ends with the pen exactly at the edge: text there needs no pen shift after the last symbol
		List<Component> parts = new MenuText().right(167, 143, "5" + SYMBOLS_ENDING_ON_PENNY, 0).text(167, 143, "A", 0)
				.build().children();
		assertEquals("A", ((TextComponent) parts.get(parts.size() - 1)).content().substring(0, 1));
		assertEquals(SYMBOLS_ENDING_ON_PENNY.substring(SYMBOLS_ENDING_ON_PENNY.length() - 1),
				((TextComponent) parts.get(parts.size() - 2)).content());
	}

	/** Every symbol, then digits, ending on the penny symbol. */
	private static final String SYMBOLS_ENDING_ON_PENNY = "\uED6012\uED6134\uED63\uED64\uED62";

	@Test
	void walletRowShowsNoNumberWithoutAnAnswer() {
		MenuText none = new MenuText();
		CharacterSelectionMenu.walletLine(none, null, 0, 0);
		assertEquals("Wallet", visible(none.build()));

		MenuText some = new MenuText();
		CharacterSelectionMenu.walletLine(some, "5\uED6020\uED62", 0, 0);
		assertEquals("Wallet5\uED6020\uED62", visible(some.build()));
	}

	@Test
	void walletTextComesFromTheLookupOrNothing() {
		String id = UUID.randomUUID().toString();
		assertEquals("0\uED60", CharacterPanel.walletOf(c -> CompletableFuture.completedFuture(Optional.of("0\uED60")), id).join());
		assertNull(CharacterPanel.walletOf(null, id).join());
		assertNull(CharacterPanel.walletOf(c -> CompletableFuture.completedFuture(Optional.empty()), id).join());
		assertNull(CharacterPanel.walletOf(c -> CompletableFuture.failedFuture(new IllegalStateException()), id).join());
		assertNull(CharacterPanel.walletOf(c -> { throw new IllegalStateException(); }, id).join());
		assertNull(CharacterPanel.walletOf(c -> CompletableFuture.completedFuture(Optional.of("1\uED60")), "not-a-uuid").join());

		CompletableFuture<Optional<String>> later = new CompletableFuture<>();
		CompletableFuture<String> shown = CharacterPanel.walletOf(c -> later, id);
		assertFalse(shown.isDone());
		later.complete(Optional.of("13.1k\uED60"));
		assertEquals("13.1k\uED60", shown.join());
	}

	/** The title's characters as drawn: every text without the pen's private-use spaces and kerns. */
	private static String visible(Component c) {
		StringBuilder b = new StringBuilder();
		if (c instanceof TextComponent t)
			for (char ch : t.content().toCharArray()) if (ch < '\uE100' || ch > '\uE1FF') b.append(ch);
		for (Component child : c.children()) b.append(visible(child));
		return b.toString();
	}

	private static TextComponent find(Component c, String text) {
		if (c instanceof TextComponent t && t.content().startsWith(text)) return t;
		for (Component child : c.children()) {
			TextComponent found = find(child, text);
			if (found != null) return found;
		}
		return null;
	}

	@Test
	void racesPickTheirHudLook() {
		assertEquals(0, MenuRaces.look(null));
		assertEquals(0, MenuRaces.look("-"));
		assertEquals(0, MenuRaces.look("Lurikeen"));
		assertEquals(MenuRaces.LOOKS.indexOf("elf") + 1, MenuRaces.look("Elf"));
		assertEquals(0, MenuRaces.look("Believer"));
		assertEquals(0, MenuRaces.look("dead"));
		assertEquals(13, MenuRaces.DEAD);
		assertEquals(14, MenuRaces.look("Mermaid"));
		assertEquals(15, MenuRaces.look("Devil"));
		assertEquals(MenuRaces.LOOKS.indexOf("dragon") + 1, MenuRaces.look("Dragon"));
	}

}
