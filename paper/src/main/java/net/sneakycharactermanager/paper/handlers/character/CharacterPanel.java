package net.sneakycharactermanager.paper.handlers.character;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;


import me.clip.placeholderapi.PlaceholderAPI;
import net.sneakycharactermanager.paper.SneakyCharacterManager;
import net.sneakycharactermanager.paper.api.character.CharacterKey;
import net.sneakycharactermanager.paper.api.wallet.WalletLookup;
import net.sneakycharactermanager.paper.handlers.character.menu.UrealmsCards;
import net.sneakycharactermanager.paper.handlers.character.menu.Variables;

/**
 * What the /char panel shows for one character. Race, play time and wallet load asynchronously; each is null
 * until it's here, and the menu redraws as each arrives ({@code onChange}, main thread). Total level and wanted stars
 * exist only for a character someone is playing right now, so they're read (PlaceholderAPI) only for that one.
 */
final class CharacterPanel {

    /** MagicSpells' characterRace numbers (SneakyRacials config.yml race.variable-races; 5 dragon, 6 wildborne). */
    private static final List<String> RACE_NUMBERS = List.of("believer", "elf", "dwarf", "kobold", "fae", "dragon", "wildborne",
            "giant", "gnome", "turtle", "centaur", "ogre", "sprite", "mermaid");
    /** The staff-given Devil race: number 666, far past the others. */
    private static final String DEVIL = "devil";
    private static final int DEVIL_NUMBER = 666;

    final CharacterKey key;
    String race;
    Long playtime;
    /** The wallet as the economy writes it ({@link WalletLookup}); stays null without an answer. */
    String wallet;
    /** The two URealms cards, drawn once the race is known. */
    private List<ItemStack> cards;

    CharacterPanel(CharacterKey key) {
        this.key = key;
    }

    /** Starts every lookup; {@code onChange} runs on the main thread after each one lands. */
    void load(Runnable onChange) {
        SneakyCharacterManager plugin = SneakyCharacterManager.getInstance();
        Variables.character(key.characterId()).whenComplete((v, ex) -> Bukkit.getScheduler().runTask(plugin, () -> {
            Map<String, Object> values = v == null ? Map.of() : v;
            race = values.isEmpty() ? "?" : raceOf(values);
            onChange.run();
        }));
        walletOf(Bukkit.getServicesManager().load(WalletLookup.class), key.characterId()).thenAccept(text -> {
            if (text != null) Bukkit.getScheduler().runTask(plugin, () -> {
                wallet = text;
                onChange.run();
            });
        });
        Player wearer = Character.wearerOf(key);
        Character worn = wearer == null ? null : Character.get(wearer);
        if (worn != null && worn.getKey().equals(key)) {
            playtime = worn.getPlaytimeSeconds();
        } else {
            GameplayFile.latest(GameplayFile.of(key)).whenComplete((content, ex) -> Bukkit.getScheduler().runTask(plugin, () -> {
                playtime = content == null ? 0L : playtimeIn(content);
                onChange.run();
            }));
        }
    }

    /** The URealms cards under the wallet ({@link UrealmsCards}), or none while the race is loading. */
    List<ItemStack> cards() {
        if (cards == null && race != null) cards = UrealmsCards.of(race, key.characterId());
        return cards == null ? List.of() : cards;
    }

    /** Live play time of a worn character, so reopening the menu shows the current total. */
    long playtimeNow() {
        Player wearer = Character.wearerOf(key);
        Character worn = wearer == null ? null : Character.get(wearer);
        if (worn != null && worn.getKey().equals(key)) return worn.getPlaytimeSeconds();
        return playtime == null ? 0 : playtime;
    }

    /** The player playing this character right now, or null. */
    Player wearer() {
        return Character.wearerOf(key);
    }

    /** SneakyLeveling's total level of whoever plays this character, or null if no one does / no PlaceholderAPI. */
    String totalLevel() {
        String v = placeholder("%sneakyleveling_total_level%");
        return v == null || v.equals("0") ? null : v;
    }

    /** SneakyCrime wanted stars (0..5) of whoever plays this character, 0 if no one does. */
    int wantedStars() {
        String v = placeholder("%sneakycrime_stars%");
        try {
            return v == null ? 0 : Math.max(0, Math.min(5, Integer.parseInt(v.trim())));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String placeholder(String text) {
        Player p = wearer();
        if (p == null || !SneakyCharacterManager.getInstance().papiActive) return null;
        String out = PlaceholderAPI.setPlaceholders(p, text);
        return out == null || out.equals(text) || out.isBlank() ? null : out.trim();
    }

    /**
     * What {@code lookup} (the registered {@link WalletLookup}, or null) answers for a character: the text to show, or
     * null for no amount (no lookup, an id that is not a UUID, an empty answer, a failure). Never fails.
     */
    static CompletableFuture<String> walletOf(WalletLookup lookup, String characterId) {
        if (lookup == null) return CompletableFuture.completedFuture(null);
        CompletableFuture<Optional<String>> answer;
        try {
            answer = lookup.wallet(UUID.fromString(characterId));
        } catch (RuntimeException e) {
            return CompletableFuture.completedFuture(null);
        }
        if (answer == null) return CompletableFuture.completedFuture(null);
        return answer.handle((text, failure) -> failure != null || text == null ? null : text.orElse(null));
    }

    static long playtimeIn(String gameplayFile) {
        if (gameplayFile.isEmpty()) return 0;
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(gameplayFile);
        } catch (InvalidConfigurationException e) {
            return 0;
        }
        return Math.max(0, config.getLong(Playtime.KEY, 0));
    }

    /**
     * A character's race from its SneakyVariables values, as SneakyRacials works it out: the {@code race} string, else
     * a variable named after a race that's set, else MagicSpells' {@code characterRace} number; "-" if none.
     */
    static String raceOf(Map<String, Object> values) {
        String race = Variables.text(values, "race");
        if (race == null) {
            for (int i = 1; i < RACE_NUMBERS.size() && race == null; i++)
                if (Variables.number(values, RACE_NUMBERS.get(i)) > 0) race = RACE_NUMBERS.get(i);
            if (race == null && Variables.number(values, DEVIL) > 0) race = DEVIL;
        }
        if (race == null) {
            long n = Variables.number(values, "characterRace");
            if (values.containsKey("characterRace") && n >= 0 && n < RACE_NUMBERS.size()) race = RACE_NUMBERS.get((int) n);
            else if (n == DEVIL_NUMBER) race = DEVIL;
        }
        if (race == null) return "-";
        return race.substring(0, 1).toUpperCase(Locale.ROOT) + race.substring(1);
    }

    static String pronouns(Gender gender) {
        if (gender == null) return "";
        return switch (gender) {
            case FEMININE -> "she/her";
            case NONBINARY -> "they/them";
            case MASCULINE -> "he/him";
        };
    }
}
