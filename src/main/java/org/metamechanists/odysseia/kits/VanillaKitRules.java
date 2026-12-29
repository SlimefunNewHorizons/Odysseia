package org.metamechanists.odysseia.kits;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.metamechanists.odysseia.Odysseia;
import org.metamechanists.odysseia.modalities.ModalityService;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How a kit changes when it is claimed in a vanilla mode, read from {@code vanilla-kits.<mode>}.
 * The kit keeps its theme, but loses what vanilla cannot give.
 */
public final class VanillaKitRules {
    private static final List<String> FIRST = List.of("protection", "sharpness", "fortune");

    private final String mode;
    private final ConfigurationSection rules;
    private final Map<Material, Integer> given = new HashMap<>();

    private VanillaKitRules(String mode, ConfigurationSection rules) {
        this.mode = mode;
        this.rules = rules;
    }

    /** Rules of the mode the player is in, or null where kits are delivered as they are. */
    public static VanillaKitRules forPlayer(Odysseia plugin, Player player) {
        if (player == null) return null;
        ModalityService modalities = plugin.getModalityService();
        String mode = ModalityService.isClasico(modalities, player.getWorld()) ? "clasico"
                : modalities == null ? "" : modalities.resolve(player).id();
        ConfigurationSection rules = plugin.getConfig().getConfigurationSection("vanilla-kits." + mode);
        return rules == null && !mode.equals("clasico") ? null : new VanillaKitRules(mode, rules);
    }

    public String mode() {
        return mode;
    }

    public String displayName() {
        return rules == null ? "Classic" : rules.getString("name", mode);
    }

    public boolean protection() {
        return rules == null || rules.getBoolean("protection", true);
    }

    public Material material(String kit, Material material) {
        if (rules == null || !material.name().startsWith("NETHERITE_")) return material;
        if (rules.getStringList("netherite-kits").contains(kit)) return material;
        Material diamond = Material.matchMaterial(material.name().replace("NETHERITE_", "DIAMOND_"));
        return diamond == null ? material : diamond;
    }

    /** Amount left under the cap of this mode, counting every entry of the kit. */
    public int amount(Material material, int wanted) {
        String path = "max-amounts." + material.name();
        if (rules == null || !rules.contains(path)) return wanted;
        int amount = Math.min(wanted, Math.max(0, rules.getInt(path) - given.getOrDefault(material, 0)));
        given.merge(material, amount, Integer::sum);
        return amount;
    }

    /** Adds only what an anvil could: vanilla enchantments that fit the item and each other. */
    public void enchant(ItemStack item, ItemMeta meta, Map<?, ?> enchantments) {
        int cap = rules == null ? 255 : rules.getInt("max-enchant-level", 255);
        enchantments.entrySet().stream()
                .sorted(java.util.Comparator.comparing(e -> !FIRST.contains(String.valueOf(e.getKey()).toLowerCase(Locale.ROOT))))
                .forEach(entry -> {
                    Enchantment enchantment = CustomContentResolver.enchantment(String.valueOf(entry.getKey()));
                    if (!CustomContentResolver.isVanillaEnchantment(enchantment) || !enchantment.canEnchantItem(item)
                            || meta.getEnchants().keySet().stream().anyMatch(enchantment::conflictsWith)) return;
                    int level = CustomContentResolver.clampVanillaLevel(enchantment, Integer.parseInt(String.valueOf(entry.getValue())));
                    meta.addEnchant(enchantment, Math.min(cap, level), true);
                });
    }
}
