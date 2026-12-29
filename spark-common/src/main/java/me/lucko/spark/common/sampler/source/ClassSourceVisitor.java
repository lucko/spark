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

package me.lucko.spark.common.sampler.source;

import me.lucko.spark.common.sampler.node.StackTraceNode;
import me.lucko.spark.common.sampler.node.ThreadNode;
import me.lucko.spark.common.sampler.node.exporter.SamplerProtoDictionary;
import me.lucko.spark.common.util.classfinder.ClassFinder;
import me.lucko.spark.proto.SparkSamplerProtos;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * A visitor which scans the {@link StackTraceNode}s (contained in {@link ThreadNode}s)
 * and accumulates class source identifiers using a {@link ClassSourceLookup}.
 */
public interface ClassSourceVisitor {

    static ClassSourceVisitor create(ClassSourceLookup lookup, Supplier<ClassFinder> classFinderSupplier) {
        if (lookup == ClassSourceLookup.NO_OP) {
            return NoOp.INSTANCE; // don't bother!
        }
        return new Impl(lookup, classFinderSupplier.get());
    }

    void visit(ThreadNode node);

    SparkSamplerProtos.SourceMap exportToProto(SamplerProtoDictionary dictionary);

    enum NoOp implements ClassSourceVisitor {
        INSTANCE;

        @Override
        public void visit(ThreadNode node) {

        }

        @Override
        public SparkSamplerProtos.SourceMap exportToProto(SamplerProtoDictionary dictionary) {
            return null;
        }
    }

    class Impl implements ClassSourceVisitor {
        private final ClassSourceLookup lookup;
        private final ClassFinder classFinder;

        private final SourcesMap<String> classSources = new SourcesMap<>();
        private final SourcesMap<ClassSourceLookup.MethodCall> methodSources = new SourcesMap<>();
        private final SourcesMap<ClassSourceLookup.MethodCallByLine> lineSources = new SourcesMap<>();

        Impl(ClassSourceLookup lookup, ClassFinder classFinder) {
            this.lookup = lookup;
            this.classFinder = classFinder;
        }

        @Override
        public void visit(ThreadNode node) {
            Queue<StackTraceNode> queue = new ArrayDeque<>(node.getChildren());
            for (StackTraceNode n = queue.poll(); n != null; n = queue.poll()) {
                visitStackNode(n);
                queue.addAll(n.getChildren());
            }
        }

        private void visitStackNode(StackTraceNode node) {
            this.classSources.computeIfAbsent(
                    node.getClassName(),
                    className -> {
                        Class<?> clazz = this.classFinder.findClass(className);
                        if (clazz == null) {
                            return null;
                        }
                        return this.lookup.identify(clazz);
                    });

            if (!this.lookup.supportsIdentifyingMethodCalls()) {
                return;
            }

            if (node.getMethodDescription() != null) {
                ClassSourceLookup.MethodCall methodCall = new ClassSourceLookup.MethodCall(node.getClassName(), node.getMethodName(), node.getMethodDescription());
                this.methodSources.computeIfAbsent(methodCall, this.lookup::identify);

            } else if (node.getLineNumber() != StackTraceNode.NULL_LINE_NUMBER) {
                ClassSourceLookup.MethodCallByLine methodCall = new ClassSourceLookup.MethodCallByLine(node.getClassName(), node.getMethodName(), node.getLineNumber());
                this.lineSources.computeIfAbsent(methodCall, this.lookup::identify);
            }
        }

        @Override
        public SparkSamplerProtos.SourceMap exportToProto(SamplerProtoDictionary dictionary) {
            SparkSamplerProtos.SourceMap.Builder builder = SparkSamplerProtos.SourceMap.newBuilder();
            this.classSources.forEach((className, source) ->
                    builder.addClasses(dictionary.buildClassSourceEntry(source, className))
            );
            this.methodSources.forEach((methodCall, source) ->
                    builder.addMethodCalls(dictionary.buildMethodCallEntry(source, methodCall.getClassName(), methodCall.getMethodName(), methodCall.getMethodDescriptor()))
            );
            this.lineSources.forEach((methodCall, source) ->
                    builder.addMethodCallsByLine(dictionary.buildMethodCallByLineEntry(source, methodCall.getClassName(), methodCall.getLineNumber()))
            );
            return builder.build();
        }
    }

    final class SourcesMap<T> {
        // <key> --> identifier (plugin name)
        private final Map<T, String> map = new HashMap<>();

        public void computeIfAbsent(T key, ComputeFunction<T> function) {
            if (!this.map.containsKey(key)) {
                try {
                    this.map.put(key, function.compute(key));
                } catch (Throwable e) {
                    this.map.put(key, null);
                }
            }
        }

        public void forEach(BiConsumer<T, String> consumer) {
            this.map.forEach((key, value) -> {
                if (value != null) {
                    consumer.accept(key, value);
                }
            });
        }

        @FunctionalInterface
        public interface ComputeFunction<T> {
            String compute(T key) throws Exception;
        }
    }
}
