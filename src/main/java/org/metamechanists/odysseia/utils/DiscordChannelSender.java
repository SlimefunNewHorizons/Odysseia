package org.metamechanists.odysseia.utils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Sends asynchronous Discord messages and embeds through the DiscordSRV bot using reflection.
 *
 * <p>No hard compile-time or runtime linkage to DiscordSRV or its relocated JDA 4 classes is
 * required: when DiscordSRV is absent, not connected, or a channel ID is blank/invalid, at most
 * one warning per condition is logged and the server continues normally.
 *
 * <p>Every outgoing message clears {@code allowedMentions} to prevent player-supplied text from
 * mentioning users, roles, or {@code @everyone}/{@code @here}.
 */
public final class DiscordChannelSender {

    private static final String DISCORDSRV_CLASS = "github.scarsz.discordsrv.DiscordSRV";
    private static final String JDA_EMBED_BUILDER_CLASS = "github.scarsz.discordsrv.dependencies.jda.api.EmbedBuilder";
    private static final Pattern SNOWFLAKE_PATTERN = Pattern.compile("^\\d{15,22}$");

    private static final Set<String> LOGGED_WARNINGS = ConcurrentHashMap.newKeySet();

    private DiscordChannelSender() {}

    /**
     * Validates a Discord channel snowflake ID.
     *
     * @param channelId raw value from config
     * @return {@code true} if {@code channelId} is a non-zero 15-22 digit Discord snowflake
     */
    public static boolean isValidChannelId(String channelId) {
        if (channelId == null) {
            return false;
        }
        String trimmed = channelId.trim();
        if (!SNOWFLAKE_PATTERN.matcher(trimmed).matches()) {
            return false;
        }
        try {
            return Long.parseUnsignedLong(trimmed) > 0L;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Clears deduplicated warning state (e.g. on config reload or in unit tests). */
    public static void resetWarnings() {
        LOGGED_WARNINGS.clear();
    }

    /** Logs a warning at most once per {@code key} until {@link #resetWarnings()} is called. */
    public static void warnOnce(JavaPlugin plugin, String key, String message) {
        if (plugin == null || key == null || message == null) {
            return;
        }
        if (LOGGED_WARNINGS.add(key)) {
            plugin.getLogger().warning(message);
        }
    }

    /** Fire-and-forget asynchronous send via DiscordSRV. */
    public static void sendAsync(JavaPlugin plugin, String channelId, DiscordMessage message) {
        sendAsyncTracked(plugin, channelId, message);
    }

    /**
     * Enqueues a Discord message via DiscordSRV and completes with {@code true} only after JDA
     * confirms delivery.
     */
    public static CompletableFuture<Boolean> sendAsyncTracked(
            JavaPlugin plugin, String channelId, DiscordMessage message) {
        return sendAsyncTracked(plugin, channelId, message, ReflectiveDiscordTransport.INSTANCE);
    }

    static CompletableFuture<Boolean> sendAsyncTracked(
            JavaPlugin plugin,
            String channelId,
            DiscordMessage message,
            DiscordTransport transport) {
        if (message == null || message.isEmpty()) {
            return CompletableFuture.completedFuture(false);
        }
        if (channelId == null || channelId.isBlank()) {
            return CompletableFuture.completedFuture(false);
        }
        String trimmedId = channelId.trim();
        if (!isValidChannelId(trimmedId)) {
            warnOnce(plugin, "invalid-channel:" + trimmedId,
                    "[Discord] ID de canal invalido en config.yml ('" + trimmedId + "'); avisos omitidos.");
            return CompletableFuture.completedFuture(false);
        }
        if (transport == null || !transport.isPluginAvailable()) {
            warnOnce(plugin, "discordsrv-unavailable",
                    "[Discord] DiscordSRV no esta instalado o habilitado; los avisos a Discord se omitiran.");
            return CompletableFuture.completedFuture(false);
        }
        if (!transport.isConnected()) {
            warnOnce(plugin, "discordsrv-not-connected",
                    "[Discord] DiscordSRV aun no esta conectado a Discord; aviso omitido.");
            return CompletableFuture.completedFuture(false);
        }

        try {
            return transport.send(trimmedId, message).handle((ok, err) -> {
                if (err != null) {
                    warnOnce(plugin, "send-error:" + trimmedId,
                            "[Discord] Error al enviar mensaje al canal " + trimmedId + ": " + err.getMessage());
                    return false;
                }
                if (!Boolean.TRUE.equals(ok)) {
                    warnOnce(plugin, "channel-unavailable:" + trimmedId,
                            "[Discord] No se pudo enviar al canal " + trimmedId
                                    + " (canal inexistente o sin permisos para hablar).");
                    return false;
                }
                return true;
            });
        } catch (Exception e) {
            if (plugin != null) {
                plugin.getLogger().log(Level.WARNING,
                        "[Discord] Fallo al encolar mensaje para el canal " + trimmedId + ": " + e.getMessage());
            }
            return CompletableFuture.completedFuture(false);
        }
    }

    /**
     * Best-effort bounded send for server shutdown when async callbacks may not outlive the JVM.
     */
    public static void sendSyncBestEffort(JavaPlugin plugin, String channelId, DiscordMessage message) {
        try {
            sendAsyncTracked(plugin, channelId, message).get(2, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // Shutdown must never block or fail if DiscordSRV is already stopping.
        }
    }

    /** Immutable Discord message payload (text content and/or embeds). */
    public record DiscordMessage(String content, List<DiscordEmbed> embeds) {
        public DiscordMessage {
            embeds = embeds == null ? List.of() : List.copyOf(embeds);
        }

        public static DiscordMessage embed(DiscordEmbed embed) {
            return new DiscordMessage(null, embed == null ? List.of() : List.of(embed));
        }

        public static DiscordMessage of(String content, DiscordEmbed embed) {
            return new DiscordMessage(content, embed == null ? List.of() : List.of(embed));
        }

        public boolean isEmpty() {
            boolean hasContent = content != null && !content.isBlank();
            return !hasContent && embeds.isEmpty();
        }
    }

    /** Immutable Discord embed model mapped reflectively to JDA {@code EmbedBuilder}. */
    public record DiscordEmbed(
            String title,
            String description,
            Integer color,
            String footerText,
            String footerIconUrl,
            String thumbnailUrl,
            Instant timestamp,
            List<EmbedField> fields) {

        public DiscordEmbed {
            fields = fields == null ? List.of() : List.copyOf(fields);
        }

        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private String title;
            private String description;
            private Integer color;
            private String footerText;
            private String footerIconUrl;
            private String thumbnailUrl;
            private Instant timestamp;
            private final List<EmbedField> fields = new ArrayList<>();

            public Builder title(String title) {
                this.title = title;
                return this;
            }

            public Builder description(String description) {
                this.description = description;
                return this;
            }

            public Builder color(int color) {
                this.color = color;
                return this;
            }

            public Builder footer(String text) {
                this.footerText = text;
                this.footerIconUrl = null;
                return this;
            }

            public Builder footer(String text, String iconUrl) {
                this.footerText = text;
                this.footerIconUrl = iconUrl;
                return this;
            }

            public Builder thumbnail(String url) {
                this.thumbnailUrl = url;
                return this;
            }

            public Builder timestamp(Instant timestamp) {
                this.timestamp = timestamp;
                return this;
            }

            public Builder addField(String name, String value, boolean inline) {
                this.fields.add(new EmbedField(name, value, inline));
                return this;
            }

            public DiscordEmbed build() {
                return new DiscordEmbed(
                        title, description, color, footerText, footerIconUrl, thumbnailUrl, timestamp, fields);
            }
        }
    }

    /** Immutable embed field. */
    public record EmbedField(String name, String value, boolean inline) {}

    /** Transport abstraction allowing unit tests without a live DiscordSRV plugin. */
    interface DiscordTransport {
        boolean isPluginAvailable();

        boolean isConnected();

        CompletableFuture<Boolean> send(String channelId, DiscordMessage message);
    }

    /** Reflective DiscordSRV + relocated JDA 4 transport. */
    private static final class ReflectiveDiscordTransport implements DiscordTransport {
        static final ReflectiveDiscordTransport INSTANCE = new ReflectiveDiscordTransport();

        @Override
        public boolean isPluginAvailable() {
            try {
                if (Bukkit.getServer() == null) {
                    return false;
                }
                if (!Bukkit.getPluginManager().isPluginEnabled("DiscordSRV")) {
                    return false;
                }
                Class.forName(DISCORDSRV_CLASS);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        @Override
        public boolean isConnected() {
            try {
                Object jda = resolveJda();
                if (jda == null) {
                    return false;
                }
                Object status = jda.getClass().getMethod("getStatus").invoke(jda);
                return status != null && "CONNECTED".equals(status.toString());
            } catch (Throwable ignored) {
                return false;
            }
        }

        @Override
        public CompletableFuture<Boolean> send(String channelId, DiscordMessage message) {
            try {
                Object jda = resolveJda();
                if (jda == null) {
                    return CompletableFuture.completedFuture(false);
                }
                Object channel = jda.getClass().getMethod("getTextChannelById", String.class).invoke(jda, channelId);
                if (channel == null) {
                    return CompletableFuture.completedFuture(false);
                }
                boolean canTalk = (Boolean) channel.getClass().getMethod("canTalk").invoke(channel);
                if (!canTalk) {
                    return CompletableFuture.completedFuture(false);
                }

                List<Object> jdaEmbeds = new ArrayList<>(message.embeds().size());
                for (DiscordEmbed embed : message.embeds()) {
                    jdaEmbeds.add(buildJdaEmbed(embed));
                }

                Object action;
                if (message.content() != null && !message.content().isBlank()) {
                    action = channel.getClass()
                            .getMethod("sendMessage", CharSequence.class)
                            .invoke(channel, message.content());
                    if (!jdaEmbeds.isEmpty()) {
                        action = action.getClass()
                                .getMethod("setEmbeds", Collection.class)
                                .invoke(action, jdaEmbeds);
                    }
                } else {
                    action = channel.getClass()
                            .getMethod("sendMessageEmbeds", Collection.class)
                            .invoke(channel, jdaEmbeds);
                }

                // Security: explicitly clear allowedMentions on every message so player text never pings.
                action = action.getClass()
                        .getMethod("allowedMentions", Collection.class)
                        .invoke(action, Collections.emptyList());

                @SuppressWarnings("unchecked")
                CompletableFuture<Object> future = (CompletableFuture<Object>) action.getClass()
                        .getMethod("submit")
                        .invoke(action);
                return future.handle((sent, err) -> err == null && sent != null);
            } catch (Throwable t) {
                CompletableFuture<Boolean> failed = new CompletableFuture<>();
                failed.completeExceptionally(t);
                return failed;
            }
        }

        private static Object resolveJda() throws ReflectiveOperationException {
            Class<?> srvClass = Class.forName(DISCORDSRV_CLASS);
            Field isReadyField = srvClass.getField("isReady");
            if (!isReadyField.getBoolean(null)) {
                return null;
            }
            Object srv = srvClass.getMethod("getPlugin").invoke(null);
            if (srv == null) {
                return null;
            }
            return srvClass.getMethod("getJda").invoke(srv);
        }

        private static Object buildJdaEmbed(DiscordEmbed embed) throws ReflectiveOperationException {
            Class<?> builderClass = Class.forName(JDA_EMBED_BUILDER_CLASS);
            Object builder = builderClass.getDeclaredConstructor().newInstance();

            if (embed.title() != null && !embed.title().isBlank()) {
                builderClass.getMethod("setTitle", String.class).invoke(builder, embed.title());
            }
            if (embed.description() != null && !embed.description().isBlank()) {
                builderClass.getMethod("setDescription", CharSequence.class).invoke(builder, embed.description());
            }
            if (embed.color() != null) {
                builderClass.getMethod("setColor", int.class).invoke(builder, embed.color());
            }
            if (embed.footerText() != null && !embed.footerText().isBlank()) {
                builderClass.getMethod("setFooter", String.class, String.class)
                        .invoke(builder, embed.footerText(), embed.footerIconUrl());
            }
            if (embed.thumbnailUrl() != null && !embed.thumbnailUrl().isBlank()) {
                builderClass.getMethod("setThumbnail", String.class).invoke(builder, embed.thumbnailUrl());
            }
            if (embed.timestamp() != null) {
                builderClass.getMethod("setTimestamp", TemporalAccessor.class).invoke(builder, embed.timestamp());
            }
            Method addField = builderClass.getMethod("addField", String.class, String.class, boolean.class);
            for (EmbedField field : embed.fields()) {
                if (field.name() != null && !field.name().isBlank()
                        && field.value() != null && !field.value().isBlank()) {
                    addField.invoke(builder, field.name(), field.value(), field.inline());
                }
            }
            return builderClass.getMethod("build").invoke(builder);
        }
    }
}
