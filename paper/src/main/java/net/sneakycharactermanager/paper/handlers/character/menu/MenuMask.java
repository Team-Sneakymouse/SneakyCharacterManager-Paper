package net.sneakycharactermanager.paper.handlers.character.menu;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Ported from SneakyRacials' Mask (SneakyCalendar's Mask in Java), trimmed to menus. While the /char menu is open its
 * panel art lies over the player's inventory, and the game draws the inventory's items over anything in the menu. So for
 * as long as the menu is open, the player's client is shown their own slots as the panel's items ({@link #show}) or
 * empty: only what they see; their real items are never touched, and when the menu closes the real ones are sent again
 * (updateInventory, a tick later).
 *
 * It's done where the server's packets leave for the player (a handler in their connection's pipeline): every container
 * packet for the menu goes out with the player's slots replaced. There's no API for this, so it's the server's own
 * classes by reflection (Paper runs Mojang's names); if that ever fails the console says so once and the items just show.
 *
 * The client has one copy of the player's slots: an open menu's player slots are the same stacks the HUD hotbar draws
 * (and the HUD stays visible under the menu). So whatever is shown in the menu's hotbar row also shows in the HUD,
 * whichever packet carries it; no packet rewrite can keep the two apart. Only invisible items ({@code lom:invisible}
 * buttons) may go in the hotbar row; anything that should be seen there belongs in the art.
 */
public final class MenuMask {

    private static final String HANDLER = "sneakycharactermanager_mask";
    private static final int ANY = -1;

    /** the menu each player has open: its container id (ANY until known) and size */
    private final Map<UUID, int[]> open = new ConcurrentHashMap<>();
    /** what's shown in the player's 36 slots (inventory top left .. hotbar last) while the menu is open */
    private final Map<UUID, Object[]> fakes = new ConcurrentHashMap<>();

    private final Plugin plugin;
    private volatile boolean broken;
    private Class<?> setContent, setSlot, setInventory;
    private MethodHandle contentId, contentState, contentItems, contentCarried, newContent;
    private MethodHandle slotId, slotState, slotSlot, newSlot;
    private MethodHandle invSlot, newInventory, asNms;
    private Object empty;

    public MenuMask(Plugin plugin) {
        this.plugin = plugin;
    }

    private void load() throws ReflectiveOperationException {
        if (empty != null) return;
        MethodHandles.Lookup l = MethodHandles.publicLookup();
        Class<?> stack = Class.forName("net.minecraft.world.item.ItemStack");
        setContent = Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket");
        contentId = l.findVirtual(setContent, "containerId", MethodType.methodType(int.class));
        contentState = l.findVirtual(setContent, "stateId", MethodType.methodType(int.class));
        contentItems = l.findVirtual(setContent, "items", MethodType.methodType(List.class));
        contentCarried = l.findVirtual(setContent, "carriedItem", MethodType.methodType(stack));
        newContent = l.findConstructor(setContent, MethodType.methodType(void.class, int.class, int.class, List.class, stack));
        setSlot = Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket");
        slotId = l.findVirtual(setSlot, "getContainerId", MethodType.methodType(int.class));
        slotState = l.findVirtual(setSlot, "getStateId", MethodType.methodType(int.class));
        slotSlot = l.findVirtual(setSlot, "getSlot", MethodType.methodType(int.class));
        newSlot = l.findConstructor(setSlot, MethodType.methodType(void.class, int.class, int.class, int.class, stack));
        setInventory = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket");
        invSlot = l.findVirtual(setInventory, "slot", MethodType.methodType(int.class));
        newInventory = l.findConstructor(setInventory, MethodType.methodType(void.class, int.class, stack));
        Class<?> craft = Class.forName(org.bukkit.Bukkit.getServer().getClass().getPackageName() + ".inventory.CraftItemStack");
        asNms = l.findStatic(craft, "asNMSCopy", MethodType.methodType(stack, ItemStack.class));
        empty = stack.getField("EMPTY").get(null);
    }

    /** Before the menu opens for p (size: its slots): from now on their own slots go out masked. */
    public void opening(Player p, int size) {
        if (broken) return;
        try {
            load();
            Channel ch = channel(p);
            if (ch.pipeline().get(HANDLER) == null) ch.pipeline().addBefore("packet_handler", HANDLER, new Handler(p.getUniqueId()));
            open.put(p.getUniqueId(), new int[] {ANY, size});
        } catch (Throwable ex) {
            fail(ex);
        }
    }

    /** The menu is open: only its container (not one opened after) is masked. */
    public void opened(Player p) {
        int[] o = open.get(p.getUniqueId());
        if (o == null) return;
        try {
            Object sp = p.getClass().getMethod("getHandle").invoke(p);
            Object menu = sp.getClass().getField("containerMenu").get(sp);
            o[0] = menu.getClass().getField("containerId").getInt(menu);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            fail(ex);
            open.remove(p.getUniqueId());
        }
    }

    /**
     * The menu closed: real items from now on (true if they were masked: send them). Not while another menu is opening
     * in its place (its container isn't known yet).
     */
    public boolean closed(Player p) {
        int[] o = open.get(p.getUniqueId());
        if (o == null || o[0] == ANY) return false;
        open.remove(p.getUniqueId());
        fakes.remove(p.getUniqueId());
        return true;
    }

    public void forget(UUID id) {
        open.remove(id);
        fakes.remove(id);
    }

    /** While the menu is open, p's slots show these (items[0]: inventory top left .. items[35]: hotbar last; null: empty). */
    public void show(Player p, ItemStack[] items) {
        if (broken) return;
        try {
            load();
            Object[] a = new Object[items.length];
            for (int i = 0; i < items.length; i++) a[i] = items[i] == null || items[i].getType().isAir() ? empty : asNms.invoke(items[i]);
            fakes.put(p.getUniqueId(), a);
        } catch (Throwable ex) {
            fail(ex);
        }
    }

    private Object fake(Object[] f, int i) {
        return f != null && i >= 0 && i < f.length ? f[i] : empty;
    }

    private static Channel channel(Player p) throws ReflectiveOperationException {
        Object sp = p.getClass().getMethod("getHandle").invoke(p);
        Object listener = sp.getClass().getField("connection").get(sp);
        Object connection = findField(listener.getClass(), "connection").get(listener);
        return (Channel) connection.getClass().getField("channel").get(connection);
    }

    private static java.lang.reflect.Field findField(Class<?> c, String name) throws NoSuchFieldException {
        for (Class<?> k = c; k != null; k = k.getSuperclass())
            try {
                java.lang.reflect.Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // its superclass, then
            }
        throw new NoSuchFieldException(name);
    }

    private void fail(Throwable ex) {
        if (broken) return;
        broken = true;
        plugin.getLogger().warning("Couldn't mask the inventory under the /char panel (" + ex + "); items will show.");
    }

    private Object masked(int[] o, Object[] f, Object msg) throws Throwable {
        Class<?> c = msg.getClass();
        if (c == setContent) {
            int id = (int) contentId.invoke(msg);
            if (!matches(o, id)) return msg;
            @SuppressWarnings("unchecked")
            List<Object> items = new ArrayList<>((List<Object>) contentItems.invoke(msg));
            for (int i = o[1]; i < items.size(); i++) items.set(i, fake(f, i - o[1]));
            return newContent.invoke(id, (int) contentState.invoke(msg), items, contentCarried.invoke(msg));
        }
        if (c == setSlot) {
            int id = (int) slotId.invoke(msg), slot = (int) slotSlot.invoke(msg);
            if (!matches(o, id) || slot < o[1]) return msg;
            return newSlot.invoke(id, (int) slotState.invoke(msg), slot, fake(f, slot - o[1]));
        }
        if (c == setInventory) {
            // the player's own slot: 9..35 their inventory, 0..8 the hotbar (after it in the menu)
            int slot = (int) invSlot.invoke(msg);
            return newInventory.invoke(slot, slot >= 9 && slot < 36 ? fake(f, slot - 9) : slot < 9 ? fake(f, 27 + slot) : empty);
        }
        return msg;
    }

    private static boolean matches(int[] o, int id) {
        return o[0] == ANY ? id != 0 : id == o[0];
    }

    private final class Handler extends ChannelDuplexHandler {
        private final UUID who;

        Handler(UUID who) {
            this.who = who;
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            int[] o = open.get(who);
            if (o != null && !broken) {
                try {
                    msg = masked(o, fakes.get(who), msg);
                } catch (Throwable ex) {
                    fail(ex);
                }
            }
            super.write(ctx, msg, promise);
        }
    }
}
