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

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.ZipFile

def jar = new File(basedir, 'target/patch-jar-1.0.jar')
assert jar.isFile()

def log = new File(basedir, 'build.log').text
assert log.contains('Applied 1 patches to 1 locations')

def zip = new ZipFile(jar)
try {
    def classText = { String name ->
        new String(zip.getInputStream(zip.getEntry(name)).bytes, 'ISO-8859-1')
    }

    // the class is replaced by the compiled patch source, the rest of the jar is kept
    assert classText('org/example/Greeter.class').contains('patched greeting')
    assert !classText('org/example/Greeter.class').contains('original greeting')
    assert classText('org/example/Unchanged.class').contains('unchanged')
    assert zip.getEntry('greeter.properties') != null
    assert zip.getEntry('META-INF/MANIFEST.MF') != null

    // project.build.outputTimestamp: the entries are sorted and have the timestamp
    def names = zip.entries().toList()*.name
    def expectedOrder = names.findAll { !(it in ['META-INF/', 'META-INF/MANIFEST.MF']) }.sort()
    assert names.take(2) == ['META-INF/', 'META-INF/MANIFEST.MF']
    assert names.drop(2) == expectedOrder

    def utc = LocalDateTime.ofInstant(Instant.parse('2023-06-14T08:12:47Z'), ZoneOffset.UTC)
    def expected = utc.withSecond((int) (utc.second / 2) * 2)
    zip.entries().each { entry ->
        def time = LocalDateTime.ofInstant(Instant.ofEpochMilli(entry.time), ZoneId.systemDefault())
        assert time == expected: "${entry.name} has time ${time}"
    }
} finally {
    zip.close()
}

return true
