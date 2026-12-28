package org.metamechanists.odysseia.events.calendar;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.events.OdysseiaEventManager;
import org.metamechanists.odysseia.events.rush.RushEvent;

import java.io.File;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeeklyEventSchedulerTest {
    private final JavaPlugin plugin = mock(JavaPlugin.class);
    private final OdysseiaEventManager events = mock(OdysseiaEventManager.class);
    private final YamlConfiguration config = YamlConfiguration.loadConfiguration(new File("src/main/resources/config.yml"));
    private WeeklyEventScheduler scheduler;

    @BeforeEach
    void setUp() {
        when(plugin.getConfig()).thenReturn(config);
        when(events.startRush(any(), anyLong())).thenReturn(true);
        scheduler = new WeeklyEventScheduler(plugin, events, mock(EventTelemetryLogger.class), null);
    }

    /** 2027-01-02 is a Saturday. */
    private static ZonedDateTime at(String time) {
        return ZonedDateTime.parse("2027-01-02T" + time + "-03:00[America/Santiago]");
    }

    @Test
    void startsOncePerWeekAtTheConfiguredTime() {
        scheduler.evaluateAt(at("20:00:10"), 5);
        scheduler.evaluateAt(at("20:00:30"), 5);
        verify(events, times(1)).startRush(RushEvent.RushType.FISHING, 1200L);
        scheduler.evaluateAt(at("20:00:10").plusWeeks(1), 5);
        verify(events, times(2)).startRush(RushEvent.RushType.FISHING, 1200L);
    }

    @Test
    void waitsForPlayersInsideTheWindowOnly() {
        scheduler.evaluateAt(at("20:01:00"), 1);
        verify(events, never()).startRush(any(), anyLong());
        scheduler.evaluateAt(at("20:16:00"), 5);
        verify(events, never()).startRush(any(), anyLong());
        scheduler.evaluateAt(at("20:14:00"), 2);
        verify(events, times(1)).startRush(any(), anyLong());
    }

    @Test
    void staysQuietOnOtherDaysAndWhenDisabled() {
        scheduler.evaluateAt(at("20:00:10").plusDays(2), 5);
        config.set("events.weekly.enabled", false);
        scheduler.evaluateAt(at("20:00:10"), 5);
        verify(events, never()).startRush(any(), anyLong());
        assertEquals(0, scheduler.describe().size());
    }

    @Test
    void skipsInvalidEntries() {
        config.set("events.weekly.schedule.fishing.day", "SABADO");
        assertEquals(1, WeeklyEventScheduler.entries(config.getConfigurationSection("events.weekly")).size());
    }
}
