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

public interface Log {
    boolean isDebugEnabled();

    void debug(CharSequence var1);

    void debug(CharSequence var1, Throwable var2);

    void debug(Throwable var1);

    boolean isInfoEnabled();

    void info(CharSequence var1);

    void info(CharSequence var1, Throwable var2);

    void info(Throwable var1);

    boolean isWarnEnabled();

    void warn(CharSequence var1);

    void warn(CharSequence var1, Throwable var2);

    void warn(Throwable var1);

    boolean isErrorEnabled();

    void error(CharSequence var1);

    void error(CharSequence var1, Throwable var2);

    void error(Throwable var1);
}
