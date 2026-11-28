package net.sneakycharactermanager.paper.commands;

import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.handlers.character.Character;
import org.bukkit.entity.Player;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.PluginManager;
import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.handlers.character.CharacterNickChangeEvent;
import net.sneakycharactermanager.paper.handlers.nametags.NametagManager;
import net.sneakycharactermanager.paper.util.ProxyMessagingUtil;
import org.mockito.MockedStatic;
import com.sneakyutils.signals.ChronicleEvent;
import net.sneakycharactermanager.paper.util.ChronicleRecorder;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommandNickTest {
    static class CapturingCommand extends CommandNick {
        String draft;
        String error;
        CharacterKey character;
        void openForm(Player player, CharacterKey character, String draft, String error) {
            this.character = character;
            this.draft = draft;
            this.error = error;
        }
    }

    @Test
    void nativeLengthLimitHonorsPermissionWithoutTruncatingRetry() {
        assertEquals(32, CommandNick.inputMaxLength(false, "Short name"));
        assertEquals(Integer.MAX_VALUE, CommandNick.inputMaxLength(true, "Short name"));
        assertEquals(100, CommandNick.inputMaxLength(false, "x".repeat(100)));
    }

    static Stream<Arguments> nicknames() {
        return Stream.of(
                Arguments.of("a".repeat(32), false, null),
                Arguments.of("a".repeat(33), false, "32"),
                Arguments.of("a".repeat(100), true, null),
                Arguments.of("  Áé čď ÆØ O'Name \"The-First\"  ", false, null),
                Arguments.of("Name_123", false, null),
                Arguments.of("Bad!", false, "special"),
                Arguments.of("<red>Name", false, "special"),
                Arguments.of("Name&c", false, "special"),
                Arguments.of("<red>Name!&c", true, null),
                Arguments.of("PrefixBaNnEdSuffix", false, "banned"),
                Arguments.of("PrefixBaNnEdSuffix", true, "banned"));
    }

    @ParameterizedTest
    @MethodSource("nicknames")
    void legacyArgumentsKeepValidationAndMutation(String raw, boolean format, String failure) {
        try (Fixture f = new Fixture(format)) {
            boolean result = f.command.execute(f.player, "nick", raw.split(" ", -1));
            assertEquals(failure == null, result);
            f.verifyMutation(raw, failure == null);
            assertNull(f.command.draft, "Arguments must not open a dialog");
        }
    }

    @ParameterizedTest
    @MethodSource("nicknames")
    void dialogUsesSameRulesWithoutNormalizingInput(String raw, boolean format, String failure) {
        try (Fixture f = new Fixture(format)) {
            f.command.handleSubmit(f.player, f.key, raw);
            f.verifyMutation(raw, failure == null);
            if (failure != null) {
                assertEquals(raw, f.command.draft);
                assertTrue(f.command.error.contains(failure), f.command.error);
            } else assertNull(f.command.draft);
        }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings = {"   "})
    void clearedFieldReopensWithoutSavingBlankName(String raw) {
        try (Fixture f = new Fixture(false)) {
            f.command.handleSubmit(f.player, f.key, raw);
            assertEquals(raw == null ? "" : raw, f.command.draft);
            assertTrue(f.command.error.contains("empty"));
            f.verifyMutation(raw, false);
        }
    }

    @Test
    void cancelledEventReopensWithoutMutation() {
        try (Fixture f = new Fixture(false)) {
            doAnswer(invocation -> {
                ((CharacterNickChangeEvent) invocation.getArgument(0)).setCancelled(true);
                return null;
            }).when(f.events).callEvent(any());
            f.command.handleSubmit(f.player, f.key, "New name");
            assertEquals("New name", f.command.draft);
            assertTrue(f.command.error.contains("cancelled"));
            f.verifyMutation("New name", false);
        }
    }

    @Test
    void cancelledLegacyCommandKeepsSilentFailure() {
        try (Fixture f = new Fixture(false)) {
            doAnswer(invocation -> {
                ((CharacterNickChangeEvent) invocation.getArgument(0)).setCancelled(true);
                return null;
            }).when(f.events).callEvent(any());
            assertFalse(f.command.execute(f.player, "nick", new String[]{"New", "name"}));
            verify(f.player, never()).sendMessage(any(net.kyori.adventure.text.Component.class));
            assertNull(f.command.draft);
            f.verifyMutation("New name", false);
        }
    }

    /** The admins' record: a rename that went through, with the old and new name. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"command", "dialog"})
    void aRenameIsReported(String how) {
        try (Fixture f = new Fixture(false); ChronicleRecorder chronicle = new ChronicleRecorder()) {
            doAnswer(call -> { chronicle.deliver(call.getArgument(0)); return null; }).when(f.events).callEvent(any());
            if (how.equals("command")) assertTrue(f.command.execute(f.player, "nick", new String[]{"New", "name"}));
            else f.command.handleSubmit(f.player, f.key, "New name");

            assertEquals(1, chronicle.reports.size());
            ChronicleEvent report = chronicle.reports.get(0);
            assertEquals("sneakycharactermanager.character_renamed", report.getType());
            assertEquals(f.id, report.getActor().getAccount());
            assertEquals(List.of(), report.getTargets());
            assertEquals(List.of(), report.getThings());
            assertNull(report.getPlace());
            assertEquals(java.util.Map.of("character_id", "character-id", "character_owner", f.id.toString(),
                    "old_name", "Old name", "new_name", "New name"), report.getDetails());
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"cancelled", "invalid", "unchanged"})
    void aRenameThatDidNotHappenIsNotReported(String why) {
        try (Fixture f = new Fixture(false); ChronicleRecorder chronicle = new ChronicleRecorder()) {
            doAnswer(call -> {
                if (why.equals("cancelled") && call.getArgument(0) instanceof CharacterNickChangeEvent e) e.setCancelled(true);
                chronicle.deliver(call.getArgument(0));
                return null;
            }).when(f.events).callEvent(any());
            f.command.handleSubmit(f.player, f.key, switch (why) {
                case "invalid" -> "Bad!";
                case "unchanged" -> "Old name";
                default -> "New name";
            });

            assertEquals(List.of(), chronicle.reports);
        }
    }

    static class Fixture implements AutoCloseable {
        final Player player = mock(Player.class);
        final UUID id = UUID.randomUUID();
        final CharacterKey key = new CharacterKey(id, "character-id");
        final Character character = mock(Character.class);
        final SneakyCharacterManager plugin = mock(SneakyCharacterManager.class);
        final PluginManager events = mock(PluginManager.class);
        final CapturingCommand command = new CapturingCommand();
        final MockedStatic<Character> characters = mockStatic(Character.class);
        final MockedStatic<SneakyCharacterManager> plugins = mockStatic(SneakyCharacterManager.class);
        final MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
        final MockedStatic<ProxyMessagingUtil> proxy = mockStatic(ProxyMessagingUtil.class);

        Fixture(boolean format) {
            when(player.getUniqueId()).thenReturn(id);
            when(player.hasPermission("sneakycharacters.command.nick")).thenReturn(true);
            when(player.hasPermission("sneakycharacters.formatnames")).thenReturn(format);
            when(character.getCharacterUUID()).thenReturn("character-id");
            when(character.getKey()).thenReturn(key);
            when(character.getName()).thenReturn("Old name");
            when(character.getDisplayName()).thenReturn("Rendered name");
            characters.when(() -> Character.get(player)).thenReturn(character);
            plugins.when(SneakyCharacterManager::getInstance).thenReturn(plugin);
            YamlConfiguration config = new YamlConfiguration();
            config.set("bannedWords", List.of("banned"));
            when(plugin.getConfig()).thenReturn(config);
            plugin.nametagManager = mock(NametagManager.class);
            bukkit.when(Bukkit::getPluginManager).thenReturn(events);
        }

        void verifyMutation(String raw, boolean success) {
            if (success) {
                verify(character).setName(raw);
                verify(plugin.nametagManager).nicknamePlayer(player, "Rendered name");
                proxy.verify(() -> ProxyMessagingUtil.sendByteArray(player, "updateCharacter",
                        player.getUniqueId().toString(), "character-id", 2, raw));
                var event = org.mockito.ArgumentCaptor.forClass(CharacterNickChangeEvent.class);
                verify(events).callEvent(event.capture());
                assertEquals(raw, event.getValue().getNewName());
            } else {
                verify(character, never()).setName(anyString());
                verifyNoInteractions(plugin.nametagManager);
                proxy.verifyNoInteractions();
            }
        }

        public void close() {
            proxy.close(); bukkit.close(); plugins.close(); characters.close();
        }
    }

    @Test
    void invalidSubmissionReopensWithExactDraftAndExplanation() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.hasPermission("sneakycharacters.command.nick")).thenReturn(true);
        Character character = mock(Character.class);
        when(character.getCharacterUUID()).thenReturn("character-id");
        CharacterKey key = new CharacterKey(UUID.randomUUID(), "character-id");
        when(character.getKey()).thenReturn(key);
        String raw = "  " + "a".repeat(33) + "  ";
        try (var characters = mockStatic(Character.class)) {
            characters.when(() -> Character.get(player)).thenReturn(character);
            CapturingCommand command = new CapturingCommand();
            command.handleSubmit(player, key, raw);
            assertEquals(raw, command.draft);
            assertTrue(command.error.contains("32"));
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"permission", "missing", "switched", "otherOwner"})
    void submissionRechecksContext(String state) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.hasPermission("sneakycharacters.command.nick")).thenReturn(!state.equals("permission"));
        CharacterKey opened = new CharacterKey(UUID.randomUUID(), "character-id");
        Character character = mock(Character.class);
        when(character.getCharacterUUID()).thenReturn(state.equals("switched") ? "other-id" : "character-id");
        // otherOwner: now wearing a character with the same ID that belongs to someone else
        when(character.getKey()).thenReturn(switch (state) {
            case "switched" -> new CharacterKey(opened.owner(), "other-id");
            case "otherOwner" -> new CharacterKey(UUID.randomUUID(), "character-id");
            default -> opened;
        });
        String raw = "x".repeat(33);
        try (var characters = mockStatic(Character.class)) {
            characters.when(() -> Character.get(player)).thenReturn(state.equals("missing") ? null : character);
            CapturingCommand command = new CapturingCommand();
            command.handleSubmit(player, opened, raw);
            assertEquals(raw, command.draft);
            String expected = switch (state) {
                case "permission" -> "permission";
                case "missing" -> "retrieve character";
                default -> "changed";
            };
            assertTrue(command.error.contains(expected), command.error);
            verify(character, never()).setName(anyString());
        }
    }

    @Test
    void zeroArgumentsOpensNativeDialog() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.hasPermission(anyString())).thenReturn(true);
        Character character = mock(Character.class);
        when(character.getCharacterUUID()).thenReturn("character-id");
        when(character.getName()).thenReturn("Current name");
        CharacterKey key = new CharacterKey(UUID.randomUUID(), "character-id");
        when(character.getKey()).thenReturn(key);
        try (var characters = mockStatic(Character.class)) {
            characters.when(() -> Character.get(player)).thenReturn(character);
            CapturingCommand command = new CapturingCommand();
            assertTrue(command.execute(player, "nick", new String[0]));
            assertEquals("Current name", command.draft);
            assertEquals(key, command.character);
        }
    }
}
