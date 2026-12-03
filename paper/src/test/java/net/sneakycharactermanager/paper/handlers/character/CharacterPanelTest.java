package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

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
		assertEquals("Believer", CharacterPanel.raceOf(Map.of("characterRace", 0.0)));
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
	void racesPickTheirHudLook() {
		assertEquals(0, MenuRaces.look(null));
		assertEquals(0, MenuRaces.look("-"));
		assertEquals(0, MenuRaces.look("Lurikeen"));
		assertEquals(MenuRaces.RACES.indexOf("elf") + 1, MenuRaces.look("Elf"));
		assertEquals(0, MenuRaces.look("Believer"));
		assertEquals(MenuRaces.RACES.indexOf("dragon") + 1, MenuRaces.look("Dragon"));
	}

	@Test
	void noStoredHatWithoutAnInventory() {
		org.junit.jupiter.api.Assertions.assertNull(CharacterPanel.hatIn(""));
		org.junit.jupiter.api.Assertions.assertNull(CharacterPanel.hatIn("playtime: 12"));
		org.junit.jupiter.api.Assertions.assertNull(CharacterPanel.hatIn("inventory: [broken"));
	}
}
