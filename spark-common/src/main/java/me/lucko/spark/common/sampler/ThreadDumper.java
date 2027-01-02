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

package me.lucko.spark.common.sampler;

import me.lucko.spark.common.util.ThreadFinder;
import me.lucko.spark.proto.SparkSamplerProtos.SamplerMetadata;

import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Uses the {@link ThreadMXBean} to generate {@link ThreadInfo} instances for the threads being
 * sampled.
 */
public interface ThreadDumper {

    /**
     * Generates {@link ThreadInfo} data for the sampled threads.
     *
     * @param threadBean the thread bean instance to obtain the data from
     * @return an array of generated thread info instances
     */
    ThreadInfo[] dumpThreads(ThreadMXBean threadBean);

    /**
     * Gets if the given thread should be included in the output.
     *
     * @param threadId the java thread id ({@link Thread#getId()}), or 0 if it isn't a java thread
     * @param threadName the thread name
     * @return if the thread should be included
     */
    boolean isThreadIncluded(long threadId, String threadName);

    /**
     * Gets the async-profiler arguments which filter the threads it samples.
     *
     * <p>Some modes ignore these, so the output still needs to be checked with
     * {@link #isThreadIncluded(long, String)}.</p>
     */
    default List<String> getAsyncProfilerArguments() {
        return Collections.emptyList();
    }

    /**
     * Gets the threads to add to async-profiler's thread filter once it has started.
     */
    default Collection<Thread> getAsyncProfilerThreads() {
        return Collections.emptyList();
    }

    /**
     * Gets metadata about the thread dumper instance.
     */
    SamplerMetadata.ThreadDumper getMetadata();

    /**
     * Creates a new {@link ThreadDumper} by parsing the given config setting.
     *
     * @param setting the config setting
     * @return the thread dumper, or null to use the default
     */
    static ThreadDumper parseConfigSetting(String setting) {
        switch (setting) {
            case "default":
                return null;
            case "all":
                return ALL;
            default:
                Set<String> threadNames = Arrays.stream(setting.split(","))
                        .map(String::trim)
                        .filter(name -> !name.isEmpty())
                        .collect(Collectors.toSet());
                return threadNames.isEmpty() ? null : new ThreadDumper.Wildcard(threadNames);
        }
    }

    /**
     * Implementation of {@link ThreadDumper} that generates data for all threads.
     */
    ThreadDumper ALL = new ThreadDumper() {
        @Override
        public ThreadInfo[] dumpThreads(final ThreadMXBean threadBean) {
            return threadBean.dumpAllThreads(false, false);
        }

        @Override
        public boolean isThreadIncluded(long threadId, String threadName) {
            return true;
        }

        @Override
        public SamplerMetadata.ThreadDumper getMetadata() {
            return SamplerMetadata.ThreadDumper.newBuilder()
                    .setType(SamplerMetadata.ThreadDumper.Type.ALL)
                    .build();
        }
    };

    /**
     * Utility to cache the creation of a {@link ThreadDumper} targeting
     * the game (server/client) thread.
     */
    final class GameThread implements Supplier<ThreadDumper> {
        private Supplier<Thread> threadSupplier;
        private Specific dumper = null;

        public GameThread() {

        }

        public GameThread(Supplier<Thread> threadSupplier) {
            this.threadSupplier = threadSupplier;
        }

        @Override
        public ThreadDumper get() {
            if (this.dumper == null) {
                setThread(this.threadSupplier.get());
                this.threadSupplier = null;
            }

            return Objects.requireNonNull(this.dumper, "dumper");
        }

        public void setThread(Thread thread) {
            this.dumper = new Specific(thread);
        }
    }

    /**
     * Implementation of {@link ThreadDumper} that generates data for a specific thread.
     */
    final class Specific implements ThreadDumper {
        private final Thread thread;

        public Specific(Thread thread) {
            this.thread = thread;
        }

        @Override
        public boolean isThreadIncluded(long threadId, String threadName) {
            return threadId == this.thread.getId() || threadName.equalsIgnoreCase(this.thread.getName());
        }

        @Override
        public List<String> getAsyncProfilerArguments() {
            return Collections.singletonList("filter");
        }

        @Override
        public Collection<Thread> getAsyncProfilerThreads() {
            return Collections.singleton(this.thread);
        }

        @Override
        public ThreadInfo[] dumpThreads(ThreadMXBean threadBean) {
            return new ThreadInfo[]{threadBean.getThreadInfo(this.thread.getId(), Integer.MAX_VALUE)};
        }

        @Override
        public SamplerMetadata.ThreadDumper getMetadata() {
            return SamplerMetadata.ThreadDumper.newBuilder()
                    .setType(SamplerMetadata.ThreadDumper.Type.SPECIFIC)
                    .addIds(this.thread.getId())
                    .build();
        }
    }

    /**
     * Abstract implementation of {@link ThreadDumper} that generates data for threads with a matching name.
     */
    abstract class ByName implements ThreadDumper {
        private final ThreadFinder threadFinder = new ThreadFinder();

        // thread name -> included
        private final Map<String, Boolean> cache = new ConcurrentHashMap<>();

        protected abstract boolean matches(String threadName);

        @Override
        public boolean isThreadIncluded(long threadId, String threadName) {
            return this.cache.computeIfAbsent(threadName, this::matches);
        }

        @Override
        public ThreadInfo[] dumpThreads(ThreadMXBean threadBean) {
            long[] ids = this.threadFinder.getThreads()
                    .filter(thread -> isThreadIncluded(thread.getId(), thread.getName()))
                    .mapToLong(Thread::getId)
                    .toArray();

            return Arrays.stream(threadBean.getThreadInfo(ids, Integer.MAX_VALUE))
                    .filter(Objects::nonNull) // threads which have since died
                    .toArray(ThreadInfo[]::new);
        }
    }

    /**
     * Implementation of {@link ThreadDumper} that generates data for threads with the given names.
     *
     * <p>Names can start and/or end with {@code *}, the same as async-profiler's {@code ithread} option.</p>
     */
    final class Wildcard extends ByName {
        private final Set<String> names;
        private final List<Pattern> patterns;

        public Wildcard(Set<String> names) {
            if (names.isEmpty() || names.contains("")) {
                throw new IllegalArgumentException("Empty thread name");
            }
            this.names = matchCase(names);
            this.patterns = this.names.stream().map(Wildcard::toPattern).collect(Collectors.toList());
        }

        /** Corrects the case of any names which belong to a running thread, as async-profiler is case-sensitive. */
        private static Set<String> matchCase(Set<String> names) {
            List<String> runningThreads = new ThreadFinder().getThreads().map(Thread::getName).collect(Collectors.toList());

            Set<String> result = new HashSet<>();
            for (String name : names) {
                List<String> matches = runningThreads.stream().filter(name::equalsIgnoreCase).collect(Collectors.toList());
                if (matches.isEmpty()) {
                    result.add(name);
                } else {
                    result.addAll(matches);
                }
            }
            return result;
        }

        private static Pattern toPattern(String name) {
            boolean anyPrefix = name.startsWith("*");
            String text = anyPrefix ? name.substring(1) : name;

            boolean anySuffix = text.endsWith("*");
            text = anySuffix ? text.substring(0, text.length() - 1) : text;

            return Pattern.compile((anyPrefix ? ".*" : "") + Pattern.quote(text) + (anySuffix ? ".*" : ""), Pattern.DOTALL);
        }

        private static String toAsyncProfilerArgument(String name) {
            // a comma would start a new async-profiler argument, so use a wildcard from there onwards
            int comma = name.indexOf(',');
            return "ithread=" + (comma == -1 ? name : name.substring(0, comma) + "*");
        }

        @Override
        protected boolean matches(String threadName) {
            return this.patterns.stream().anyMatch(pattern -> pattern.matcher(threadName).matches());
        }

        @Override
        public List<String> getAsyncProfilerArguments() {
            return this.names.stream().map(Wildcard::toAsyncProfilerArgument).collect(Collectors.toList());
        }

        @Override
        public SamplerMetadata.ThreadDumper getMetadata() {
            return SamplerMetadata.ThreadDumper.newBuilder()
                    .setType(SamplerMetadata.ThreadDumper.Type.WILDCARD)
                    .addAllPatterns(this.names)
                    .build();
        }
    }

    /**
     * Implementation of {@link ThreadDumper} that generates data for a regex matched set of threads.
     */
    final class Regex extends ByName {
        private final List<Pattern> patterns;

        public Regex(Set<String> patterns) {
            this.patterns = patterns.stream()
                    .map(regex -> Pattern.compile(regex, Pattern.CASE_INSENSITIVE))
                    .collect(Collectors.toList());
        }

        @Override
        protected boolean matches(String threadName) {
            return this.patterns.stream().anyMatch(pattern -> pattern.matcher(threadName).matches());
        }

        @Override
        public SamplerMetadata.ThreadDumper getMetadata() {
            return SamplerMetadata.ThreadDumper.newBuilder()
                    .setType(SamplerMetadata.ThreadDumper.Type.REGEX)
                    .addAllPatterns(this.patterns.stream().map(Pattern::pattern).collect(Collectors.toList()))
                    .build();
        }
    }

}
