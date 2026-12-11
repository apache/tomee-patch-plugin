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
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ModuleVisitor;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class ModuleTransformerTest {

    @Test
    public void exportsProvidesAndUses() {
        final ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V9, Opcodes.ACC_MODULE, "module-info", null, null, null);
        final ModuleVisitor module = writer.visitModule("org.example", 0, null);
        module.visitExport("javax/xml/bind", 0);
        module.visitExport("javax/xml/soap", 0);
        module.visitExport("org/example/api", 0);
        module.visitUse("javax/xml/bind/JAXBContextFactory");
        module.visitUse("javax/xml/soap/SAAJMetaFactory");
        module.visitUse("org/example/Service");
        module.visitProvide("javax/xml/bind/JAXBContextFactory", "org/example/ContextFactory");
        module.visitProvide("javax/xml/soap/SAAJMetaFactory", "org/example/MetaFactory");
        module.visitEnd();
        writer.visitEnd();

        final ClassWriter transformed = new ClassWriter(0);
        new ClassReader(writer.toByteArray()).accept(new ClassTransformer(transformed), 0);

        final List<String> found = new ArrayList<>();
        new ClassReader(transformed.toByteArray()).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public ModuleVisitor visitModule(final String name, final int access, final String version) {
                return new ModuleVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitExport(final String packaze, final int access, final String... modules) {
                        found.add("exports " + packaze);
                    }

                    @Override
                    public void visitUse(final String service) {
                        found.add("uses " + service);
                    }

                    @Override
                    public void visitProvide(final String service, final String... providers) {
                        found.add("provides " + service + " with " + String.join(",", providers));
                    }
                };
            }
        }, 0);

        // javax.xml.soap is only renamed for services, an exported package keeps its name
        assertEquals(Arrays.asList(
                "exports jakarta/xml/bind",
                "exports javax/xml/soap",
                "exports org/example/api",
                "uses jakarta/xml/bind/JAXBContextFactory",
                "uses jakarta/xml/soap/SAAJMetaFactory",
                "uses org/example/Service",
                "provides jakarta/xml/bind/JAXBContextFactory with org/example/ContextFactory",
                "provides jakarta/xml/soap/SAAJMetaFactory with org/example/MetaFactory"
        ), found);
    }
}
