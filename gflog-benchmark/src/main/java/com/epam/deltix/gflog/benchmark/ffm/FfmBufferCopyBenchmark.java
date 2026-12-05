package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.core.util.MutableBuffer;
import com.epam.deltix.gflog.core.util.SegmentBuffer;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;

/**
 * Buffer to buffer copies into native memory as the layouts do them: U is the Unsafe reference, S is SegmentBuffer.
 * The mixed variants alternate a heap and a native source at the same call site, like the thread name and the message.
 */
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FfmBufferCopyBenchmark {

    private static final int CAPACITY = 1024;

    @Param({"20", "64"})
    public int size;

    private final UnsafeBuffer dstU = UnsafeBuffer.allocateDirect(CAPACITY);
    private final UnsafeBuffer directU = UnsafeBuffer.allocateDirect(CAPACITY);
    private final UnsafeBuffer heapU = UnsafeBuffer.allocateHeap(CAPACITY);

    private final SegmentBuffer dstS = SegmentBuffer.allocateDirect(CAPACITY);
    private final SegmentBuffer directS = SegmentBuffer.allocateDirect(CAPACITY);
    private final SegmentBuffer heapS = SegmentBuffer.allocateHeap(CAPACITY);
    private final byte[] array = new byte[CAPACITY];

    private boolean flip;

    @Benchmark
    public void directU() {
        copy(dstU, directU, size);
    }

    @Benchmark
    public void directS() {
        copy(dstS, directS, size);
    }

    @Benchmark
    public void arrayU() {
        dstU.putBytes(0, array, 0, size);
    }

    @Benchmark
    public void arrayS() {
        dstS.putBytes(0, array, 0, size);
    }

    @Benchmark
    public void mixedU() {
        flip = !flip;
        copy(dstU, flip ? directU : heapU, size);
    }

    @Benchmark
    public void mixedS() {
        flip = !flip;
        copy(dstS, flip ? directS : heapS, size);
    }

    private static void copy(final MutableBuffer dst, final MutableBuffer src, final int size) {
        dst.putBytes(0, src, 0, size);
    }

    private static void copy(final UnsafeBuffer dst, final UnsafeBuffer src, final int size) {
        dst.putBytes(0, src, 0, size);
    }

}
