package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import net.sneakycharactermanager.common.JimmyCharacter;

class CharacterOrderTest {

    private static final String OWNER = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final String J = JimmyCharacter.id(OWNER);

    @Test
    void jimmyFirstThenStoredOrderThenNewOnes() {
        List<String> out = CharacterOrder.sorted(List.of("a", "b", J, "c", "d"), Function.identity(), OWNER, List.of("c", "a", "gone"));
        assertEquals(List.of(J, "c", "a", "b", "d"), out);
    }

    @Test
    void anotherAccountsJimmyIdIsJustACharacter() {
        String other = JimmyCharacter.id("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        assertEquals(List.of(J, "a", other), CharacterOrder.sorted(List.of("a", other, J), Function.identity(), OWNER, List.of()));
    }

    @Test
    void moveTakesTheTargetsPlace() {
        List<String> shown = List.of(J, "a", "b", "c");
        assertEquals(List.of("b", "c", "a"), CharacterOrder.move(shown, OWNER, "a", 3));
        assertEquals(List.of("c", "a", "b"), CharacterOrder.move(shown, OWNER, "c", 1));
    }

    @Test
    void jimmyStaysFirstAndCantMove() {
        List<String> shown = List.of(J, "a", "b");
        assertEquals(List.of("b", "a"), CharacterOrder.move(shown, OWNER, "b", 0), "onto Jimmy: right after him");
        assertEquals(List.of("a", "b"), CharacterOrder.move(shown, OWNER, J, 2), "Jimmy can't be moved");
        assertEquals(List.of("b", "a"), CharacterOrder.move(shown, OWNER, "a", 40), "past the end: last");
    }

    @Test
    void parseSkipsBlanksAndDuplicates() {
        assertEquals(List.of("a", "b"), CharacterOrder.parse("a\r\n\nb\na\n"));
    }
}
