package org.metamechanists.odysseia.listeners;

import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies ClasicoPurezaListener covers both Clasico (Vanilla) and Towny (Vanilla+)
 * without touching Survival Slimefun worlds.
 */
class ClasicoPurezaListenerTest {

    private static World mockWorld(String name) {
        World w = mock(World.class);
        when(w.getName()).thenReturn(name);
        return w;
    }

    @Test
    void protectsClasicoAndTownyButNotSurvival() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        // Disable scheduler registration during unit test by toggling enabled after? No: test world resolution directly
        JavaPlugin plugin = mock(JavaPlugin.class);
        config.set("clasico-pureza.enabled", false);
        when(plugin.getConfig()).thenReturn(config);
        ClasicoPurezaListener listener = new ClasicoPurezaListener(plugin);

        // When enabled=false, no world is protected
        assertFalse(listener.isProtectedWorld(mockWorld("clasico")));
        assertFalse(listener.isProtectedWorld(mockWorld("towny_world")));

        // When enabled=true, clasico + towny + towny_dev are protected, world is not
        config.set("clasico-pureza.enabled", true);
        assertTrue(listener.isProtectedWorld(mockWorld("clasico")));
        assertTrue(listener.isProtectedWorld(mockWorld("clasico_nether")));
        assertTrue(listener.isProtectedWorld(mockWorld("clasico_the_end")));
        assertTrue(listener.isProtectedWorld(mockWorld("towny_world")));
        assertTrue(listener.isProtectedWorld(mockWorld("towny_world_nether")));
        assertTrue(listener.isProtectedWorld(mockWorld("towny_world_the_end")));
        assertTrue(listener.isProtectedWorld(mockWorld("towny_dev")));
        assertFalse(listener.isProtectedWorld(mockWorld("world")));
        assertFalse(listener.isProtectedWorld(mockWorld("bskyblock_world")));
    }

    @Test
    void townyIsInIsolatedModalitiesInShippedConfig() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        assertTrue(config.getStringList("modalidades.guard.modalidades-aisladas").contains("towny"));
        assertTrue(config.getStringList("modalidades.guard.modalidades-aisladas").contains("clasico"));
    }

    @Test
    void neverRemovesDroppedItemsOrPlayerOwnedEntitiesEvenWithDatapackTags() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        config.set("clasico-pureza.enabled", false);
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getConfig()).thenReturn(config);
        ClasicoPurezaListener listener = new ClasicoPurezaListener(plugin);

        org.bukkit.entity.Item dropped = mock(org.bukkit.entity.Item.class);
        when(dropped.getScoreboardTags()).thenReturn(java.util.Set.of("stellarity.item", "kohara.dropped"));
        assertFalse(listener.shouldRemoveEntity(dropped), "Dropped vanilla items must NEVER be removed");

        org.bukkit.entity.Villager villager = mock(org.bukkit.entity.Villager.class);
        when(villager.getScoreboardTags()).thenReturn(java.util.Set.of("stellarity.npc"));
        assertFalse(listener.shouldRemoveEntity(villager), "Villagers must NEVER be removed");

        org.bukkit.entity.ArmorStand stand = mock(org.bukkit.entity.ArmorStand.class);
        when(stand.getScoreboardTags()).thenReturn(java.util.Set.of("watching.marker"));
        assertFalse(listener.shouldRemoveEntity(stand), "ArmorStands must NEVER be removed");

        org.bukkit.entity.Zombie datapackMob = mock(org.bukkit.entity.Zombie.class);
        when(datapackMob.getScoreboardTags()).thenReturn(java.util.Set.of("stellarity.custom_mob"));
        assertTrue(listener.shouldRemoveEntity(datapackMob), "Datapack-tagged hostile mob should be removed");
    }
}
