package dev.josemarcos.rustlandspearcooldown;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class RustlandSpearCooldown extends JavaPlugin implements Listener {
    private NamespacedKey temporaryModifier;

    @Override
    public void onEnable() {
        temporaryModifier = new NamespacedKey(this, "one_swap_ready");
        getServer().getPluginManager().registerEvents(this, this);
    }

    private boolean isSpear(ItemStack item) {
        return item != null && item.getType() != Material.AIR
                && item.getType().name().endsWith("_SPEAR");
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItem(event.getNewSlot());
        if (!isSpear(item)) return;

        // Temporarily boosts attack speed only across the weapon-swap tick.
        // No MINIMUM_ATTACK_CHARGE changes and no permanent item edits.
        addTemporaryModifier(item);
        player.getInventory().setItem(event.getNewSlot(), item);

        getServer().getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) return;
            ItemStack current = player.getInventory().getItem(event.getNewSlot());
            if (!isSpear(current)) return;
            removeTemporaryModifier(current);
            player.getInventory().setItem(event.getNewSlot(), current);
        }, 1L);
    }

    private void addTemporaryModifier(ItemStack item) {
        ItemAttributeModifiers existing = item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.itemAttributes();
        if (existing != null) {
            for (ItemAttributeModifiers.Entry entry : existing.modifiers()) {
                if (!temporaryModifier.equals(entry.modifier().getKey())) {
                    builder.addModifier(entry.attribute(), entry.modifier(), entry.getGroup(), entry.display());
                }
            }
        }
        AttributeModifier modifier = new AttributeModifier(
                temporaryModifier, 100.0, AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.MAINHAND);
        builder.addModifier(Attribute.ATTACK_SPEED, modifier, EquipmentSlotGroup.MAINHAND);
        item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, builder.build());
    }

    private void removeTemporaryModifier(ItemStack item) {
        ItemAttributeModifiers existing = item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (existing == null) return;
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.itemAttributes();
        boolean found = false;
        for (ItemAttributeModifiers.Entry entry : existing.modifiers()) {
            if (temporaryModifier.equals(entry.modifier().getKey())) {
                found = true;
            } else {
                builder.addModifier(entry.attribute(), entry.modifier(), entry.getGroup(), entry.display());
            }
        }
        if (found) item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, builder.build());
    }
}
