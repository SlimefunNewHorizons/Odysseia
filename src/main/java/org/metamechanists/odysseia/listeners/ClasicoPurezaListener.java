package org.metamechanists.odysseia.listeners;

import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.world.AsyncStructureSpawnEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps Vanilla (Clasico) and Vanilla+ (Towny) worlds pure from global Survival datapacks
 * (Stellarity, Incendium, Yggdrasil, SVM Powers, Enchants Plus, From the Fog, AwesomeDungeonEnd).
 *
 * CustomCrafting and Towny Vanilla+ mechanics are intentionally NOT blocked by these namespaces.
 * All lists and target modalities/worlds are configurable under {@code clasico-pureza} in config.yml.
 */
public final class ClasicoPurezaListener implements Listener {

    private static final List<String> MODALIDADES_DEFECTO = List.of("clasico", "towny");
    private static final List<String> MUNDOS_EXTRA_DEFECTO = List.of("towny_dev");
    private static final List<String> ESTRUCTURAS = List.of(
            "yggdrasil", "stellarity", "incendium", "svm_ep", "lunareclipse.watching", "watching", "awesomedungeonend");
    private static final List<String> RECETAS = List.of(
            "stellarity", "incendium", "svm_ep", "enchantsplus", "lunareclipse.watching", "watching", "kohara");
    private static final List<String> ENCANTAMIENTOS = List.of(
            "enchantsplus", "stellarity", "incendium", "svm_ep");
    private static final List<String> ETIQUETAS = List.of(
            "stellarity.", "kohara.", "watching.", "svm_ep.", "enchantsplus.");

    private final JavaPlugin plugin;
    private final Set<String> estructuras = new HashSet<>();
    private final Set<String> recetas = new HashSet<>();
    private final Set<String> encantamientos = new HashSet<>();
    private final List<String> etiquetas;

    public ClasicoPurezaListener(JavaPlugin plugin) {
        this.plugin = plugin;
        estructuras.addAll(lista("estructuras", ESTRUCTURAS));
        recetas.addAll(lista("recetas", RECETAS));
        encantamientos.addAll(lista("encantamientos", ENCANTAMIENTOS));
        etiquetas = lista("etiquetas-entidad", ETIQUETAS);
        if (activo()) {
            Bukkit.getScheduler().runTaskTimer(plugin, this::limpiarEntidades, 100L, 40L);
        }
    }

    private List<String> lista(String clave, List<String> porDefecto) {
        List<String> configurada = plugin.getConfig().getStringList("clasico-pureza." + clave);
        return configurada.isEmpty() ? porDefecto : configurada;
    }

    private boolean activo() {
        return plugin.getConfig().getBoolean("clasico-pureza.enabled", true);
    }

    boolean isProtectedWorld(World world) {
        if (!activo() || world == null) return false;
        String worldName = world.getName();
        List<String> extra = lista("mundos-extra", MUNDOS_EXTRA_DEFECTO);
        if (extra.contains(worldName)) return true;
        for (String mod : lista("modalidades", MODALIDADES_DEFECTO)) {
            if (plugin.getConfig().getStringList("modalidades.modos." + mod + ".mundos").contains(worldName)) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEstructura(AsyncStructureSpawnEvent event) {
        if (!isProtectedWorld(event.getWorld())) return;
        if (estructuras.contains(event.getStructure().getKey().getNamespace())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (!(recipe instanceof Keyed keyed) || !isProtectedWorld(event.getView().getPlayer().getWorld())) return;
        if (recetas.contains(keyed.getKey().getNamespace())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEncantar(EnchantItemEvent event) {
        if (!isProtectedWorld(event.getEnchanter().getWorld())) return;
        event.getEnchantsToAdd().keySet().removeIf(this::prohibido);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onYunque(PrepareAnvilEvent event) {
        ItemStack result = event.getResult();
        if (result == null || !isProtectedWorld(event.getView().getPlayer().getWorld())) return;
        if (hasForbiddenEnchant(result)) {
            event.setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        if (!isProtectedWorld(event.getWorld())) return;
        for (ItemStack item : event.getLoot()) {
            stripForbiddenEnchants(item);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVillagerTrade(VillagerAcquireTradeEvent event) {
        if (!isProtectedWorld(event.getEntity().getWorld())) return;
        MerchantRecipe recipe = event.getRecipe();
        if (recipe != null && hasForbiddenEnchant(recipe.getResult())) {
            event.setCancelled(true);
        }
    }

    boolean hasForbiddenEnchant(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (item.getEnchantments().keySet().stream().anyMatch(this::prohibido)) {
            return true;
        }
        if (item.hasItemMeta() && item.getItemMeta() instanceof EnchantmentStorageMeta storage) {
            return storage.getStoredEnchants().keySet().stream().anyMatch(this::prohibido);
        }
        return false;
    }

    void stripForbiddenEnchants(ItemStack item) {
        if (item == null || item.getType().isAir()) return;
        for (Enchantment enchant : List.copyOf(item.getEnchantments().keySet())) {
            if (prohibido(enchant)) {
                item.removeEnchantment(enchant);
            }
        }
        if (item.hasItemMeta() && item.getItemMeta() instanceof EnchantmentStorageMeta storage) {
            boolean changed = false;
            for (Enchantment enchant : List.copyOf(storage.getStoredEnchants().keySet())) {
                if (prohibido(enchant)) {
                    storage.removeStoredEnchant(enchant);
                    changed = true;
                }
            }
            if (changed) {
                item.setItemMeta(storage);
            }
        }
    }

    private boolean prohibido(Enchantment enchantment) {
        return enchantment != null && encantamientos.contains(enchantment.getKey().getNamespace());
    }

    boolean shouldRemoveEntity(Entity entity) {
        if (entity == null) return false;
        // Never touch players, dropped items, frames, armor stands, vehicles, villagers, pets, or XP orbs.
        if (entity instanceof Player
                || entity instanceof Item
                || entity instanceof org.bukkit.entity.Hanging
                || entity instanceof org.bukkit.entity.ArmorStand
                || entity instanceof org.bukkit.entity.Vehicle
                || entity instanceof org.bukkit.entity.AbstractVillager
                || entity instanceof org.bukkit.entity.Tameable
                || entity instanceof org.bukkit.entity.ExperienceOrb) {
            return false;
        }
        for (String tag : entity.getScoreboardTags()) {
            if (etiquetas.stream().anyMatch(tag::startsWith)) {
                return true;
            }
        }
        return false;
    }

    private void limpiarEntidades() {
        if (!plugin.getConfig().getBoolean("clasico-pureza.limpiar-entidades", true)) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!isProtectedWorld(player.getWorld())) continue;
            for (Entity entity : player.getNearbyEntities(64, 64, 64)) {
                if (shouldRemoveEntity(entity)) {
                    plugin.getLogger().info("[ClasicoPureza] removing " + entity.getType()
                            + " tags=" + entity.getScoreboardTags()
                            + " at " + entity.getWorld().getName() + " " + entity.getLocation().getBlockX()
                            + "," + entity.getLocation().getBlockY() + "," + entity.getLocation().getBlockZ());
                    entity.remove();
                }
            }
        }
    }
}
