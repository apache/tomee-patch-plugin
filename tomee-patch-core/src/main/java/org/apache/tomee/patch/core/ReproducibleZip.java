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

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Writes zip entries so that the same content always gives the same bytes:
 * <ul>
 *     <li>every entry gets the configured timestamp</li>
 *     <li>no extra fields are written, so there are no extended timestamps (X5455, NTFS)
 *     and nothing that depends on the time zone of the build</li>
 *     <li>the entries are sorted by name, with {@code META-INF/} and {@code META-INF/MANIFEST.MF}
 *     first, like the jar tool and the Maven archivers write them</li>
 * </ul>
 * A zip entry stores its time as a local date time without a time zone.  Like the Maven archivers,
 * the time written is the UTC date time of the timestamp, whatever the time zone of the build is.
 */
public class ReproducibleZip {

    private static final String META_INF = "META-INF/";
    private static final String MANIFEST = "META-INF/MANIFEST.MF";

    private final Instant timestamp;

    public ReproducibleZip(final Instant timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("timestamp must not be null");
        }
        this.timestamp = timestamp;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    /**
     * The java time to set on a zip entry, so its DOS date time is the UTC date time
     * of the timestamp.  The zip writers convert the java time with the default time zone.
     */
    public long getEntryTime() {
        return LocalDateTime.ofInstant(timestamp, ZoneOffset.UTC)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
    }

    /**
     * Orders entry names like the jar tool: {@code META-INF/}, then {@code META-INF/MANIFEST.MF},
     * then all other entries by name.
     */
    public Comparator<String> getEntryOrder() {
        return Comparator.comparingInt(this::rank).thenComparing(Comparator.naturalOrder());
    }

    private int rank(final String name) {
        if (META_INF.equals(name)) return 0;
        if (MANIFEST.equals(name)) return 1;
        return 2;
    }

    /**
     * Sets the timestamp on the entry and removes any extra fields.
     */
    public void normalize(final ZipArchiveEntry entry) {
        entry.setExtra(new byte[0]);
        entry.setTime(getEntryTime());
    }

    /**
     * Copies all entries of {@code zip} to {@code outputStream}, sorted and with the timestamp.
     * The entry data is copied as is, without recompressing it.
     */
    public void rewrite(final File zip, final OutputStream outputStream) throws IOException {
        try (final ZipFile zipFile = ZipFile.builder().setFile(zip).get();
             final ZipArchiveOutputStream zout = new ZipArchiveOutputStream(outputStream)) {

            final List<ZipArchiveEntry> entries = new ArrayList<>(Collections.list(zipFile.getEntriesInPhysicalOrder()));

            // stable sort, entries with the same name keep their order
            entries.sort(Comparator.comparing(ZipArchiveEntry::getName, getEntryOrder()));

            for (final ZipArchiveEntry entry : entries) {
                final ZipArchiveEntry copy = new ZipArchiveEntry(entry.getName());
                copy.setMethod(entry.getMethod());
                copy.setCrc(entry.getCrc());
                copy.setSize(entry.getSize());
                copy.setCompressedSize(entry.getCompressedSize());
                if (entry.getComment() != null) {
                    copy.setComment(entry.getComment());
                }
                if (entry.getPlatform() == ZipArchiveEntry.PLATFORM_UNIX) {
                    copy.setUnixMode(entry.getUnixMode());
                }
                normalize(copy);

                try (final InputStream raw = zipFile.getRawInputStream(entry)) {
                    zout.addRawArchiveEntry(copy, raw);
                }
            }

            zout.finish();
        }
    }
}
