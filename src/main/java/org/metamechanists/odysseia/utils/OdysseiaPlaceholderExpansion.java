package org.metamechanists.odysseia.utils;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.metamechanists.odysseia.Odysseia;
import org.metamechanists.odysseia.kits.KitClaimService;

/**
 * Provides PlaceholderAPI integration for Odysseia.
 * Exposes %odysseia_owner_prefix% and specific placeholders.
 */
public final class OdysseiaPlaceholderExpansion extends PlaceholderExpansion {

    private final Odysseia plugin;

    public OdysseiaPlaceholderExpansion(Odysseia plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "odysseia";
    }

    @Override
    public @NotNull String getAuthor() {
        return "JackStar";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }

    @Override
    public boolean persist() {
        return true; // Keep registered on PAPI reload
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player != null && params.toLowerCase().startsWith("kit_")) {
            String[] parts = params.split("_", 3);
            if (parts.length == 3) {
                String type = parts[1].toLowerCase();
                String kit = parts[2].toLowerCase();
                var section = plugin.getConfig().getConfigurationSection("kits." + kit);
                if (section == null) return "no";
                Player online = player.getPlayer();
                boolean owned = online != null && online.hasPermission(section.getString("permission", "drakes.kit." + kit));
                KitClaimService.ClaimState state = plugin.getKitClaimService().state(player.getUniqueId(), kit, section.getString("cooldown", "30d"));
                return switch (type) {
                    case "owned" -> owned ? "yes" : "no";
                    case "available" -> owned && state.available() ? "yes" : "no";
                    case "remaining" -> owned ? state.remainingText() : "";
                    default -> null;
                };
            }
        }
        // Modalidad en la que esta jugando, para mostrarla en el TAB.
        // El nombre lleva colores porque asi se define en config.yml; la variante _plain los
        // quita para quien necesite el texto suelto.
        // Same ids as the DiscordSRV channel names
        if (params.equalsIgnoreCase("modalidad_id")) {
            Player online = player == null ? null : player.getPlayer();
            return online == null || plugin.getModalityService() == null
                    ? ""
                    : plugin.getModalityService().resolve(online).id();
        }
        if (params.equalsIgnoreCase("modalidad_tag")) {
            Player online = player == null ? null : player.getPlayer();
            if (online == null || plugin.getModalityService() == null) {
                return "";
            }
            var modalidad = plugin.getModalityService().resolve(online);
            if (modalidad == null) {
                return "";
            }
            return shortModalityTag(modalidad.id());
        }
                if (params.equalsIgnoreCase("modalidad") || params.equalsIgnoreCase("modalidad_plain")) {
            Player online = player == null ? null : player.getPlayer();
            if (online == null || plugin.getModalityService() == null) {
                return "";
            }
            var modalidad = plugin.getModalityService().resolve(online);
            if (modalidad == null) {
                return "";
            }
            String nombre = org.bukkit.ChatColor.translateAlternateColorCodes('&', modalidad.displayName());
            return params.equalsIgnoreCase("modalidad_plain")
                    ? org.bukkit.ChatColor.stripColor(nombre)
                    : nombre;
        }
        if (params.equalsIgnoreCase("playtime_global")) {
            return player == null || plugin.getGlobalPlaytime() == null
                    ? "0s"
                    : plugin.getGlobalPlaytime().formatted(player.getUniqueId());
        }
        if (params.equalsIgnoreCase("owner_prefix_odiseo")) {
            return plugin.getCurrentOdiseoPrefix();
        }
        if (params.equalsIgnoreCase("owner_prefix_penelope")) {
            return plugin.getCurrentPenelopePrefix();
        }
        if (params.equalsIgnoreCase("owner_prefix")) {
            if (player != null && player.getName() != null) {
                String name = player.getName().toLowerCase();
                if (name.equals("odiseo")) {
                    return plugin.getCurrentOdiseoPrefix();
                } else if (name.equals("penelope")) {
                    return plugin.getCurrentPenelopePrefix();
                }
            }
            return "";
        }
        return null;
    }

    static String shortModalityTag(String modalityId) {
        if (modalityId == null || modalityId.isBlank()) return "";
        return switch (modalityId.toLowerCase(java.util.Locale.ROOT)) {
            case "survival" -> "[SV SF]";
            case "clasico" -> "[CLASICO]";
            case "skyblock" -> "[SKYBLOCK]";
            case "oneblock" -> "[ONEBLOCK]";
            case "onechunk" -> "[ONECHUNK]";
            case "towny" -> "[TOWNY]";
            case "lobby" -> "[LOBBY]";
            default -> "[" + modalityId.toUpperCase(java.util.Locale.ROOT) + "]";
        };
    }
}
