package dev.josemarcos.nospearcooldown;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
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

    private static final NamespacedKey FAST_KEY = NamespacedKey.fromString("nospearcooldown:fast_attack");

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
        boolean changed = false;

        Float min = item.getData(DataComponentTypes.MINIMUM_ATTACK_CHARGE);
        if (min == null || min > 0f) {
            item.setData(DataComponentTypes.MINIMUM_ATTACK_CHARGE, 0f);
            changed = true;
        }

        // Velocidade de ataque enorme: a recarga de ataque (que zera ao trocar de item) enche em ~1 tick.
        ItemAttributeModifiers attrs = item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (attrs != null) {
            boolean has = false;
            for (ItemAttributeModifiers.Entry en : attrs.modifiers()) {
                if (FAST_KEY.equals(en.modifier().getKey())) {
                    has = true;
                    break;
                }
            }
            if (!has) {
                ItemAttributeModifiers.Builder b = ItemAttributeModifiers.itemAttributes();
                for (ItemAttributeModifiers.Entry en : attrs.modifiers()) {
                    b.addModifier(en.attribute(), en.modifier(), en.getGroup(), en.display());
                }
                b.addModifier(
                        Attribute.ATTACK_SPEED,
                        new AttributeModifier(FAST_KEY, 100.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND),
                        EquipmentSlotGroup.MAINHAND);
                item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, b.build());
                changed = true;
            }
        }

        return changed ? item : null;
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
