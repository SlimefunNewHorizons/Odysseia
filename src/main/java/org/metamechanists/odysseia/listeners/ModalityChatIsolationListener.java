package org.metamechanists.odysseia.listeners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.metamechanists.odysseia.modalities.Modality;
import org.metamechanists.odysseia.modalities.ModalityService;

import java.util.Iterator;

/**
 * Isolates in-game chat recipients per modality using {@link ModalityService},
 * while preserving EssentialsXChat formatting, InteractiveChat, and DiscordSRV.
 *
 * Players can still broadcast globally by prefixing their message with the configured
 * global prefix (default {@code !}, e.g. {@code !hello all}). Staff with the spy
 * permission see messages from all modalities.
 */
public final class ModalityChatIsolationListener implements Listener {

    private final JavaPlugin plugin;
    private final ModalityService modalityService;

    public ModalityChatIsolationListener(JavaPlugin plugin, ModalityService modalityService) {
        this.plugin = plugin;
        this.modalityService = modalityService;
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        if (!isEnabled()) return;

        Player sender = event.getPlayer();
        String message = event.getMessage();
        String globalPrefix = plugin.getConfig().getString("modalidades.chat-por-modalidad.prefijo-global", "!");
        if (globalPrefix != null && !globalPrefix.isEmpty() && message != null && message.startsWith(globalPrefix)) {
            String stripped = message.substring(globalPrefix.length()).trim();
            if (!stripped.isEmpty()) {
                event.setMessage(stripped);
                return;
            }
        }

        String senderModality = resolveModalityId(sender);
        String spyPerm = plugin.getConfig().getString("modalidades.chat-por-modalidad.permiso-espia", "drakes.chat.spy");
        boolean lobbySeesAll = plugin.getConfig().getBoolean("modalidades.chat-por-modalidad.lobby-ve-todo", true);

        Iterator<Player> it = event.getRecipients().iterator();
        while (it.hasNext()) {
            Player recipient = it.next();
            if (recipient == null) continue;
            if (recipient.getUniqueId().equals(sender.getUniqueId())) continue;
            if (spyPerm != null && !spyPerm.isEmpty() && recipient.hasPermission(spyPerm)) continue;
            String recipientModality = resolveModalityId(recipient);
            if (lobbySeesAll && "lobby".equalsIgnoreCase(recipientModality)) continue;
            if (!senderModality.equalsIgnoreCase(recipientModality)) {
                it.remove();
            }
        }
    }

    boolean isEnabled() {
        return plugin.getConfig().getBoolean("modalidades.chat-por-modalidad.enabled", true);
    }

    String resolveModalityId(Player player) {
        Modality mod = modalityService.resolve(player);
        return mod != null ? mod.id() : ModalityService.FALLBACK_ID;
    }
}
