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

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.tomitribe.util.Archive;
import org.tomitribe.util.IO;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class TransformationTest {

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void patchIsApplied() throws IOException {
        final File patch = tmp.newFile("Red.class");
        IO.copy(IO.read("patched"), patch);
        final Clazz clazz = new Clazz("org/example/Red.class", patch);

        final File zip = Archive.archive()
                .add("org/example/Red.class", "original")
                .add("org/example/readme.txt", "hello")
                .toJar();

        final Transformation transformation = transformation(Collections.singletonList(clazz), new Replacements());
        final File transformed = transformation.transformArchive(zip);
        transformation.complete();

        assertEquals(1, clazz.getApplied());
        assertEquals("patched", read(transformed, "org/example/Red.class"));
        assertEquals("hello", read(transformed, "org/example/readme.txt"));
    }

    @Test
    public void unappliedPatchesFail() throws IOException {
        final Clazz red = new Clazz("org/example/Red.class", tmp.newFile("Red.class"));
        final Clazz blue = new Clazz("org/example/Blue.class", tmp.newFile("Blue.class"));

        final File zip = Archive.archive()
                .add("org/example/readme.txt", "hello")
                .toJar();

        final List<Clazz> patches = new ArrayList<>();
        patches.add(red);
        patches.add(blue);
        final Transformation transformation = transformation(patches, new Replacements());
        transformation.transformArchive(zip);

        try {
            transformation.complete();
            fail("Expected an UnappliedPatchesException");
        } catch (final UnappliedPatchesException e) {
            assertEquals("Failed to apply 2 patches", e.getMessage());
            assertEquals(patches, e.getUnappliedPatches());
        }
    }

    @Test
    public void resourceIsReplaced() throws IOException {
        final File replacement = tmp.newFile("openejb-version.properties");
        IO.copy(IO.read("version=10.0.0"), replacement);

        final Replacements replacements = new Replacements();
        replacements.getResources().put("openejb-version.properties", replacement.getAbsolutePath());

        final File zip = Archive.archive()
                .add("META-INF/openejb-version.properties", "version=10.0.0-SNAPSHOT")
                .toJar();

        final File transformed = transformation(new ArrayList<>(), replacements).transformArchive(zip);

        assertEquals("version=10.0.0", read(transformed, "META-INF/openejb-version.properties"));
    }

    @Test
    public void missingResourceReplacementFails() throws IOException {
        final File missing = new File(tmp.getRoot(), "does-not-exist.properties");

        final Replacements replacements = new Replacements();
        replacements.getResources().put("openejb-version.properties", missing.getAbsolutePath());

        final File zip = Archive.archive()
                .add("META-INF/openejb-version.properties", "version=10.0.0-SNAPSHOT")
                .toJar();

        try {
            transformation(new ArrayList<>(), replacements).transformArchive(zip);
            fail("Expected a ReplacementNotFoundException");
        } catch (final ReplacementNotFoundException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("META-INF/openejb-version.properties"));
            assertTrue(e.getMessage(), e.getMessage().contains(missing.getAbsolutePath()));
        }
    }

    @Test
    public void missingJarReplacementFails() throws IOException {
        final Replacements replacements = new Replacements();
        replacements.getJars().put("green-1.0.jar", "org.apache.tomee.patch.test:does-not-exist:jar:0.0.0");

        final File inner = Archive.archive()
                .add("org/example/Green.class", "green")
                .toJar();
        final File zip = Archive.archive()
                .add("lib/green-1.0.jar", inner)
                .toJar();

        // Mvn.mvn already fails for an artifact that is not in the local repository
        try {
            transformation(new ArrayList<>(), replacements).transformArchive(zip);
            fail("Expected an IllegalStateException");
        } catch (final IllegalStateException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("does-not-exist-0.0.0.jar"));
        }
    }

    @Test
    public void signatureFilesAreRemoved() throws IOException {
        final File zip = Archive.archive()
                .add("META-INF/SIGNER.SF", "sf")
                .add("META-INF/SIGNER.RSA", "rsa")
                .add("META-INF/SIGNER.DSA", "dsa")
                .add("org/example/readme.txt", "hello")
                .toJar();

        final File transformed = transformation(new ArrayList<>(), new Replacements()).transformArchive(zip);

        try (final ZipFile zipFile = new ZipFile(transformed)) {
            assertNull(zipFile.getEntry("META-INF/SIGNER.SF"));
            assertNull(zipFile.getEntry("META-INF/SIGNER.RSA"));
            assertNull(zipFile.getEntry("META-INF/SIGNER.DSA"));
            assertNotNull(zipFile.getEntry("org/example/readme.txt"));
        }
    }

    private Transformation transformation(final List<Clazz> patches, final Replacements replacements) {
        return new Transformation(patches, new File(tmp.getRoot(), "does-not-exist"), replacements, new Skips(),
                null, new Additions(), new NullLog(), false);
    }

    private static String read(final File zip, final String name) throws IOException {
        try (final ZipFile zipFile = new ZipFile(zip)) {
            final ZipEntry entry = zipFile.getEntry(name);
            assertNotNull(name, entry);
            try (final InputStream in = zipFile.getInputStream(entry)) {
                return IO.slurp(in);
            }
        }
    }
}
