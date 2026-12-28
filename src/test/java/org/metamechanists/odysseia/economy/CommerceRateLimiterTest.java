package org.metamechanists.odysseia.economy;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommerceRateLimiterTest {
    @Test
    void enforcesCooldownBeforeRecordingAnotherSale() {
        CommerceRateLimiter limiter = new CommerceRateLimiter();
        UUID player = UUID.randomUUID();
        assertEquals(CommerceRateLimiter.Reason.ACCEPTED,
                limiter.reserve(player, Map.of(Material.WHEAT, 64), 1_000L, 20_000L, 3_600_000L, 100).reason());
        assertEquals(CommerceRateLimiter.Reason.COOLDOWN,
                limiter.reserve(player, Map.of(Material.WHEAT, 1), 2_000L, 20_000L, 3_600_000L, 100).reason());
    }

    @Test
    void leavesExcessItemsUntouchedAfterMaterialQuota() {
        CommerceRateLimiter limiter = new CommerceRateLimiter();
        UUID player = UUID.randomUUID();
        limiter.reserve(player, Map.of(Material.WHEAT, 80), 1_000L, 0L, 3_600_000L, 100);
        CommerceRateLimiter.Decision decision = limiter.reserve(player, Map.of(Material.WHEAT, 80), 2_000L, 0L, 3_600_000L, 100);
        assertEquals(CommerceRateLimiter.Reason.ACCEPTED, decision.reason());
        assertEquals(20, decision.accepted().get(Material.WHEAT));
    }

    @Test
    void earningsCapIsSharedByAllMaterialsAndResetsWithTheWindow() {
        CommerceRateLimiter limiter = new CommerceRateLimiter();
        UUID player = UUID.randomUUID();
        Map<Material, Double> prices = Map.of(Material.WHEAT, 1.0, Material.BLAZE_ROD, 8.0);
        assertEquals(10, limiter.reserve(player, Map.of(Material.BLAZE_ROD, 10), 1_000L, 0L, 10_000L, 1000, prices, 100.0)
                .accepted().get(Material.BLAZE_ROD));
        assertEquals(20, limiter.reserve(player, Map.of(Material.WHEAT, 500), 2_000L, 0L, 10_000L, 1000, prices, 100.0)
                .accepted().get(Material.WHEAT));
        assertEquals(CommerceRateLimiter.Reason.QUOTA_REACHED,
                limiter.reserve(player, Map.of(Material.WHEAT, 1), 3_000L, 0L, 10_000L, 1000, prices, 100.0).reason());
        assertEquals(100, limiter.reserve(player, Map.of(Material.WHEAT, 500), 12_000L, 0L, 10_000L, 1000, prices, 100.0)
                .accepted().get(Material.WHEAT));
    }
}
