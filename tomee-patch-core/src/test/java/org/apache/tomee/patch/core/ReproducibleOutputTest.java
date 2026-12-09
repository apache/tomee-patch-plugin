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

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.zip.X5455_ExtendedTimestamp;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tomitribe.util.IO;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ReproducibleOutputTest {

    private static final Instant TIMESTAMP = Instant.parse("2023-06-14T08:12:47Z");

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    private TimeZone timeZone;
    private String userName;

    @Before
    public void remember() {
        timeZone = TimeZone.getDefault();
        userName = System.getProperty("user.name");
    }

    @After
    public void restore() {
        TimeZone.setDefault(timeZone);
        System.setProperty("user.name", userName);
    }

    @Test
    public void patchedJarIsReproducible() throws Exception {
        final File patchResources = patchResources();

        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        final byte[] first = transform(zip(false, 1_000_000_000_000L), patches(false), patchResources);

        // a later build, in another time zone, with the input entries and patches in another order
        Thread.sleep(2100);
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
        final byte[] second = transform(zip(true, 1_500_000_000_000L), patches(true), patchResources);

        assertArrayEquals(first, second);
    }

    @Test
    public void entriesHaveTheTimestampAndAreSorted() throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
        final byte[] bytes = transform(zip(true, 1_000_000_000_000L), patches(true), patchResources());

        final List<String> names = assertNormalized(bytes);
        assertEquals(Arrays.asList(
                "META-INF/",
                "META-INF/MANIFEST.MF",
                "META-INF/added.properties",
                "README.txt",
                longName(),
                "javax/ejb/Process.class",
                "lib/",
                "lib/inner.jar",
                "org/example/Blue.class",
                "org/example/Red.class",
                "z/added.txt"
        ), names);

        // the nested jar is normalized too
        try (final ZipFile zip = ZipFile.builder().setByteArray(bytes).get()) {
            final ZipArchiveEntry inner = zip.getEntry("lib/inner.jar");
            try (final InputStream in = zip.getInputStream(inner)) {
                assertEquals(Arrays.asList("META-INF/MANIFEST.MF", "a.txt", "b.txt"), assertNormalized(IO.readBytes(in)));
            }
        }
    }

    @Test
    public void withoutTimestampTheEntryOrderIsKept() throws Exception {
        final File zip = zip(true, 1_000_000_000_000L);
        final Transformation transformation = new Transformation(new ArrayList<>(), new File("does not exist"),
                null, null, null, null, new NullLog(), true);
        final File transformed = transformation.transformArchive(zip);
        try (final ZipFile zipFile = ZipFile.builder().setFile(transformed).get()) {
            final List<String> names = new ArrayList<>();
            for (final ZipArchiveEntry entry : Collections.list(zipFile.getEntriesInPhysicalOrder())) {
                names.add(entry.getName());
                assertEquals(1_000_000_000_000L, entry.getTime());
            }
            assertEquals(new ArrayList<>(entries(true).keySet()), names);
        }
    }

    @Test
    public void tarGzIsReproducible() throws Exception {
        // the same content (the nested jar bytes depend on the time zone they are written in)
        final File firstZip = zip(false, 1_000_000_000_000L);
        final File secondZip = zip(true, 1_500_000_000_000L);

        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        System.setProperty("user.name", "alice");
        final byte[] first = toTarGz(firstZip);

        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        System.setProperty("user.name", "bob");
        final byte[] second = toTarGz(secondZip);

        assertArrayEquals(first, second);

        final List<String> names = new ArrayList<>();
        try (final TarArchiveInputStream tarIn = new TarArchiveInputStream(new GZIPInputStream(new ByteArrayInputStream(first)))) {
            TarArchiveEntry entry;
            while ((entry = tarIn.getNextEntry()) != null) {
                names.add(entry.getName());
                assertEquals(entry.getName(), Date.from(TIMESTAMP), entry.getModTime());
                assertEquals("", entry.getUserName());
                assertEquals("", entry.getGroupName());
                assertEquals(0, entry.getLongUserId());
                assertEquals(0, entry.getLongGroupId());
            }
        }
        final List<String> sorted = new ArrayList<>(names);
        Collections.sort(sorted);
        assertEquals(sorted, names);
        assertTrue(names.contains(longName()));
    }

    private byte[] toTarGz(final File zip) throws Exception {
        final File tarGz = ZipToTar.toTarGz(zip, new ArrayList<>(), TIMESTAMP, new NullLog());
        return Files.readAllBytes(tarGz.toPath());
    }

    private byte[] transform(final File zip, final List<Clazz> patches, final File patchResources) throws IOException {
        final Additions additions = new Additions();
        additions.getResources().put(zip.getName(), ".*added.*");

        final Transformation transformation = new Transformation(patches, patchResources, null, null, null,
                additions, new NullLog(), false, TIMESTAMP);
        final File transformed = transformation.transformArchive(zip);
        transformation.complete();
        return Files.readAllBytes(transformed.toPath());
    }

    /**
     * Asserts every entry has the timestamp and no extra fields, and returns the entry names in order.
     */
    private List<String> assertNormalized(final byte[] bytes) throws IOException {
        // the DOS time of a zip entry has a granularity of two seconds
        final LocalDateTime utc = LocalDateTime.ofInstant(TIMESTAMP, ZoneOffset.UTC);
        final LocalDateTime expected = utc.withSecond(utc.getSecond() / 2 * 2);
        final List<String> names = new ArrayList<>();
        try (final ZipFile zip = ZipFile.builder().setByteArray(bytes).get()) {
            for (final ZipArchiveEntry entry : Collections.list(zip.getEntriesInPhysicalOrder())) {
                names.add(entry.getName());
                // the DOS time is the UTC date time of the timestamp, in any time zone
                assertEquals(entry.getName(), expected,
                        LocalDateTime.ofInstant(Instant.ofEpochMilli(entry.getTime()), ZoneId.systemDefault()));
                assertEquals(entry.getName(), 0, entry.getExtraFields(true).length);
                assertEquals(entry.getName(), 0, entry.getCentralDirectoryExtra().length);
            }
        }
        assertFalse(names.isEmpty());
        return names;
    }

    private List<Clazz> patches(final boolean reverse) throws IOException {
        final File dir = tmp.newFolder();
        final List<Clazz> patches = new ArrayList<>();
        patches.add(clazz(dir, "org/example/Red.class"));
        patches.add(clazz(dir, "org/example/Blue.class"));
        if (reverse) {
            Collections.reverse(patches);
        }
        return patches;
    }

    private Clazz clazz(final File dir, final String name) throws IOException {
        final File file = new File(dir, name);
        assertTrue(file.getParentFile().mkdirs() || file.getParentFile().isDirectory());
        Files.write(file.toPath(), ("patched " + name).getBytes(StandardCharsets.UTF_8));
        return new Clazz(name, file);
    }

    private File patchResources() throws IOException {
        final File dir = tmp.newFolder();
        for (final String name : Arrays.asList("z/added.txt", "META-INF/added.properties", "ignored.txt")) {
            final File file = new File(dir, name);
            assertTrue(file.getParentFile().mkdirs() || file.getParentFile().isDirectory());
            Files.write(file.toPath(), name.getBytes(StandardCharsets.UTF_8));
        }
        return dir;
    }

    /**
     * The same content, in two different orders and with different times and extended timestamps.
     */
    private File zip(final boolean reverse, final long time) throws IOException {
        final File file = new File(tmp.newFolder(), "app.zip");
        Files.write(file.toPath(), zipBytes(entries(reverse), time));
        return file;
    }

    private Map<String, byte[]> entries(final boolean reverse) throws IOException {
        final Map<String, byte[]> inner = new LinkedHashMap<>();
        inner.put("b.txt", bytes("b"));
        inner.put("a.txt", bytes("a"));
        inner.put("META-INF/MANIFEST.MF", bytes("Manifest-Version: 1.0\r\n\r\n"));

        final Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("README.txt", bytes("uses javax.ejb"));
        entries.put("org/example/Red.class", bytes("original red"));
        entries.put("org/example/Blue.class", bytes("original blue"));
        entries.put("javax/ejb/Process.class", processClass());
        entries.put("lib/", new byte[0]);
        entries.put("lib/inner.jar", zipBytes(inner, 1_200_000_000_000L));
        entries.put("META-INF/MANIFEST.MF", bytes("Manifest-Version: 1.0\r\n\r\n"));
        entries.put("META-INF/", new byte[0]);
        entries.put(longName(), bytes("long"));

        if (!reverse) {
            return entries;
        }
        final List<String> names = new ArrayList<>(entries.keySet());
        Collections.reverse(names);
        final Map<String, byte[]> reversed = new LinkedHashMap<>();
        for (final String name : names) {
            reversed.put(name, entries.get(name));
        }
        return reversed;
    }

    private String longName() {
        final StringBuilder name = new StringBuilder("deep/");
        while (name.length() < 120) {
            name.append("directory/");
        }
        return name.append("file.txt").toString();
    }

    private byte[] zipBytes(final Map<String, byte[]> entries, final long time) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (final ZipArchiveOutputStream zout = new ZipArchiveOutputStream(bytes)) {
            for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
                final ZipArchiveEntry zipEntry = new ZipArchiveEntry(entry.getKey());
                zipEntry.setTime(time);
                final X5455_ExtendedTimestamp extendedTimestamp = new X5455_ExtendedTimestamp();
                extendedTimestamp.setModifyJavaTime(new Date(time));
                zipEntry.addExtraField(extendedTimestamp);
                zout.putArchiveEntry(zipEntry);
                zout.write(entry.getValue());
                zout.closeArchiveEntry();
            }
        }
        return bytes.toByteArray();
    }

    private byte[] processClass() throws IOException {
        try (final InputStream in = getClass().getResourceAsStream("/javax/ejb/Process.class")) {
            assertNotNull(in);
            return IO.readBytes(in);
        }
    }

    private byte[] bytes(final String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }
}
