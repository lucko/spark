/*
 * This file is part of spark.
 *
 *  Copyright (c) lucko (Luck) <luck@lucko.me>
 *  Copyright (c) contributors
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package me.lucko.spark.common.util;

import net.kyori.adventure.text.TextComponent;
import org.junit.jupiter.api.Test;

import java.lang.management.MemoryUsage;

import static net.kyori.adventure.text.format.NamedTextColor.GREEN;
import static net.kyori.adventure.text.format.NamedTextColor.RED;
import static net.kyori.adventure.text.format.NamedTextColor.YELLOW;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class StatisticFormatterTest {

    @Test
    public void testMemoryPoolUsageBelowLastCollection() {
        TextComponent diagram = StatisticFormatter.generateMemoryPoolDiagram(
                new MemoryUsage(-1, 20, 100, 100),
                new MemoryUsage(-1, 80, 100, 100),
                10
        );

        assertEquals("┃┃╻╻╻╻╻╻╻╻", content((TextComponent) diagram.children().get(1)));
    }

    @Test
    public void testMemoryPoolUsageAboveLastCollection() {
        TextComponent diagram = StatisticFormatter.generateMemoryPoolDiagram(
                new MemoryUsage(-1, 80, 100, 100),
                new MemoryUsage(-1, 20, 100, 100),
                10
        );

        TextComponent bar = (TextComponent) diagram.children().get(1);
        assertEquals("┃┃┃┃┃┃┃┃╻╻", content(bar));
        assertEquals("┃┃", bar.content());
        assertEquals(RED, bar.children().get(0).color());
    }

    @Test
    public void testFormatTpsAboveTarget() {
        TextComponent tps = StatisticFormatter.formatTps(40.0, 20);
        assertEquals("40.0", tps.content());
        assertEquals(GREEN, tps.color());
    }

    @Test
    public void testFormatTpsSlightlyAboveTarget() {
        TextComponent tps = StatisticFormatter.formatTps(20.5, 20);
        assertEquals("20.5", tps.content());
        assertEquals(GREEN, tps.color());
    }

    @Test
    public void testFormatTpsBelowTarget() {
        TextComponent tps = StatisticFormatter.formatTps(17.0, 20);
        assertEquals("17.0", tps.content());
        assertEquals(YELLOW, tps.color());
    }

    private static String content(TextComponent diagram) {
        StringBuilder text = new StringBuilder(diagram.content());
        diagram.children().forEach(child -> text.append(((TextComponent) child).content()));
        return text.toString();
    }
}
