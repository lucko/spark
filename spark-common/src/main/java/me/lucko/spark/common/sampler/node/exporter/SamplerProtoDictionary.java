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

package me.lucko.spark.common.sampler.node.exporter;

import me.lucko.spark.common.util.IndexedSetBuilder;
import me.lucko.spark.proto.SparkSamplerProtos;

/**
 * A dictionary for storing and indexing strings used in the sampler protobuf messages.
 *
 * <p>Strings are repeated throughout the data, so 'interning' them in a dictionary saves space & improves compression.</p>
 */
public class SamplerProtoDictionary {

    private final IndexedSetBuilder<String> sources = new IndexedSetBuilder<>();
    private final IndexedSetBuilder<String> classNames = new IndexedSetBuilder<>();
    private final IndexedSetBuilder<String> methodNames = new IndexedSetBuilder<>();
    private final IndexedSetBuilder<String> methodDescriptions = new IndexedSetBuilder<>();

    public int sourceId(String source) {
        return this.sources.add(source);
    }

    public int classNameId(String className) {
        return this.classNames.add(className);
    }

    public int methodNameId(String methodName) {
        return this.methodNames.add(methodName);
    }

    public int methodDescriptionId(String methodDescription) {
        return this.methodDescriptions.add(methodDescription);
    }

    public SparkSamplerProtos.SamplerDataDictionary toProto() {
        return SparkSamplerProtos.SamplerDataDictionary.newBuilder()
                .addAllSources(this.sources.build())
                .addAllClassNames(this.classNames.build())
                .addAllMethodNames(this.methodNames.build())
                .addAllMethodDescriptions(this.methodDescriptions.build())
                .build();
    }

    // convenience methods for building proto messages

    public SparkSamplerProtos.StackTraceNode.Builder buildStackTraceNode(String className, String methodName) {
        return SparkSamplerProtos.StackTraceNode.newBuilder()
                .setClassNameId(classNameId(className))
                .setMethodNameId(methodNameId(methodName));
    }

    public SparkSamplerProtos.StackTraceNode.Builder buildStackTraceNode(String className, String methodName, String methodDescription) {
        return SparkSamplerProtos.StackTraceNode.newBuilder()
                .setClassNameId(classNameId(className))
                .setMethodNameId(methodNameId(methodName))
                .setHasMethodDescription(true)
                .setMethodDescriptionId(methodDescriptionId(methodDescription));
    }

    public SparkSamplerProtos.SourceMap.ClassEntry buildClassSourceEntry(String source, String className) {
        return SparkSamplerProtos.SourceMap.ClassEntry.newBuilder()
                .setSourceId(sourceId(source))
                .setClassNameId(classNameId(className))
                .build();
    }

    public SparkSamplerProtos.SourceMap.MethodCallEntry buildMethodCallEntry(String source, String className, String methodName, String methodDescriptor) {
        return SparkSamplerProtos.SourceMap.MethodCallEntry.newBuilder()
                .setSourceId(sourceId(source))
                .setClassNameId(classNameId(className))
                .setMethodNameId(methodNameId(methodName))
                .setMethodDescriptionId(methodDescriptionId(methodDescriptor))
                .build();
    }

    public SparkSamplerProtos.SourceMap.MethodCallByLineEntry buildMethodCallByLineEntry(String source, String className, int lineNumber) {
        return SparkSamplerProtos.SourceMap.MethodCallByLineEntry.newBuilder()
                .setSourceId(sourceId(source))
                .setClassNameId(classNameId(className))
                .setLineNumber(lineNumber)
                .build();
    }

}
