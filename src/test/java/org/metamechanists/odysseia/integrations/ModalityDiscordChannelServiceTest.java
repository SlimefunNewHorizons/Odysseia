package org.metamechanists.odysseia.integrations;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.listeners.ModalityChatIsolationListener;
import org.metamechanists.odysseia.modalities.ModalityService;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModalityDiscordChannelServiceTest {

    private JavaPlugin plugin;
    private YamlConfiguration config;
    private ModalityChatIsolationListener chat;

    @BeforeEach
    void setUp() throws Exception {
        config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        plugin = mock(JavaPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("modality-discord-test"));
        chat = new ModalityChatIsolationListener(plugin, new ModalityService(plugin));
    }

    private static Player player(String worldName, boolean spy) {
        World world = mock(World.class);
        when(world.getName()).thenReturn(worldName);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(player.hasPermission("drakes.chat.spy")).thenReturn(spy);
        return player;
    }

    private String route(Player sender, String message) {
        AsyncPlayerChatEvent event = new AsyncPlayerChatEvent(true, sender, message, new HashSet<>(Set.of(sender)));
        chat.onChatFilter(event);
        chat.onChatRelayTagged(event);
        return chat.discordRoute(event, sender);
    }

    @Test
    void everyModalityHasItsOwnRoute() {
        assertEquals("survival", route(player("world_nether", false), "hi"));
        assertEquals("clasico", route(player("clasico", false), "hi"));
        assertEquals("skyblock", route(player("bskyblock_world", false), "hi"));
        assertEquals("oneblock", route(player("oneblock_world", false), "hi"));
        assertEquals("onechunk", route(player("onechunk_world_the_end", false), "hi"));
        assertEquals("towny", route(player("towny_world", false), "hi"));
        assertEquals("lobby", route(player("spawnwarps", false), "hi"));
    }

    @Test
    void globalPrefixAndDisabledIsolationUseTheGlobalChannel() {
        assertEquals("global", route(player("clasico", false), "!hi all"));
        config.set("modalidades.chat-por-modalidad.enabled", false);
        assertEquals("global", route(player("clasico", false), "hi"));
    }

    @Test
    void globalPrefixReachesPapersChatEvent() {
        Player sender = player("clasico", false);
        chat.onChatFilter(new AsyncPlayerChatEvent(true, sender, "!hi all", new HashSet<>(Set.of(sender))));
        AsyncChatEvent modern = mock(AsyncChatEvent.class);
        when(modern.getPlayer()).thenReturn(sender);
        chat.onModernChat(modern);
        assertEquals("global", chat.discordRoute(modern, sender));

        AsyncChatEvent next = mock(AsyncChatEvent.class);
        when(next.getPlayer()).thenReturn(sender);
        chat.onModernChat(next);
        assertEquals("clasico", chat.discordRoute(next, sender));
    }

    @Test
    void discordMessagesOnlyReachTheirModalityLobbyAndStaff() {
        Player skyblock = player("bskyblock_world", false);
        Player survival = player("world", false);
        Player lobby = player("spawnwarps", false);
        Player staff = player("world", true);
        List<Player> members = new ArrayList<>();
        List<Player> observers = new ArrayList<>();
        new ModalityDiscordChannelService(plugin, chat)
                .sortRecipients("skyblock", List.of(skyblock, survival, lobby, staff), members, observers);
        assertEquals(List.of(skyblock), members);
        assertEquals(List.of(lobby, staff), observers);
    }
}
