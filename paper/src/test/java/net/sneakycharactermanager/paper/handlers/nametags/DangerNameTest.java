package net.sneakycharactermanager.paper.handlers.nametags;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.sneakyutils.danger.Danger;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.sneakycharactermanager.paper.handlers.nametags.NameplateFixture.Plate;

/** The red name of a character in Danger Mode: what turns red, and when viewers are told. */
class DangerNameTest {

    @AfterEach
    void tearDown() {
        Danger.source(null);
    }

    private static Component mini(String text) {
        return MiniMessage.miniMessage().deserialize(text);
    }

    /** The text drawn red, then the rest, each in reading order. */
    private static String[] split(Component component) {
        StringBuilder red = new StringBuilder();
        StringBuilder rest = new StringBuilder();
        walk(component, null, red, rest);
        return new String[] {red.toString(), rest.toString()};
    }

    private static void walk(Component c, TextColor inherited, StringBuilder red, StringBuilder rest) {
        TextColor color = c.color() == null ? inherited : c.color();
        if (c instanceof TextComponent text) (DangerName.RED.equals(color) ? red : rest).append(text.content());
        for (Component child : c.children()) walk(child, color, red, rest);
    }

    @Test
    void theWholeNameTurnsRedWhateverColoursItHas() {
        for (String name : new String[] {"Bob Ross", "<blue>Bob Ross", "<gradient:#E0218A:#F8C8DC>Bob Ross</gradient>", "<green>Bob <bold>Ross"}) {
            assertArrayEquals(new String[] {"Bob Ross", ""}, split(DangerName.paint(mini(name), "Bob Ross")), name);
        }
    }

    @Test
    void prefixSuffixTitleAndAccountKeepTheirLook() {
        Component plate = mini("<white><gold>[PD] </gold><blue>Bob</blue> ♂<newline><gray>Bob the Painter");
        assertArrayEquals(new String[] {"Bob", "[PD]  ♂\nBob the Painter"}, split(DangerName.paint(plate, "Bob")));
    }

    @Test
    void anotherNameOnThePlateIsLeftAlone() {
        Component masked = mini("<white>???<newline><gray>[Bob]");
        assertSame(masked, DangerName.paint(masked, "Bob"));
        assertSame(masked, DangerName.paint(masked, null));
    }

    @Test
    void theRefresherTellsCurrentViewersWhenTheSwitchChanges() {
        try (NameplateFixture f = new NameplateFixture()) {
            NameTagRefresher refresher = new NameTagRefresher(f.manager);
            Set<Player> dangerous = new HashSet<>();
            Danger.source(dangerous::contains);
            Player owner = f.character("Owner");
            when(f.characterOf(owner).getName()).thenReturn("<blue>Owner");
            Player viewer = f.player("Viewer");
            f.nick(owner);
            Plate plate = f.plate(owner);
            plate.trackers.add(viewer);
            refresher.run();
            refresher.run();
            verify(plate.entity, times(1)).sendCharacter(viewer);

            dangerous.add(owner);
            refresher.run();
            refresher.run();
            InOrder on = inOrder(plate.entity);
            on.verify(plate.entity).setRedName("Owner");
            on.verify(plate.entity).updatePackets("Owner (character)", null);
            on.verify(plate.entity).sendCharacter(viewer);
            verify(plate.entity, times(2)).sendCharacter(viewer);

            dangerous.clear();
            refresher.run();
            verify(plate.entity).setRedName(null);
            verify(plate.entity, times(3)).sendCharacter(viewer);
        }
    }

    @Test
    void monicaIsNeverRedButAnotherCharacterWithThatNameIs() {
        try (NameplateFixture f = new NameplateFixture()) {
            Danger.source(player -> true);
            Player account = f.character("Account");
            when(f.characterOf(account).getName()).thenReturn("Monica Rupert");
            Player character = f.character("Character");
            when(f.characterOf(character).getName()).thenReturn("Monica Rupert");
            when(f.characterOf(character).getCharacterUUID()).thenReturn(DangerName.MONICA_CHARACTER);
            Player namesake = f.character("Namesake");
            when(f.characterOf(namesake).getName()).thenReturn("Monica Rupert");
            assertEquals("Monica Rupert", DangerName.of(account));

            when(account.getUniqueId()).thenReturn(DangerName.MONICA_ACCOUNT);
            assertNull(DangerName.of(account));
            assertNull(DangerName.of(character));
            assertEquals("Monica Rupert", DangerName.of(namesake));
        }
    }

    @Test
    void aJimmyIsNeverRedButAnotherCharacterCalledJimmyIs() {
        try (NameplateFixture f = new NameplateFixture()) {
            Danger.source(player -> true);
            Player jimmy = f.character("Jimmy");
            when(f.characterOf(jimmy).getName()).thenReturn("Private Jimmy");
            assertEquals("Private Jimmy", DangerName.of(jimmy));

            when(f.characterOf(jimmy).isJimmy()).thenReturn(true);
            assertNull(DangerName.of(jimmy));
        }
    }

    @Test
    void aHiddenNameStaysHidden() {
        try (NameplateFixture f = new NameplateFixture()) {
            Danger.source(player -> true);
            Player owner = f.character("Owner");
            when(f.characterOf(owner).getName()).thenReturn("Owner");
            Player viewer = f.player("Viewer");
            f.nick(owner);
            Plate plate = f.plate(owner);
            plate.trackers.add(viewer);
            f.manager.setHidingOwnName(owner, true);
            new NameTagRefresher(f.manager).run();
            verify(plate.entity, never()).sendCharacter(viewer);
            verify(plate.entity, atLeastOnce()).sendOff(viewer);
        }
    }
}
