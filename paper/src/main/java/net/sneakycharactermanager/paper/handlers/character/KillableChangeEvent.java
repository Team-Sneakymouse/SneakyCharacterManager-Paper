package net.sneakycharactermanager.paper.handlers.character;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A character was marked Killable (Perma, Monica's Lifenote) or stopped being Killable: unmarked, or it died and is
 * Dead now ({@link #isDied()}). Fired on the server thread after the change is saved. SneakyWishes keeps Monica's kiss
 * (+2222 max health) on Perma characters with it.
 */
public class KillableChangeEvent extends Event {

	private static final HandlerList handlers = new HandlerList();

	private final String characterId;
	private final boolean killable, died;
	private final Player wearer;

	public KillableChangeEvent(@NotNull String characterId, boolean killable, boolean died, @Nullable Player wearer) {
		this.characterId = characterId;
		this.killable = killable;
		this.died = died;
		this.wearer = wearer;
	}

	public @NotNull String getCharacterUUID() {
		return characterId;
	}

	/** Killable (Perma) now. */
	public boolean isKillable() {
		return killable;
	}

	/** It stopped being Killable because it died. */
	public boolean isDied() {
		return died;
	}

	/** The online player wearing the character, or null. */
	public @Nullable Player getPlayer() {
		return wearer;
	}

	@Override
	public @NotNull HandlerList getHandlers() {
		return handlers;
	}

	public static @NotNull HandlerList getHandlerList() {
		return handlers;
	}
}
