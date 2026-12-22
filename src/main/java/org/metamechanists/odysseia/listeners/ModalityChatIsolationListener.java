package org.metamechanists.odysseia.listeners;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.metamechanists.odysseia.modalities.Modality;
import org.metamechanists.odysseia.modalities.ModalityService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Isolates in-game chat recipients per modality using {@link ModalityService},
 * while preserving EssentialsXChat formatting, InteractiveChat, and DiscordSRV.
 *
 * <ul>
 *   <li>Players inside a modality see local chat of their own modality cleanly.</li>
 *   <li>Players in Lobby (when {@code lobby-ve-todo: true}) and staff with {@code drakes.chat.spy}
 *       receive cross-modality messages prefixed with the sender's colored modality tag (e.g. {@code [SV SF]}).</li>
 *   <li>Messages starting with {@code !} broadcast globally to all modalities prefixed with
 *       {@code [Global] [MODALITY]} so anyone can reply with {@code !<message>} or {@code /msg <player>}.</li>
 * </ul>
 */
public final class ModalityChatIsolationListener implements Listener {

    /** DiscordSRV's own name for its main channel. */
    public static final String GLOBAL_CHANNEL = "global";

    private final JavaPlugin plugin;
    private final ModalityService modalityService;
    private final Map<AsyncPlayerChatEvent, ChatRelay> pendingRelays =
            Collections.synchronizedMap(new IdentityHashMap<>());
    /** Discord route per chat event. Weak, because DiscordSRV reads it after the event has ended. */
    private final Map<Event, String> discordRoutes = Collections.synchronizedMap(new WeakHashMap<>());
    /** Route of a player's current message, handed over from the legacy chat event to Paper's one. */
    private final Map<UUID, String> currentRoutes = new ConcurrentHashMap<>();

    public ModalityChatIsolationListener(JavaPlugin plugin, ModalityService modalityService) {
        this.plugin = plugin;
        this.modalityService = modalityService;
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChatFilter(AsyncPlayerChatEvent event) {
        if (!isEnabled()) return;

        Player sender = event.getPlayer();
        String senderModality = resolveModalityId(sender);
        String message = event.getMessage();
        String globalPrefix = plugin.getConfig().getString("modalidades.chat-por-modalidad.prefijo-global", "!");

        if (globalPrefix != null && !globalPrefix.isEmpty() && message != null && message.startsWith(globalPrefix)) {
            String stripped = message.substring(globalPrefix.length()).trim();
            if (!stripped.isEmpty()) {
                event.setMessage(stripped);
                setDiscordRoute(event, GLOBAL_CHANNEL);
                pendingRelays.put(event, new ChatRelay(true, senderModality, List.of()));
                return;
            }
        }

        setDiscordRoute(event, senderModality);

        List<Player> taggedRecipients = new ArrayList<>();
        Iterator<Player> it = event.getRecipients().iterator();
        while (it.hasNext()) {
            Player recipient = it.next();
            if (recipient == null) continue;
            if (recipient.getUniqueId().equals(sender.getUniqueId())) continue;
            String recipientModality = resolveModalityId(recipient);
            if (senderModality.equalsIgnoreCase(recipientModality)) {
                continue; // Same modality: keep in standard event recipients
            }
            it.remove();
            if (seesOtherModalities(recipient, recipientModality)) {
                taggedRecipients.add(recipient);
            }
        }

        if (!taggedRecipients.isEmpty()) {
            pendingRelays.put(event, new ChatRelay(false, senderModality, taggedRecipients));
        }
    }

    /**
     * Paper calls the legacy event first and then this one for the same message. DiscordSRV
     * listens to either of them, depending on its {@code UseModernPaperChatEvent} option.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onModernChat(AsyncChatEvent event) {
        String route = currentRoutes.remove(event.getPlayer().getUniqueId());
        if (route != null) discordRoutes.put(event, route);
    }

    @SuppressWarnings("deprecation")
    private void setDiscordRoute(AsyncPlayerChatEvent event, String route) {
        discordRoutes.put(event, route);
        currentRoutes.put(event.getPlayer().getUniqueId(), route);
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChatFormatGlobal(AsyncPlayerChatEvent event) {
        ChatRelay relay = pendingRelays.get(event);
        if (relay == null || !relay.global()) return;
        String prefix = ChatColor.translateAlternateColorCodes('&',
                "&8[&bGlobal&8] " + coloredModalityTag(relay.senderModality()) + "&r ");
        event.setFormat(prefix + event.getFormat());
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatRelayTagged(AsyncPlayerChatEvent event) {
        ChatRelay relay = pendingRelays.remove(event);
        if (relay == null || relay.global() || relay.taggedRecipients().isEmpty()) return;

        String formatted;
        try {
            formatted = String.format(event.getFormat(), event.getPlayer().getDisplayName(), event.getMessage());
        } catch (RuntimeException ignored) {
            formatted = event.getPlayer().getName() + ": " + event.getMessage();
        }
        String line = ChatColor.translateAlternateColorCodes('&',
                coloredModalityTag(relay.senderModality()) + "&r ") + formatted;
        for (Player recipient : relay.taggedRecipients()) {
            if (recipient != null && recipient.isOnline()) {
                recipient.sendMessage(line);
            }
        }
    }

    /**
     * @return the DiscordSRV game channel for a chat event: a modality id, or {@code global} for {@code !} messages
     */
    public String discordRoute(Event event, Player sender) {
        if (!isEnabled()) return GLOBAL_CHANNEL;
        String route = event == null ? null : discordRoutes.get(event);
        return route != null ? route : resolveModalityId(sender);
    }

    /** Lobby players (when {@code lobby-ve-todo} is on) and staff with the spy permission. */
    public boolean seesOtherModalities(Player player, String modalityId) {
        if ("lobby".equalsIgnoreCase(modalityId)
                && plugin.getConfig().getBoolean("modalidades.chat-por-modalidad.lobby-ve-todo", true)) {
            return true;
        }
        String spyPerm = plugin.getConfig().getString("modalidades.chat-por-modalidad.permiso-espia", "drakes.chat.spy");
        return spyPerm != null && !spyPerm.isEmpty() && player.hasPermission(spyPerm);
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("modalidades.chat-por-modalidad.enabled", true);
    }

    public String resolveModalityId(Player player) {
        Modality mod = modalityService.resolve(player);
        return mod != null ? mod.id() : ModalityService.FALLBACK_ID;
    }

    public static String coloredModalityTag(String modalityId) {
        if (modalityId == null || modalityId.isBlank()) return "&8[&7MC&8]";
        return switch (modalityId.toLowerCase(Locale.ROOT)) {
            case "survival" -> "&8[&aSV SF&8]";
            case "clasico" -> "&8[&2CLASICO&8]";
            case "skyblock" -> "&8[&bSKYBLOCK&8]";
            case "oneblock" -> "&8[&dONEBLOCK&8]";
            case "onechunk" -> "&8[&6ONECHUNK&8]";
            case "towny" -> "&8[&eTOWNY&8]";
            case "lobby" -> "&8[&bLOBBY&8]";
            default -> "&8[&f" + modalityId.toUpperCase(Locale.ROOT) + "&8]";
        };
    }

    private record ChatRelay(boolean global, String senderModality, List<Player> taggedRecipients) {}
}
