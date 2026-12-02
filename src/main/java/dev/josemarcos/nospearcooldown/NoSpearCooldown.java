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
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ao pegar uma lança, a recarga de ataque enche quase na hora (impulso temporário de velocidade de
 * ataque no jogador). Quando a recarga cai (= você bateu), o impulso some e a recarga volta ao normal,
 * então bater várias vezes seguidas continua tendo espera.
 *
 * Observação: o golpe da lança que não acerta nada não gera nenhum evento no Bukkit, por isso o golpe
 * é detectado pela queda da recarga de ataque do jogador, e não por evento.
 */
public final class NoSpearCooldown extends JavaPlugin implements Listener {

    private static final NamespacedKey FAST_KEY = NamespacedKey.fromString("nospearcooldown:fast_attack");

    /** Bônus de velocidade de ataque do impulso (a recarga enche em poucos ticks). */
    private static final double BOOST = 5.0;

    /**
     * Jogadores com impulso ativo. Valor false = ainda esperando a recarga encher;
     * true = recarga cheia, a próxima queda dela significa que o jogador bateu.
     */
    private final Map<UUID, Boolean> armed = new HashMap<>();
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
            // limpa alterações de versões anteriores do plugin (carga mínima 0 e velocidade extra no item)
            if (cleanup(main)) p.getInventory().setItemInMainHand(main);

            if (holding.add(id)) {
                arm(p);
            }
        } else {
            holding.remove(id);
            armed.remove(id);
        }

        Boolean ready = armed.get(id);
        if (spear && ready != null) {
            boost(p);
            float strength = p.getCooledAttackStrength(0f);
            if (!ready) {
                if (strength >= 1f) armed.put(id, true);
            } else if (strength < 1f) {
                // a recarga caiu: o jogador bateu. Tira o impulso, a espera normal começa agora.
                armed.remove(id);
                unboost(p);
            }
        } else {
            unboost(p);
        }
    }

    private void arm(Player p) {
        armed.put(p.getUniqueId(), false);
        ItemStack main = p.getInventory().getItemInMainHand();
        if (isSpear(main) && p.hasCooldown(main)) p.setCooldown(main, 0);
    }

    private static void boost(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return;
        for (AttributeModifier m : a.getModifiers()) {
            if (FAST_KEY.equals(m.getKey())) return;
        }
        a.addModifier(new AttributeModifier(FAST_KEY, BOOST, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
    }

    private static void unboost(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return;
        for (AttributeModifier m : new ArrayList<>(a.getModifiers())) {
            if (FAST_KEY.equals(m.getKey())) a.removeModifier(m);
        }
    }

    /** Desfaz o que versões anteriores gravavam no item. Devolve true se mudou algo. */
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
            armed.put(p.getUniqueId(), false);
            if (p.hasCooldown(next)) p.setCooldown(next, 0);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        armed.remove(id);
        holding.remove(id);
        unboost(e.getPlayer());
    }
}
