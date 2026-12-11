/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.tomee.patch.core;

import org.junit.Test;

import java.time.Instant;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class OutputTimestampTest {

    @Test
    public void notConfigured() {
        assertNull(new OutputTimestamp(null).getInstant());
        assertFalse(new OutputTimestamp(null).isConfigured());
        assertNull(new OutputTimestamp("").getInstant());
        assertNull(new OutputTimestamp("a").getInstant());
        assertNull(new OutputTimestamp("0").getInstant());
        assertNull(new OutputTimestamp("1").getInstant());
    }

    @Test
    public void iso8601() {
        final OutputTimestamp timestamp = new OutputTimestamp("2023-06-14T08:12:47Z");
        assertTrue(timestamp.isConfigured());
        assertEquals(Instant.parse("2023-06-14T08:12:47Z"), timestamp.getInstant());
    }

    @Test
    public void iso8601WithOffsetAndFraction() {
        assertEquals(Instant.parse("2023-06-14T06:12:47Z"),
                new OutputTimestamp("2023-06-14T08:12:47.999+02:00").getInstant());
    }

    @Test
    public void secondsSinceEpoch() {
        assertEquals(Instant.ofEpochSecond(1686730367L), new OutputTimestamp("1686730367").getInstant());
    }

    @Test
    public void outOfRange() {
        assertInvalid("1970-01-01T00:00:10Z");
        assertInvalid("2100-01-01T00:00:00Z");
        assertInvalid("100");
    }

    @Test
    public void invalid() {
        assertInvalid("yesterday");
        assertInvalid("2023-06-14 08:12:47");
    }

    private void assertInvalid(final String value) {
        try {
            new OutputTimestamp(value);
            fail("Expected an IllegalArgumentException for " + value);
        } catch (final IllegalArgumentException expected) {
            // expected
        }
    }
}
