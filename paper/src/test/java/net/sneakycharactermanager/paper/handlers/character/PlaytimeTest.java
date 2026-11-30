package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PlaytimeTest {

	@Test
	void formatsHoursAndMinutes() {
		assertEquals("0m", Playtime.format(0));
		assertEquals("0m", Playtime.format(59));
		assertEquals("34m", Playtime.format(34 * 60 + 5));
		assertEquals("12h 34m", Playtime.format(12 * 3600 + 34 * 60));
		assertEquals("50h 0m", Playtime.format(50 * 3600));
		assertEquals("0m", Playtime.format(-5));
	}

	@Test
	void addsTimeWornToTheFileTotal() {
		assertEquals(100, Playtime.total(100, 0, 5_000_000));            // not worn
		assertEquals(160, Playtime.total(100, 1_000_000, 1_060_000));    // worn a minute
		assertEquals(100, Playtime.total(100, 1_060_000, 1_000_000));    // clock went back
	}

	@Test
	void repeatedSavesWriteTheSameRunningTotal() {
		long base = 600, since = 10_000;
		long first = Playtime.total(base, since, 70_000);
		long second = Playtime.total(base, since, 130_000);
		assertEquals(660, first);
		assertEquals(720, second);   // not 660 + 120
	}
}
