package org.metamechanists.odysseia.events;

import org.bukkit.Statistic;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.Odysseia;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BloodMoonNewbieGraceTest {

    @Test
    void wallClockGraceProtectsNewPlayerFor24Hours() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        assertTrue(config.getBoolean("blood-moon.newbie-grace.enabled"));
        assertEquals(24.0D, config.getDouble("blood-moon.newbie-grace.hours"));
        assertEquals(2, config.getInt("blood-moon.zombie-block-breaking.protection-buffer-blocks"));

        Odysseia plugin = mock(Odysseia.class);
        when(plugin.getName()).thenReturn("Odysseia");
        when(plugin.namespace()).thenReturn("odysseia");
        when(plugin.getConfig()).thenReturn(config);
        BloodMoonManager manager = new BloodMoonManager(plugin);

        Player brandNew = mock(Player.class);
        when(brandNew.getFirstPlayed()).thenReturn(System.currentTimeMillis() - 60_000L);
        assertTrue(manager.isInNewbieGrace(brandNew));

        Player veteran = mock(Player.class);
        when(veteran.getFirstPlayed()).thenReturn(System.currentTimeMillis() - (25L * 3_600_000L));
        assertFalse(manager.isInNewbieGrace(veteran));
    }

    @Test
    void playtimeModeRespectsPlayedTicks() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        config.set("blood-moon.newbie-grace.mode", "playtime");
        config.set("blood-moon.newbie-grace.hours", 2.0D);

        Odysseia plugin = mock(Odysseia.class);
        when(plugin.getName()).thenReturn("Odysseia");
        when(plugin.namespace()).thenReturn("odysseia");
        when(plugin.getConfig()).thenReturn(config);
        BloodMoonManager manager = new BloodMoonManager(plugin);

        Player oneHour = mock(Player.class);
        when(oneHour.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(72_000); // 1h in ticks
        assertTrue(manager.isInNewbieGrace(oneHour));

        Player threeHours = mock(Player.class);
        when(threeHours.getStatistic(Statistic.PLAY_ONE_MINUTE)).thenReturn(216_000); // 3h in ticks
        assertFalse(manager.isInNewbieGrace(threeHours));
    }

    @Test
    void formatsDurationsCleanly() {
        assertEquals("24h", BloodMoonManager.formatDuration(24L * 3_600_000L));
        assertEquals("2h 30m", BloodMoonManager.formatDuration(150L * 60_000L));
        assertEquals("5m", BloodMoonManager.formatDuration(5L * 60_000L));
    }
}
