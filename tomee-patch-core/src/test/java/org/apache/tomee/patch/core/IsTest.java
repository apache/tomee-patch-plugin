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

import java.io.File;
import java.io.IOException;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class IsTest {

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void archiveNames() {
        assertTrue(Is.Zip.accept("tomee.zip"));
        assertTrue(Is.Zip.accept("lib/openejb-core.jar"));
        assertTrue(Is.Zip.accept("app.ear"));
        assertTrue(Is.Zip.accept("webapps/tomee.war"));
        assertTrue(Is.Zip.accept("connector.rar"));

        assertFalse(Is.Zip.accept("tomee.tar"));
        assertFalse(Is.Zip.accept("tomee.tar.gz"));
        assertFalse(Is.Zip.accept("Foo.class"));
        assertFalse(Is.Zip.accept("jar"));
    }

    @Test
    public void onlyFiles() throws IOException {
        final File jar = tmp.newFile("tomee.jar");
        final File dir = tmp.newFolder("exploded.war");
        final File txt = tmp.newFile("readme.txt");

        final Is.Zip zip = new Is.Zip();
        assertTrue(zip.accept(jar));
        assertFalse(zip.accept(dir));
        assertFalse(zip.accept(txt));
    }
}
