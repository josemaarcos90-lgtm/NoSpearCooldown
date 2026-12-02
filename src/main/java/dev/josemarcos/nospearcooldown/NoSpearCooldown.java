package dev.josemarcos.nospearcooldown;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Ao trocar para uma lança, a recarga de ataque fica cheia na hora (impulso temporário de velocidade
 * de ataque no jogador). No primeiro golpe o impulso some e a recarga volta ao normal,
 * então usar a lança várias vezes em seguida continua tendo espera.
 */
public final class NoSpearCooldown extends JavaPlugin implements Listener {

    private static final NamespacedKey FAST_KEY = NamespacedKey.fromString("nospearcooldown:fast_attack");

    /** Jogadores que acabaram de pegar a lança e ainda não bateram. */
    private final Set<UUID> armed = new HashSet<>();
    /** Jogadores que estavam com lança na mão no tick anterior. */
    private final Set<UUID> holding = new HashSet<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);

        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player p : getServer().getOnlinePlayers()) {
                tick(p);
            }
        }, 20L, 1L);
    }

    @Override
    public void onDisable() {
        for (Player p : getServer().getOnlinePlayers()) {
            unboost(p);
        }
    }

    private static boolean isSpear(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SPEAR");
    }

    private void tick(Player p) {
        UUID id = p.getUniqueId();
        ItemStack main = p.getInventory().getItemInMainHand();
        boolean spear = isSpear(main);

        if (spear) {
            // limpa alterações da versão anterior do plugin (carga mínima 0 e +100 de velocidade no item)
            if (cleanup(main)) p.getInventory().setItemInMainHand(main);

            if (holding.add(id)) {
                arm(p);
            }
        } else {
            holding.remove(id);
            armed.remove(id);
        }

        if (spear && armed.contains(id)) {
            boost(p);
        } else {
            unboost(p);
        }
    }

    private void arm(Player p) {
        armed.add(p.getUniqueId());
        ItemStack main = p.getInventory().getItemInMainHand();
        if (isSpear(main) && p.hasCooldown(main)) p.setCooldown(main, 0);
    }

    private static void boost(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return;
        for (AttributeModifier m : a.getModifiers()) {
            if (FAST_KEY.equals(m.getKey())) return;
        }
        a.addModifier(new AttributeModifier(FAST_KEY, 100.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
    }

    private static void unboost(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return;
        for (AttributeModifier m : new ArrayList<>(a.getModifiers())) {
            if (FAST_KEY.equals(m.getKey())) a.removeModifier(m);
        }
    }

    /** Desfaz o que a versão anterior gravava no item. Devolve true se mudou algo. */
    private static boolean cleanup(ItemStack item) {
        boolean changed = false;

        Float min = item.getData(DataComponentTypes.MINIMUM_ATTACK_CHARGE);
        if (min != null && min <= 0f) {
            item.setData(DataComponentTypes.MINIMUM_ATTACK_CHARGE, 1.0f);
            changed = true;
        }

        ItemAttributeModifiers attrs = item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (attrs != null) {
            boolean has = false;
            for (ItemAttributeModifiers.Entry en : attrs.modifiers()) {
                if (FAST_KEY.equals(en.modifier().getKey())) {
                    has = true;
                    break;
                }
            }
            if (has) {
                ItemAttributeModifiers.Builder b = ItemAttributeModifiers.itemAttributes();
                for (ItemAttributeModifiers.Entry en : attrs.modifiers()) {
                    if (FAST_KEY.equals(en.modifier().getKey())) continue;
                    b.addModifier(en.attribute(), en.modifier(), en.getGroup(), en.display());
                }
                item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, b.build());
                changed = true;
            }
        }
        return changed;
    }

    /** Trocar de uma lança direto para outra lança também conta como "pegar". */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        ItemStack next = p.getInventory().getItem(e.getNewSlot());
        if (isSpear(next)) {
            armed.add(p.getUniqueId());
            if (p.hasCooldown(next)) p.setCooldown(next, 0);
        }
    }

    /** Primeiro golpe com a lança: tira o impulso no tick seguinte (depois do ataque ser processado). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!armed.contains(id)) return;
        getServer().getScheduler().runTask(this, () -> {
            armed.remove(id);
            unboost(p);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        armed.remove(id);
        holding.remove(id);
        unboost(e.getPlayer());
    }
}
