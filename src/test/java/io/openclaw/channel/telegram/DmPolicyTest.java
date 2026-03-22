package io.openclaw.channel.telegram;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DmPolicyTest {

    @Test
    void open_allowsAnyUser() {
        DmPolicy policy = DmPolicy.open();
        assertTrue(policy.isAllowed(1L));
        assertTrue(policy.isAllowed(999L));
        assertEquals(DmPolicy.Mode.OPEN, policy.getMode());
    }

    @Test
    void closed_blocksAllUsers() {
        DmPolicy policy = DmPolicy.closed();
        assertFalse(policy.isAllowed(1L));
        assertFalse(policy.isAllowed(42L));
        assertEquals(DmPolicy.Mode.CLOSED, policy.getMode());
    }

    @Test
    void allowlist_onlyPermitsListedUsers() {
        DmPolicy policy = DmPolicy.allowlist(10L, 20L);
        assertTrue(policy.isAllowed(10L));
        assertTrue(policy.isAllowed(20L));
        assertFalse(policy.isAllowed(99L));
    }

    @Test
    void allowlist_allow_addsUser() {
        DmPolicy policy = DmPolicy.allowlist(10L);
        assertFalse(policy.isAllowed(99L));
        policy.allow(99L);
        assertTrue(policy.isAllowed(99L));
    }

    @Test
    void allowlist_revoke_removesUser() {
        DmPolicy policy = DmPolicy.allowlist(10L, 20L);
        policy.revoke(10L);
        assertFalse(policy.isAllowed(10L));
        assertTrue(policy.isAllowed(20L));
    }

    @Test
    void allowlist_getAllowedUserIds_returnsSnapshot() {
        DmPolicy policy = DmPolicy.allowlist(1L, 2L);
        assertTrue(policy.getAllowedUserIds().containsAll(List.of(1L, 2L)));
    }
}
