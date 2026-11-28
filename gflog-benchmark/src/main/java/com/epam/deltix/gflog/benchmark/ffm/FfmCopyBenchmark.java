package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.core.util.UnsafeBuffer;
import org.openjdk.jmh.annotations.*;

import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;

/**
 * Copying byte[] to native memory and native to native memory.
 * <p>
 * U is the real UnsafeBuffer.putBytes (with bounds checks), B is ByteBuffer absolute bulk put on a buffer from
 * MemorySegment.asByteBuffer(), Bb the same on a buffer from ByteBuffer.allocateDirect().
 * Fg is F with global-scope segments (no liveness check) instead of Arena.ofAuto() ones.
 */
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = "--enable-native-access=ALL-UNNAMED")
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FfmCopyBenchmark {

    private static final int CAPACITY = 1024;

    private static final MemorySegment SRC_S = FfmSupport.allocateNative(CAPACITY);
    private static final MemorySegment DST_S = FfmSupport.allocateNative(CAPACITY);

    @Param({"32", "64", "128", "512"})
    public int size;

    private int srcIndex;
    private int dstIndex;

    private final byte[] srcArray = new byte[CAPACITY];

    private final UnsafeBuffer srcU = UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT);
    private final UnsafeBuffer dstU = UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT);

    private final MemorySegment srcF = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment dstF = FfmSupport.allocateNative(CAPACITY);

    private final MemorySegment srcFgMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment dstFgMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment srcFg = FfmSupport.globalView(srcFgMemory);
    private final MemorySegment dstFg = FfmSupport.globalView(dstFgMemory);

    private final MemorySegment srcPMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment dstPMemory = FfmSupport.allocateNative(CAPACITY);
    private final long srcP = srcPMemory.address();
    private final long dstP = dstPMemory.address();

    private final MemorySegment srcBMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment dstBMemory = FfmSupport.allocateNative(CAPACITY);
    private final ByteBuffer srcB = srcBMemory.asByteBuffer();
    private final ByteBuffer dstB = dstBMemory.asByteBuffer();

    private final ByteBuffer srcBb = UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT).byteBuffer();
    private final ByteBuffer dstBb = UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT).byteBuffer();

    {
        for (int i = 0; i < CAPACITY; i++) {
            srcArray[i] = (byte) i;
        }

        srcU.putBytes(0, srcArray);
        MemorySegment.copy(srcArray, 0, srcF, JAVA_BYTE, 0, CAPACITY);
        MemorySegment.copy(srcArray, 0, srcFg, JAVA_BYTE, 0, CAPACITY);
        MemorySegment.copy(srcArray, 0, srcPMemory, JAVA_BYTE, 0, CAPACITY);
        MemorySegment.copy(srcArray, 0, srcBMemory, JAVA_BYTE, 0, CAPACITY);
        MemorySegment.copy(srcArray, 0, SRC_S, JAVA_BYTE, 0, CAPACITY);
        srcBb.put(0, srcArray);
    }

    private static MemorySegment rebuild(final long address) {
        return MemorySegment.ofAddress(address).reinterpret(CAPACITY);
    }

    // region byte[] -> native

    @Benchmark
    public void arrayToDirectU() {
        dstU.putBytes(dstIndex, srcArray, srcIndex, size);
    }

    @Benchmark
    public void arrayToDirectF() {
        MemorySegment.copy(srcArray, srcIndex, dstF, JAVA_BYTE, dstIndex, size);
    }

    @Benchmark
    public void arrayToDirectFg() {
        MemorySegment.copy(srcArray, srcIndex, dstFg, JAVA_BYTE, dstIndex, size);
    }

    @Benchmark
    public void arrayToDirectP() {
        MemorySegment.copy(srcArray, srcIndex, rebuild(dstP), JAVA_BYTE, dstIndex, size);
    }

    @Benchmark
    public void arrayToDirectS() {
        MemorySegment.copy(srcArray, srcIndex, DST_S, JAVA_BYTE, dstIndex, size);
    }

    @Benchmark
    public void arrayToDirectB() {
        dstB.put(dstIndex, srcArray, srcIndex, size);
    }

    @Benchmark
    public void arrayToDirectBb() {
        dstBb.put(dstIndex, srcArray, srcIndex, size);
    }

    // endregion

    // region native -> native

    @Benchmark
    public void directToDirectU() {
        dstU.putBytes(dstIndex, srcU, srcIndex, size);
    }

    @Benchmark
    public void directToDirectF() {
        MemorySegment.copy(srcF, srcIndex, dstF, dstIndex, size);
    }

    @Benchmark
    public void directToDirectFg() {
        MemorySegment.copy(srcFg, srcIndex, dstFg, dstIndex, size);
    }

    @Benchmark
    public void directToDirectP() {
        MemorySegment.copy(rebuild(srcP), srcIndex, rebuild(dstP), dstIndex, size);
    }

    @Benchmark
    public void directToDirectS() {
        MemorySegment.copy(SRC_S, srcIndex, DST_S, dstIndex, size);
    }

    @Benchmark
    public void directToDirectB() {
        dstB.put(dstIndex, srcB, srcIndex, size);
    }

    @Benchmark
    public void directToDirectBb() {
        dstBb.put(dstIndex, srcBb, srcIndex, size);
    }

    // endregion

}
