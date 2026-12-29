package org.metamechanists.odysseia.events.rush;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;
import net.milkbowl.vault.economy.Economy;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.Odysseia;
import org.metamechanists.odysseia.modalities.Modality;
import org.metamechanists.odysseia.modalities.ModalityService;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RushEventModalityTest {

    @Test
    void pointsAndPrizeStayInTheEntryMode() {
        Modality classic = new Modality("clasico", "", "", "", "", List.of("clasico"));
        Modality skyblock = new Modality("skyblock", "", "", "", "", List.of("bskyblock_world"));
        ModalityService modes = mock(ModalityService.class);
        Odysseia plugin = mock(Odysseia.class);
        when(plugin.getModalityService()).thenReturn(modes);
        World world = mock(World.class);
        when(world.getName()).thenReturn("clasico");
        Player player = mock(Player.class);
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        when(player.getName()).thenReturn("Tester");
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(world);
        Economy economy = mock(Economy.class);
        @SuppressWarnings("unchecked")
        RegisteredServiceProvider<Economy> registration = mock(RegisteredServiceProvider.class);
        when(registration.getProvider()).thenReturn(economy);
        ServicesManager services = mock(ServicesManager.class);
        when(services.getRegistration(Economy.class)).thenReturn(registration);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.createBossBar(anyString(), any(), any())).thenReturn(mock(BossBar.class));
            bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of());
            bukkit.when(Bukkit::getServicesManager).thenReturn(services);
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            RushEvent rush = new RushEvent(plugin, RushEvent.RushType.FISHING, 1L, "");
            rush.start();
            when(modes.resolve(player)).thenReturn(skyblock);
            rush.addScore(player, 15);
            when(modes.resolve(player)).thenReturn(classic);
            rush.addScore(player, 500);
            assertEquals(15, rush.getScore(id));
            rush.tick();
        }
        verify(economy).depositPlayer(player, "bskyblock_world", 10000.0);
        verify(economy, never()).depositPlayer(any(Player.class), anyDouble());
    }
}
