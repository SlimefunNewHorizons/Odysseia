package org.metamechanists.odysseia.utils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.metamechanists.odysseia.utils.DiscordChannelSender.DiscordEmbed;
import org.metamechanists.odysseia.utils.DiscordChannelSender.DiscordMessage;
import org.metamechanists.odysseia.utils.DiscordChannelSender.DiscordTransport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DiscordChannelSenderTest {

    private static final String VALID_CHANNEL_ID = "123456789012345678";

    private JavaPlugin plugin;
    private List<String> warnings;

    @BeforeEach
    void setUp() {
        DiscordChannelSender.resetWarnings();
        warnings = new ArrayList<>();
        Logger logger = Logger.getLogger("DiscordChannelSenderTest");
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                warnings.add(record.getMessage());
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        });
        plugin = mock(JavaPlugin.class);
        when(plugin.getLogger()).thenReturn(logger);
    }

    @AfterEach
    void tearDown() {
        DiscordChannelSender.resetWarnings();
    }

    @Test
    void validatesDiscordSnowflakeChannelIds() {
        assertFalse(DiscordChannelSender.isValidChannelId(null));
        assertFalse(DiscordChannelSender.isValidChannelId(""));
        assertFalse(DiscordChannelSender.isValidChannelId("   "));
        assertFalse(DiscordChannelSender.isValidChannelId("000000000000000000"));
        assertFalse(DiscordChannelSender.isValidChannelId("12345"));
        assertFalse(DiscordChannelSender.isValidChannelId("abc123456789012345"));
        assertFalse(DiscordChannelSender.isValidChannelId("https://discord.com/api/webhooks/1/x"));

        assertTrue(DiscordChannelSender.isValidChannelId(VALID_CHANNEL_ID));
        assertTrue(DiscordChannelSender.isValidChannelId("  1234567890123456789  "));
    }

    @Test
    void buildsMessageAndEmbedWithExpectedFields() {
        Instant now = Instant.parse("2026-12-30T12:00:00Z");
        DiscordEmbed embed = DiscordEmbed.builder()
                .title("Test Title")
                .description("Test Description")
                .color(3066993)
                .addField("Player", "`Alex`", true)
                .addField("Reason", "Spam", false)
                .footer("DrakesCraft", "https://web.drakescraft.cl/assets/logo-drakescraft.png")
                .thumbnail("https://mc-heads.net/avatar/Alex/128")
                .timestamp(now)
                .build();

        DiscordMessage msg = DiscordMessage.of("Optional content", embed);
        assertFalse(msg.isEmpty());
        assertEquals("Optional content", msg.content());
        assertEquals(1, msg.embeds().size());
        assertEquals("Test Title", msg.embeds().get(0).title());
        assertEquals("Test Description", msg.embeds().get(0).description());
        assertEquals(3066993, msg.embeds().get(0).color());
        assertEquals(2, msg.embeds().get(0).fields().size());
        assertEquals("Player", msg.embeds().get(0).fields().get(0).name());
        assertTrue(msg.embeds().get(0).fields().get(0).inline());
        assertEquals(now, msg.embeds().get(0).timestamp());

        assertTrue(DiscordMessage.embed(null).isEmpty());
        assertTrue(new DiscordMessage("   ", List.of()).isEmpty());
    }

    @Test
    void logsOnlyOneWarningWhenChannelIsInvalidOrDiscordSrvUnavailable() throws Exception {
        DiscordMessage msg = DiscordMessage.embed(DiscordEmbed.builder().title("Aviso").build());
        DiscordTransport unavailable = new StubTransport(false, false, true);

        assertFalse(DiscordChannelSender.sendAsyncTracked(plugin, "not-a-channel", msg, unavailable)
                .get(1, TimeUnit.SECONDS));
        assertFalse(DiscordChannelSender.sendAsyncTracked(plugin, "not-a-channel", msg, unavailable)
                .get(1, TimeUnit.SECONDS));
        assertEquals(1, warnings.size());

        warnings.clear();
        assertFalse(DiscordChannelSender.sendAsyncTracked(plugin, VALID_CHANNEL_ID, msg, unavailable)
                .get(1, TimeUnit.SECONDS));
        assertFalse(DiscordChannelSender.sendAsyncTracked(plugin, VALID_CHANNEL_ID, msg, unavailable)
                .get(1, TimeUnit.SECONDS));
        assertEquals(1, warnings.size());

        warnings.clear();
        DiscordTransport notConnected = new StubTransport(true, false, true);
        assertFalse(DiscordChannelSender.sendAsyncTracked(plugin, VALID_CHANNEL_ID, msg, notConnected)
                .get(1, TimeUnit.SECONDS));
        assertFalse(DiscordChannelSender.sendAsyncTracked(plugin, VALID_CHANNEL_ID, msg, notConnected)
                .get(1, TimeUnit.SECONDS));
        assertEquals(1, warnings.size());
    }

    @Test
    void deliversMessageWhenTransportIsConnected() throws Exception {
        DiscordMessage msg = DiscordMessage.embed(DiscordEmbed.builder().title("OK").build());
        StubTransport connected = new StubTransport(true, true, true);

        assertTrue(DiscordChannelSender.sendAsyncTracked(plugin, "  " + VALID_CHANNEL_ID + " ", msg, connected)
                .get(1, TimeUnit.SECONDS));
        assertEquals(VALID_CHANNEL_ID, connected.lastChannelId);
        assertEquals(0, warnings.size());
    }

    private static final class StubTransport implements DiscordTransport {
        private final boolean available;
        private final boolean connected;
        private final boolean sendResult;
        private String lastChannelId;

        private StubTransport(boolean available, boolean connected, boolean sendResult) {
            this.available = available;
            this.connected = connected;
            this.sendResult = sendResult;
        }

        @Override
        public boolean isPluginAvailable() {
            return available;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public CompletableFuture<Boolean> send(String channelId, DiscordMessage message) {
            this.lastChannelId = channelId;
            return CompletableFuture.completedFuture(sendResult);
        }
    }
}
