package org.metamechanists.odysseia.listeners;

import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.modalities.ModalityService;
import org.mockito.ArgumentCaptor;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModalityChatIsolationListenerTest {

    private static Player mockPlayer(String name, String worldName, boolean spy) {
        World world = mock(World.class);
        when(world.getName()).thenReturn(worldName);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getName()).thenReturn(name);
        when(player.getDisplayName()).thenReturn(name);
        when(player.getWorld()).thenReturn(world);
        when(player.isOnline()).thenReturn(true);
        when(player.hasPermission("drakes.chat.spy")).thenReturn(spy);
        return player;
    }

    @SuppressWarnings("deprecation")
    @Test
    void filtersByModalityRelaysTaggedToLobbyAndFormatsGlobal() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));

        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("modality-chat-test"));
        ModalityService service = new ModalityService(plugin);
        ModalityChatIsolationListener listener = new ModalityChatIsolationListener(plugin, service);

        Player surv1 = mockPlayer("Alex", "world", false);
        Player survNether = mockPlayer("Bob", "world_nether", false);
        Player clasico = mockPlayer("Cara", "clasico", false);
        Player oneblock = mockPlayer("Dan", "oneblock_world", false);
        Player lobbyGuest = mockPlayer("Eve", "spawnwarps", false);
        Player staffSpy = mockPlayer("Mod", "clasico", true);

        // 1. Local Survival message: only Survival stays in base recipients; Lobby + Spy receive tagged relay with [SV SF]
        Set<Player> recipients = new HashSet<>(Set.of(surv1, survNether, clasico, oneblock, lobbyGuest, staffSpy));
        AsyncPlayerChatEvent localEvent = new AsyncPlayerChatEvent(true, surv1, "hola survival", recipients);
        listener.onChatFilter(localEvent);
        listener.onChatFormatGlobal(localEvent);
        listener.onChatRelayTagged(localEvent);

        assertTrue(localEvent.getRecipients().contains(surv1));
        assertTrue(localEvent.getRecipients().contains(survNether));
        assertFalse(localEvent.getRecipients().contains(clasico));
        assertFalse(localEvent.getRecipients().contains(oneblock));
        assertFalse(localEvent.getRecipients().contains(lobbyGuest));

        ArgumentCaptor<String> lobbyCap = ArgumentCaptor.forClass(String.class);
        verify(lobbyGuest).sendMessage(lobbyCap.capture());
        assertTrue(lobbyCap.getValue().contains("SV SF"), "Lobby should see [SV SF] tag");
        assertTrue(lobbyCap.getValue().contains("hola survival"));

        ArgumentCaptor<String> spyCap = ArgumentCaptor.forClass(String.class);
        verify(staffSpy).sendMessage(spyCap.capture());
        assertTrue(spyCap.getValue().contains("SV SF"), "Staff spy should see [SV SF] tag");

        // 2. Global message from OneBlock with '!': reaches all modalities with [Global] [ONEBLOCK] format
        Set<Player> allRecipients = new HashSet<>(Set.of(surv1, survNether, clasico, oneblock, lobbyGuest, staffSpy));
        AsyncPlayerChatEvent globalEvent = new AsyncPlayerChatEvent(true, oneblock, "!alguien vende hierro?", allRecipients);
        listener.onChatFilter(globalEvent);
        listener.onChatFormatGlobal(globalEvent);
        listener.onChatRelayTagged(globalEvent);

        assertEquals(6, globalEvent.getRecipients().size());
        assertEquals("alguien vende hierro?", globalEvent.getMessage());
        assertTrue(globalEvent.getFormat().contains("Global"), "Global format should include Global tag");
        assertTrue(globalEvent.getFormat().contains("ONEBLOCK"), "Global format should include ONEBLOCK tag");
    }
}
