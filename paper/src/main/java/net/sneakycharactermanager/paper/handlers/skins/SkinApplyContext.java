package net.sneakycharactermanager.paper.handlers.skins;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.Nullable;

public final class SkinApplyContext {

    @Nullable private final String skinStateLabel;
    @Nullable private final SkullMeta skullMeta;
    @Nullable private final ItemStack characterHead;
    @Nullable private final Inventory inventory;
    private final int index;
    private final boolean recordSkinState;
    private final boolean updateProxyCharacter;
    private final boolean quiet;

    private SkinApplyContext(@Nullable String skinStateLabel, @Nullable SkullMeta skullMeta,
                             @Nullable ItemStack characterHead, @Nullable Inventory inventory, int index,
                             boolean recordSkinState, boolean updateProxyCharacter, boolean quiet) {
        this.skinStateLabel = skinStateLabel;
        this.skullMeta = skullMeta;
        this.characterHead = characterHead;
        this.inventory = inventory;
        this.index = index;
        this.recordSkinState = recordSkinState;
        this.updateProxyCharacter = updateProxyCharacter;
        this.quiet = quiet;
    }

    public static SkinApplyContext defaults() {
        return new SkinApplyContext(null, null, null, null, 0, true, true, false);
    }

    public static SkinApplyContext forMenu(SkullMeta skullMeta, ItemStack characterHead, Inventory inventory, int index) {
        return new SkinApplyContext(null, skullMeta, characterHead, inventory, index, false, false, false);
    }

    public static SkinApplyContext withSkinStateLabel(String label) {
        return new SkinApplyContext(label, null, null, null, 0, true, true, false);
    }

    /** Preload / queue only — does not apply to the player or update proxy character YAML. */
    public static SkinApplyContext preload() {
        return new SkinApplyContext(null, null, null, null, 0, false, false, false);
    }

    /** Same context, but the "Your skin has been updated" chat line is skipped. The skin still applies and is recorded. */
    public SkinApplyContext asQuiet() {
        return new SkinApplyContext(skinStateLabel, skullMeta, characterHead, inventory, index,
                recordSkinState, updateProxyCharacter, true);
    }

    @Nullable public String skinStateLabel() { return skinStateLabel; }
    @Nullable public SkullMeta skullMeta() { return skullMeta; }
    @Nullable public ItemStack characterHead() { return characterHead; }
    @Nullable public Inventory inventory() { return inventory; }
    public int index() { return index; }
    public boolean recordSkinState() { return recordSkinState; }
    public boolean updateProxyCharacter() { return updateProxyCharacter; }
    public boolean quiet() { return quiet; }
}
