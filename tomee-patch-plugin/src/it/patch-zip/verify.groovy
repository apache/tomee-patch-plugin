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

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream

import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

def zipFile = new File(basedir, 'target/patch-zip-1.0-bin.zip')
def tarGz = new File(basedir, 'target/patch-zip-1.0-bin.tar.gz')
assert zipFile.isFile()
assert tarGz.isFile()

def log = new File(basedir, 'build.log').text
assert log.contains('Applied 1 patches to 1 locations')

// reads the current entry; unlike InputStream.getBytes() of Groovy it does not close the stream
def readEntry = { InputStream stream ->
    def out = new ByteArrayOutputStream()
    def buffer = new byte[8192]
    int read
    while ((read = stream.read(buffer)) != -1) {
        out.write(buffer, 0, read)
    }
    out.toByteArray()
}

def greeterOf = { InputStream jarStream ->
    def jar = new ZipInputStream(jarStream)
    def entry
    while ((entry = jar.nextEntry) != null) {
        if (entry.name == 'org/example/Greeter.class') {
            return new String(readEntry(jar), 'ISO-8859-1')
        }
    }
    throw new AssertionError('org/example/Greeter.class not found')
}

// the jar inside the zip is patched
def zip = new ZipFile(zipFile)
try {
    def greeter = greeterOf(zip.getInputStream(zip.getEntry('patch-zip/lib/patch-zip-1.0.jar')))
    assert greeter.contains('patched greeting')
    assert !greeter.contains('original greeting')
} finally {
    zip.close()
}

// the tar.gz has the patched jar, the file mode override and the reproducible metadata
def modes = [:]
def tar = new TarArchiveInputStream(new GZIPInputStream(new FileInputStream(tarGz)))
try {
    def entry
    while ((entry = tar.nextEntry) != null) {
        modes[entry.name] = entry.mode & 0777
        assert entry.modTime.time == java.time.Instant.parse('2023-06-14T08:12:47Z').toEpochMilli()
        assert entry.userName == ''
        assert entry.groupName == ''
        if (entry.name == 'patch-zip/lib/patch-zip-1.0.jar') {
            assert greeterOf(new ByteArrayInputStream(readEntry(tar))).contains('patched greeting')
        }
    }
} finally {
    tar.close()
}
assert modes['patch-zip/bin/run.sh'] == 0755
assert modes['patch-zip/lib/patch-zip-1.0.jar'] == 0644
assert modes.keySet().toList() == modes.keySet().toList().sort()

// attach: the tar.gz is installed with the zip
assert new File(localRepositoryPath, 'org/apache/tomee/patch/it/patch-zip/1.0/patch-zip-1.0-bin.tar.gz').isFile()

return true
