/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.codelaser.maddi.aapi.archive.jdk;

import java.util.Date;

import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.NotModified;

/*
 CodeLaser/maddi-mod#56: MessageFormat.format reads its arguments; without a hint they counted as modified.
 */
public class JavaText {
    public static final String PACKAGE_NAME = "java.text";

    //public abstract class java.text.DateFormat extends java.text.Format
    class DateFormat$ {
        // final here, so also the method a SimpleDateFormat call reaches. SimpleDateFormat reads the date
        // (calendar.setTime(date)) and writes its own calendar field: the formatter stays modified. The date is not
        // kept: independent, or the formatter's modification would be the date's (as for Calendar.setTime)
        String format(@NotModified @Independent Date date) { return null; }
    }

    //public class java.text.MessageFormat extends java.text.Format
    class MessageFormat$ {
        @NotModified static String format(String pattern, @NotModified Object... arguments) { return null; }
    }
}
