package net.sneakycharactermanager.paper.handlers.character;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class DeadCharactersTest {

    @Test
    void costIsMoneyVisionWorthRoundedAtLeastOne() {
        assertEquals(1, DeadCharacters.cost(null));
        assertEquals(1, DeadCharacters.cost(""));
        assertEquals(1, DeadCharacters.cost("%sneakysdg_networth%"));
        assertEquals(1, DeadCharacters.cost("0"));
        assertEquals(1235, DeadCharacters.cost("1234.6"));
        assertEquals(1_100_000, DeadCharacters.cost("1,100,000"));
        // capped at 115 million (Rob, 2026-12-13)
        assertEquals(115_000_000, DeadCharacters.cost("115000001"));
        assertEquals(115_000_000, DeadCharacters.cost("9e30"));
        assertEquals(115_000_000, DeadCharacters.capCost(400_000_000));
        assertEquals(1, DeadCharacters.capCost(-5));
    }

    @Test
    void yamlRoundTripsTheContractFields() throws Exception {
        UUID owner = UUID.randomUUID();
        DeadCharacters.Entry e = new DeadCharacters.Entry("c-1", owner, "Bob", "http://textures.minecraft.net/texture/ab",
                true, "dGV4", "c2ln", 555, 1764789000000L);
        String yaml = DeadCharacters.serialize(List.of(e));
        assertTrue(yaml.contains("cost: 555"));
        Map<String, DeadCharacters.Entry> back = DeadCharacters.parse(yaml);
        assertEquals(e, back.get("c-1"));
    }

    @Test
    void entriesWithoutAnOwnerAreSkipped() throws Exception {
        assertTrue(DeadCharacters.parse("x:\n  name: Nobody\n").isEmpty());
    }

    @Test
    void killableIdsParseOnePerLine() {
        assertEquals(List.of("a", "b"), DeadCharacters.parseIds("a\n\n b \na\n"));
    }
}
