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

import org.apache.commons.compress.archivers.zip.UnixStat;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FileModeTest {

    @Test
    public void noRules() {
        assertTrue(FileMode.compileModeOverrides(null).isEmpty());
        assertNull(FileMode.overrideModeFor("bin/run.sh", false, null));
        assertNull(FileMode.overrideModeFor("bin/run.sh", false, Collections.emptyList()));
    }

    @Test
    public void incompleteRulesAreIgnored() {
        final List<FileMode.ModeOverride> overrides = FileMode.compileModeOverrides(Arrays.asList(
                null,
                fileMode(null, "0755"),
                fileMode(".*", null)));

        assertTrue(overrides.isEmpty());
    }

    @Test
    public void octalWithAndWithoutLeadingZero() {
        final List<FileMode.ModeOverride> overrides = FileMode.compileModeOverrides(Arrays.asList(
                fileMode("^bin/.*", "0755"),
                fileMode(".*\\.txt$", " 600 ")));

        assertEquals(Integer.valueOf(UnixStat.FILE_FLAG | 0755), FileMode.overrideModeFor("bin/run.sh", false, overrides));
        assertEquals(Integer.valueOf(UnixStat.FILE_FLAG | 0600), FileMode.overrideModeFor("doc/readme.txt", false, overrides));
    }

    @Test
    public void directoryFlag() {
        final List<FileMode.ModeOverride> overrides = FileMode.compileModeOverrides(
                Collections.singletonList(fileMode("^bin/?$", "0750")));

        assertEquals(Integer.valueOf(UnixStat.DIR_FLAG | 0750), FileMode.overrideModeFor("bin/", true, overrides));
    }

    @Test
    public void firstMatchWins() {
        final List<FileMode.ModeOverride> overrides = FileMode.compileModeOverrides(Arrays.asList(
                fileMode("^bin/catalina\\.sh$", "0700"),
                fileMode("^bin/.*", "0755")));

        assertEquals(Integer.valueOf(UnixStat.FILE_FLAG | 0700), FileMode.overrideModeFor("bin/catalina.sh", false, overrides));
        assertEquals(Integer.valueOf(UnixStat.FILE_FLAG | 0755), FileMode.overrideModeFor("bin/startup.sh", false, overrides));
    }

    @Test
    public void noMatch() {
        final List<FileMode.ModeOverride> overrides = FileMode.compileModeOverrides(
                Collections.singletonList(fileMode("^bin/.*", "0755")));

        assertNull(FileMode.overrideModeFor("lib/tomee.jar", false, overrides));
    }

    @Test
    public void normalizeDirMode() {
        assertEquals(UnixStat.DIR_FLAG | 0755, FileMode.normalizeDirMode(0));
        assertEquals(UnixStat.DIR_FLAG | 0700, FileMode.normalizeDirMode(UnixStat.DIR_FLAG | 0700));
        // a directory stored with the file flag
        assertEquals(UnixStat.DIR_FLAG | 0644, FileMode.normalizeDirMode(UnixStat.FILE_FLAG | 0644));
    }

    private static FileMode fileMode(final String pattern, final String mode) {
        final FileMode fileMode = new FileMode();
        fileMode.setPattern(pattern);
        fileMode.setMode(mode);
        return fileMode;
    }
}
