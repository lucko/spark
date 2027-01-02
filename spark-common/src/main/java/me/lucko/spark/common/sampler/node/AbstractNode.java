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

package me.lucko.spark.common.sampler.node;

import me.lucko.spark.common.sampler.window.ProtoTimeEncoder;
import me.lucko.spark.common.util.config.RuntimeConfiguration;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntPredicate;

/**
 * Encapsulates a timed node in the sampling stack.
 */
public abstract class AbstractNode {

    protected static final int MAX_STACK_DEPTH = RuntimeConfiguration.INSTANCE.getInteger("maxStackDepth", 300);

    /** A map of the nodes children */
    private final Map<StackTraceNode.Description, StackTraceNode> children = new ConcurrentHashMap<>();

    /** The accumulated sample time for this node, measured in microseconds */
    // Integer key = the window (effectively System.currentTimeMillis() / 60_000)
    // LongAdder value = accumulated time in microseconds
    private final Map<Integer, LongAdder> times = new ConcurrentHashMap<>();

    /**
     * Gets the time accumulator for a given window
     *
     * @param window the window
     * @return the accumulator
     */
    protected LongAdder getTimeAccumulator(int window) {
        LongAdder adder = this.times.get(window); // fast path
        if (adder != null) {
            return adder;
        }
        return this.times.computeIfAbsent(window, k -> new LongAdder());
    }

    /**
     * Gets the time windows that have been logged for this node.
     *
     * @return the time windows
     */
    public Set<Integer> getTimeWindows() {
        return this.times.keySet();
    }

    /**
     * Removes time windows from this node if they pass the given {@code predicate} test.
     *
     * @param predicate the predicate
     * @return true if any time windows were removed
     */
    public boolean removeTimeWindows(IntPredicate predicate) {
        return this.times.keySet().removeIf(predicate::test);
    }

    /**
     * Gets the total time logged for this node, in all time windows.
     *
     * @return the total time
     */
    public long getTotalTime() {
        long total = 0;
        for (LongAdder time : this.times.values()) {
            total += time.sum();
        }
        return total;
    }

    /**
     * Gets the encoded total sample times logged for this node in milliseconds.
     *
     * @return the total times
     */
    public double[] encodeTimesForProto(ProtoTimeEncoder encoder) {
        return encoder.encode(this.times);
    }

    public Collection<StackTraceNode> getChildren() {
        return this.children.values();
    }

    protected StackTraceNode resolveChild(StackTraceNode.Description description) {
        StackTraceNode result = this.children.get(description); // fast path
        if (result != null) {
            return result;
        }
        return this.children.computeIfAbsent(description, StackTraceNode::new);
    }

    /**
     * Merge {@code other} into {@code this}.
     *
     * @param other the other node
     */
    public void merge(AbstractNode other) {
        other.times.forEach((key, value) -> getTimeAccumulator(key).add(value.longValue()));
        for (Map.Entry<StackTraceNode.Description, StackTraceNode> child : other.children.entrySet()) {
            resolveChild(child.getKey()).merge(child.getValue());
        }
    }

}
