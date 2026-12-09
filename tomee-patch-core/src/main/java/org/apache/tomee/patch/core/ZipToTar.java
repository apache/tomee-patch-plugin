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
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.UnixStat;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.tomitribe.util.IO;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.zip.GZIPOutputStream;

public class ZipToTar {

    public static File toTarGz(final File zip, final List<FileMode> fileModes, final Log log) throws Exception {
        return toTarGz(zip, fileModes, null, log);
    }

    /**
     * @param outputTimestamp if not {@code null}, the tar entries are sorted by name and get this
     *                        modification time, no user or group name and uid/gid 0, so the
     *                        output is reproducible
     */
    public static File toTarGz(final File zip, final List<FileMode> fileModes, final Instant outputTimestamp,
                               final Log log) throws Exception {
        final List<FileMode.ModeOverride> modeOverrides = FileMode.compileModeOverrides(fileModes);

        final String tarGzName = zip.getName().replaceAll("\\.(zip|jar)$", ".tar.gz");
        final File tarGz = new File(zip.getParentFile(), tarGzName);

        try (final ZipFile zipFile = ZipFile.builder().setFile(zip).get(); final TarArchiveOutputStream tarOut = tar(tarGz)) {

            tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);

            final List<ZipArchiveEntry> entries = new ArrayList<>(Collections.list(zipFile.getEntriesInPhysicalOrder()));
            if (outputTimestamp != null) {
                entries.sort(Comparator.comparing(ZipArchiveEntry::getName,
                        new ReproducibleZip(outputTimestamp).getEntryOrder()));
            }

            for (final ZipArchiveEntry zipEntry : entries) {
                final String name = zipEntry.getName();

                final byte[] bytes;
                try (final InputStream in = zipFile.getInputStream(zipEntry)) {
                    bytes = IO.readBytes(in);
                }

                final TarArchiveEntry tarEntry = new TarArchiveEntry(name);

                // Set the size and date
                tarEntry.setSize(bytes.length);
                if (outputTimestamp != null) {
                    tarEntry.setModTime(outputTimestamp.toEpochMilli());
                    tarEntry.setUserName("");
                    tarEntry.setGroupName("");
                    tarEntry.setIds(0, 0);
                } else {
                    tarEntry.setModTime(zipEntry.getLastModifiedTime().toMillis());
                }

                // compute base mode (fallback 0644 if missing)
                int mode = UnixStat.FILE_FLAG | 0644;
                final Integer override = FileMode.overrideModeFor(name, zipEntry.isDirectory(), modeOverrides);
                if (override != null) {
                    log.info(String.format("Overriding file mode %o -> %o for %s", mode & 0777, override & 0777, name));
                    tarEntry.setMode(override);
                }

                // Mark any shell scripts as executable
                if (name.endsWith(".sh")) {
                    tarEntry.setMode(493);
                }

                // Finally out the Entry into the archive
                // Any attributes set on tarEntry after this
                // point are ignored.
                tarOut.putArchiveEntry(tarEntry);

                IO.copy(bytes, tarOut);
                tarOut.closeArchiveEntry();
            }

            tarOut.finish();
        }

        return tarGz;
    }

    private static TarArchiveOutputStream tar(final File tarGz) throws IOException {
        return new TarArchiveOutputStream(new GZIPOutputStream(IO.write(tarGz)));
    }
}
