package org.metamechanists.odysseia.listeners;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the Laboratorio modality is retired from shipped config.yml
 * while allowlist matching in ModalityStorageGuardListener remains intact.
 */
class SandboxWhitelistTest {

    private static List<List<String>> sampleAllowlist() {
        return List.of("sf", "sf guide", "slimefun", "spawn", "modalidades", "survival").stream()
                .map(v -> ModalityStorageGuardListener.tokens(v.toLowerCase(Locale.ROOT)))
                .toList();
    }

    @Test
    void laboratorioIsAbsentFromShippedConfig() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.load(new File("src/main/resources/config.yml"));
        assertNull(config.getConfigurationSection("modalidades.modos.laboratorio"));
        assertFalse(config.getStringList("modalidades.guard.modalidades-aisladas").contains("laboratorio"));
        assertFalse(config.getStringList("modalidades.guard.modalidades-lista-blanca").contains("laboratorio"));
        assertTrue(config.getStringList("modalidades.guard.comandos-lista-blanca.laboratorio").isEmpty());
    }

    @Test
    void allowlistMatchesPrefixedAndPlainCommands() {
        List<List<String>> patterns = sampleAllowlist();
        assertTrue(ModalityStorageGuardListener.matchesAllowlist(patterns, ModalityStorageGuardListener.tokens("sf")));
        assertTrue(ModalityStorageGuardListener.matchesAllowlist(patterns, ModalityStorageGuardListener.tokens("slimefun:sf guide")));
        assertTrue(ModalityStorageGuardListener.matchesAllowlist(patterns, ModalityStorageGuardListener.tokens("spawn")));
        assertFalse(ModalityStorageGuardListener.matchesAllowlist(patterns, ModalityStorageGuardListener.tokens("pay")));
        assertFalse(ModalityStorageGuardListener.matchesAllowlist(patterns, ModalityStorageGuardListener.tokens("essentials:eco")));
    }
}
