/*
 * This file is part of spark.
 *
 *  Copyright (c) lucko (Luck) <luck@lucko.me>
 *  Copyright (c) contributors
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package me.lucko.spark.common.ws;

import me.lucko.spark.common.util.config.Configuration;
import me.lucko.spark.common.util.config.JsonConfiguration;
import org.junit.jupiter.api.Test;

import java.security.PublicKey;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TrustedKeyStoreTest {

    private static PublicKey generateKey() {
        return ViewerSocketConnection.CRYPTO.generateKeyPair().getPublic();
    }

    @Test
    public void testLocalKeyPair() {
        TrustedKeyStore store = new TrustedKeyStore(new JsonConfiguration());

        assertNotNull(store.getLocalPublicKey());
        assertNotNull(store.getLocalPrivateKey());
    }

    @Test
    public void testTrustPendingKey() {
        TrustedKeyStore store = new TrustedKeyStore(new JsonConfiguration());
        PublicKey key = generateKey();

        assertFalse(store.isKeyTrusted(key));

        store.addPendingKey("client", key);
        assertFalse(store.isKeyTrusted(key));

        assertTrue(store.trustPendingKey("client"));
        assertTrue(store.isKeyTrusted(key));

        // the pending key is consumed
        assertFalse(store.trustPendingKey("client"));
    }

    @Test
    public void testUnknownPendingKey() {
        TrustedKeyStore store = new TrustedKeyStore(new JsonConfiguration());

        assertFalse(store.trustPendingKey("unknown"));
        assertFalse(store.isKeyTrusted(null));
    }

    @Test
    public void testTrustedKeysPersisted() {
        PublicKey trusted = generateKey();
        PublicKey other = generateKey();
        assertNotEquals(trusted, other);

        Configuration config = new JsonConfiguration();

        TrustedKeyStore store = new TrustedKeyStore(config);
        store.addPendingKey("client", trusted);
        store.addPendingKey("other", other);
        assertTrue(store.trustPendingKey("client"));

        // reload
        store = new TrustedKeyStore(config);
        assertTrue(store.isKeyTrusted(trusted));
        assertFalse(store.isKeyTrusted(other));
    }

}
