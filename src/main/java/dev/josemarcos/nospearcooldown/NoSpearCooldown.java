package dev.josemarcos.nospearcooldown;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class NoSpearCooldown extends JavaPlugin implements Listener {

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);

        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : getServer().getOnlinePlayers()) {
                fix(p);
            }
        }, 20L, 2L);
    }

    private static boolean isSpear(ItemStack item) {
        if (item == null) return false;
        return item.getType().name().endsWith("_SPEAR");
    }

    /** Tira a carga mínima de ataque da lança (botão esquerdo) e zera cooldown de item (botão direito). */
    private static ItemStack fixItem(Player p, ItemStack item) {
        if (!isSpear(item)) return null;
        if (p.hasCooldown(item)) p.setCooldown(item, 0);
        Float min = item.getData(DataComponentTypes.MINIMUM_ATTACK_CHARGE);
        if (min == null || min > 0f) {
            item.setData(DataComponentTypes.MINIMUM_ATTACK_CHARGE, 0f);
            return item;
        }
        return null;
    }

    private void fix(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack changed = fixItem(p, main);
        if (changed != null) p.getInventory().setItemInMainHand(changed);

        ItemStack off = p.getInventory().getItemInOffHand();
        changed = fixItem(p, off);
        if (changed != null) p.getInventory().setItemInOffHand(changed);
    }

    private void fixNextTick(Player p) {
        fix(p);
        getServer().getScheduler().runTask(this, () -> fix(p));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHeld(PlayerItemHeldEvent e) {
        // o item do novo slot ainda não está na mão neste momento; corrige direto nele
        Player p = e.getPlayer();
        ItemStack next = p.getInventory().getItem(e.getNewSlot());
        ItemStack changed = fixItem(p, next);
        if (changed != null) p.getInventory().setItem(e.getNewSlot(), changed);
        fixNextTick(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        fixNextTick(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) fixNextTick(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) fixNextTick(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        fixNextTick(e.getPlayer());
    }
}
