package org.metamechanists.odysseia.events.calendar;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.metamechanists.odysseia.events.OdysseiaEventManager;
import org.metamechanists.odysseia.events.rush.RushEvent;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Starts the rush tournaments listed in {@code events.weekly} every week.
 * The config is read on each check, so a reload is enough to change the schedule.
 */
public class WeeklyEventScheduler {

    /** A start missed by a restart or by too few players can still happen within this window. */
    private static final int START_WINDOW_MINUTES = 15;

    record Entry(String id, DayOfWeek day, LocalTime time, RushEvent.RushType rush, int minutes) { }

    private final JavaPlugin plugin;
    private final OdysseiaEventManager eventManager;
    private final EventTelemetryLogger telemetry;
    private final EventOptOutStore optOutStore;
    private final Set<String> announced = new HashSet<>();
    private final Set<String> started = new HashSet<>();
    private BukkitTask task;

    public WeeklyEventScheduler(JavaPlugin plugin, OdysseiaEventManager eventManager,
                                EventTelemetryLogger telemetry, EventOptOutStore optOutStore) {
        this.plugin = plugin;
        this.eventManager = eventManager;
        this.telemetry = telemetry;
        this.optOutStore = optOutStore;
    }

    public void start() {
        shutdown();
        task = Bukkit.getScheduler().runTaskTimer(plugin,
                () -> evaluateAt(ZonedDateTime.now(zone()), Bukkit.getOnlinePlayers().size()), 200L, 400L);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    void evaluateAt(ZonedDateTime now, int online) {
        ConfigurationSection section = section();
        if (section == null || !section.getBoolean("enabled", false)) return;
        int notice = section.getInt("pre-announce-minutes", 10);
        for (Entry entry : entries(section)) {
            if (now.getDayOfWeek() != entry.day()) continue;
            LocalDate today = now.toLocalDate();
            String key = entry.id() + "@" + today;
            long secondsLeft = ChronoUnit.SECONDS.between(now.toLocalTime(), entry.time());
            if (secondsLeft > 0) {
                if (secondsLeft <= notice * 60L && announced.add(key)) announce(entry, (secondsLeft + 59) / 60);
                continue;
            }
            if (secondsLeft <= -START_WINDOW_MINUTES * 60L || started.contains(key)) continue;
            if (online < section.getInt("min-players", 2)) continue;
            if (!eventManager.startRush(entry.rush(), entry.minutes() * 60L)) continue;
            started.add(key);
            telemetry.record(today.getDayOfMonth(), "weekly-" + entry.id(), "RUSH_" + entry.rush(), "STARTED", online, "weekly");
        }
    }

    /** Lines for /evento, with legacy colour codes. */
    public List<String> describe() {
        ConfigurationSection section = section();
        List<String> lines = new ArrayList<>();
        if (section == null || !section.getBoolean("enabled", false)) return lines;
        for (Entry entry : entries(section)) {
            lines.add("  &e" + entry.day().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + entry.time()
                    + " &7- &f" + name(entry.rush()) + " tournament &8[" + entry.minutes() + " min]");
        }
        return lines;
    }

    private void announce(Entry entry, long minutes) {
        String message = ChatColor.translateAlternateColorCodes('&', "&8[&6Event&8] &e" + name(entry.rush())
                + " tournament starts in &f" + minutes + " min&e. Top 3 win 10k/6k/3k. &7Mute: &f/evento silenciar");
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (optOutStore != null && optOutStore.isOptedOut(player.getUniqueId())) continue;
            player.sendMessage(message);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.3f);
        }
    }

    private static String name(RushEvent.RushType type) {
        return switch (type) {
            case MINING -> "Mining";
            case FISHING -> "Fishing";
            case HARVEST -> "Harvest";
        };
    }

    private ConfigurationSection section() {
        return plugin.getConfig().getConfigurationSection("events.weekly");
    }

    private ZoneId zone() {
        try {
            return ZoneId.of(plugin.getConfig().getString("events.weekly.timezone", "America/Santiago"));
        } catch (DateTimeException ignored) {
            return ZoneId.of("America/Santiago");
        }
    }

    /** Invalid entries are skipped, so one typo does not disable the others. */
    static List<Entry> entries(ConfigurationSection section) {
        List<Entry> entries = new ArrayList<>();
        ConfigurationSection schedule = section.getConfigurationSection("schedule");
        if (schedule == null) return entries;
        for (String id : schedule.getKeys(false)) {
            ConfigurationSection e = schedule.getConfigurationSection(id);
            if (e == null) continue;
            try {
                entries.add(new Entry(id, DayOfWeek.valueOf(e.getString("day", "").toUpperCase(Locale.ROOT)),
                        LocalTime.parse(e.getString("time", "")),
                        RushEvent.RushType.valueOf(e.getString("rush", "").toUpperCase(Locale.ROOT)),
                        Math.clamp(e.getInt("minutes", 20), 5, 120)));
            } catch (IllegalArgumentException | DateTimeException ignored) {
                // skipped on purpose
            }
        }
        return entries;
    }
}
