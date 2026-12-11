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

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * The value of Maven's {@code project.build.outputTimestamp}, parsed the same way
 * as {@code MavenArchiver.parseBuildOutputTimestamp} of maven-archiver does it:
 * <ul>
 *     <li>no value or a single character (e.g. {@code a}) disables reproducible output</li>
 *     <li>a number is the number of seconds since the epoch, values {@code <= 1} disable it</li>
 *     <li>anything else is an ISO 8601 date time with an offset, e.g. {@code 2023-01-01T00:00:00Z}</li>
 * </ul>
 * The time is truncated to seconds and has to be between 1980-01-01T00:00:02Z and 2099-12-31T23:59:59Z,
 * the range a zip entry can hold.
 */
public class OutputTimestamp {

    private static final Instant DATE_MIN = Instant.parse("1980-01-01T00:00:02Z");
    private static final Instant DATE_MAX = Instant.parse("2099-12-31T23:59:59Z");

    private final Instant instant;

    public OutputTimestamp(final String value) {
        this.instant = parse(value);
    }

    /**
     * @return {@code true} if a timestamp is configured, so the output has to be reproducible
     */
    public boolean isConfigured() {
        return instant != null;
    }

    /**
     * @return the configured timestamp or {@code null} if none is configured
     */
    public Instant getInstant() {
        return instant;
    }

    private Instant parse(final String value) {
        if (value == null) {
            return null;
        }

        final String trimmed = value.trim();
        if (isNumeric(trimmed)) {
            final long epochSeconds;
            try {
                epochSeconds = Long.parseLong(trimmed);
            } catch (final NumberFormatException e) {
                throw new IllegalArgumentException("Invalid project.build.outputTimestamp value '" + value + "'", e);
            }
            if (epochSeconds <= 1) {
                return null;
            }
            return checkRange(Instant.ofEpochSecond(epochSeconds));
        }

        // a single character (e.g. "a") is the documented way to disable it, e.g. in a child module
        if (trimmed.length() < 2) {
            return null;
        }

        try {
            return checkRange(OffsetDateTime.parse(trimmed)
                    .withOffsetSameInstant(ZoneOffset.UTC)
                    .truncatedTo(ChronoUnit.SECONDS)
                    .toInstant());
        } catch (final DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid project.build.outputTimestamp value '" + value + "'", e);
        }
    }

    private Instant checkRange(final Instant date) {
        if (date.isBefore(DATE_MIN) || date.isAfter(DATE_MAX)) {
            throw new IllegalArgumentException("'" + date + "' is not within the valid range " + DATE_MIN + " to " + DATE_MAX);
        }
        return date;
    }

    private boolean isNumeric(final String value) {
        if (value.isEmpty()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return instant == null ? "not configured" : instant.toString();
    }
}
