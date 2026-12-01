package dev.josemarcos.nospearcooldown;

import org.bukkit.Material;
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

        // Rede de segurança: a cada 2 ticks, limpa cooldown de lança de quem está segurando uma.
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : getServer().getOnlinePlayers()) {
                clear(p);
            }
        }, 20L, 2L);
    }

    private static boolean isSpear(ItemStack item) {
        if (item == null) return false;
        Material m = item.getType();
        return m.name().endsWith("_SPEAR");
    }

    /** Zera o cooldown de todos os tipos de lança que o jogador tiver nas mãos. */
    private void clear(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();
        if (isSpear(main) && p.hasCooldown(main)) p.setCooldown(main, 0);
        if (isSpear(off) && p.hasCooldown(off)) p.setCooldown(off, 0);
    }

    private void clearNextTick(Player p) {
        clear(p);
        getServer().getScheduler().runTask(this, () -> clear(p));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHeld(PlayerItemHeldEvent e) {
        clearNextTick(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        clearNextTick(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) clearNextTick(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) clearNextTick(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        clearNextTick(e.getPlayer());
    }
}
