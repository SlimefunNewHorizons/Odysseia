package org.metamechanists.odysseia.integrations;

import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.Subscribe;
import github.scarsz.discordsrv.api.events.DiscordGuildMessagePostProcessEvent;
import github.scarsz.discordsrv.api.events.GameChatMessagePreProcessEvent;
import github.scarsz.discordsrv.dependencies.kyori.adventure.text.Component;
import github.scarsz.discordsrv.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.metamechanists.odysseia.listeners.ModalityChatIsolationListener;

import java.util.ArrayList;
import java.util.List;

/**
 * Gives every modality its own Discord channel.
 *
 * <p>A channel is active once its modality id is listed under {@code Channels} in the DiscordSRV
 * config, for example {@code "skyblock": "<channel id>"}. Modalities that are not listed keep
 * using the {@code global} channel, and so do messages sent with the global prefix.
 */
public final class ModalityDiscordChannelService {

    private final JavaPlugin plugin;
    private final ModalityChatIsolationListener chat;
    private boolean subscribed;

    public ModalityDiscordChannelService(JavaPlugin plugin, ModalityChatIsolationListener chat) {
        this.plugin = plugin;
        this.chat = chat;
    }

    public void register() {
        if (subscribed) return;
        DiscordSRV.api.subscribe(this);
        subscribed = true;
        plugin.getLogger().info("[Modalidades] Discord channels per modality registered with DiscordSRV.");
    }

    public void unregister() {
        if (!subscribed) return;
        DiscordSRV.api.unsubscribe(this);
        subscribed = false;
    }

    /** Minecraft to Discord. */
    @Subscribe
    public void onGameChat(GameChatMessagePreProcessEvent event) {
        // Leave channels chosen by other plugins alone
        if (event.getChannel() != null && !ModalityChatIsolationListener.GLOBAL_CHANNEL.equalsIgnoreCase(event.getChannel())) return;

        String route = chat.discordRoute(event.getTriggeringBukkitEvent(), event.getPlayer());
        if (DiscordSRV.getPlugin().getChannels().containsKey(route)) {
            event.setChannel(route);
        }
    }

    /** Discord to Minecraft. DiscordSRV itself only delivers its global channel. */
    @Subscribe
    public void onDiscordChat(DiscordGuildMessagePostProcessEvent event) {
        if (event.isCancelled() || !chat.isEnabled()) return;

        String modality = DiscordSRV.getPlugin().getDestinationGameChannelNameForTextChannel(event.getChannel());
        if (modality == null || ModalityChatIsolationListener.GLOBAL_CHANNEL.equalsIgnoreCase(modality)) return;

        event.setCancelled(true);
        List<Player> members = new ArrayList<>();
        List<Player> observers = new ArrayList<>();
        sortRecipients(modality, Bukkit.getOnlinePlayers(), members, observers);

        Component message = event.getMinecraftMessage();
        MessageUtil.sendMessage(members, message);
        String tag = ChatColor.translateAlternateColorCodes('&', ModalityChatIsolationListener.coloredModalityTag(modality) + "&r ");
        MessageUtil.sendMessage(observers, Component.text().append(MessageUtil.toComponent(tag)).append(message).build());
        plugin.getLogger().info("[Discord > " + modality + "] " + event.getAuthor().getName() + ": " + event.getMessage().getContentDisplay());
    }

    void sortRecipients(String modality, Iterable<? extends Player> online, List<Player> members, List<Player> observers) {
        for (Player player : online) {
            String current = chat.resolveModalityId(player);
            if (modality.equalsIgnoreCase(current)) {
                members.add(player);
            } else if (chat.seesOtherModalities(player, current)) {
                observers.add(player);
            }
        }
    }
}
