package org.metamechanists.odysseia.listeners;

import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.modalities.ModalityService;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModalityChatIsolationListenerTest {

    private static Player mockPlayer(String worldName, boolean spy) {
        World world = mock(World.class);
        when(world.getName()).thenReturn(worldName);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world);
        when(player.hasPermission("drakes.chat.spy")).thenReturn(spy);
        return player;
    }

    @SuppressWarnings("deprecation")
    @Test
    void filtersRecipientsByModalityAndAllowsSpyAndGlobalPrefix() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));

        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getLogger("modality-chat-test"));
        ModalityService service = new ModalityService(plugin);
        ModalityChatIsolationListener listener = new ModalityChatIsolationListener(plugin, service);

        Player surv1 = mockPlayer("world", false);
        Player survNether = mockPlayer("world_nether", false);
        Player clasico = mockPlayer("clasico", false);
        Player towny = mockPlayer("towny_world", false);
        Player lobbyGuest = mockPlayer("spawnwarps", false);
        Player staffSpy = mockPlayer("clasico", true);

        // Normal message in Survival reaches Survival + Survival Nether + Staff Spy only
        Set<Player> recipients = new HashSet<>(Set.of(surv1, survNether, clasico, towny, lobbyGuest, staffSpy));
        AsyncPlayerChatEvent localEvent = new AsyncPlayerChatEvent(true, surv1, "hola survival", recipients);
        listener.onChat(localEvent);
        assertTrue(localEvent.getRecipients().contains(surv1));
        assertTrue(localEvent.getRecipients().contains(survNether));
        assertTrue(localEvent.getRecipients().contains(lobbyGuest));
        assertTrue(localEvent.getRecipients().contains(staffSpy));
        assertFalse(localEvent.getRecipients().contains(clasico));
        assertFalse(localEvent.getRecipients().contains(towny));

        // Global prefix '!' reaches all modalities and strips '!'
        Set<Player> allRecipients = new HashSet<>(Set.of(surv1, survNether, clasico, towny, lobbyGuest, staffSpy));
        AsyncPlayerChatEvent globalEvent = new AsyncPlayerChatEvent(true, towny, "!alguien vende hierro?", allRecipients);
        listener.onChat(globalEvent);
        assertEquals(6, globalEvent.getRecipients().size());
        assertEquals("alguien vende hierro?", globalEvent.getMessage());
    }
}
