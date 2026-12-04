package com.epam.deltix.gflog.benchmark.ffm;

import org.openjdk.jmh.annotations.*;

import java.lang.foreign.MemorySegment;
import java.util.concurrent.TimeUnit;

import static com.epam.deltix.gflog.benchmark.util.UnsafeAccess.UNSAFE;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_LONG_UNALIGNED;

/**
 * Zeroing native memory at a 128-byte aligned (offset = 0) or odd (offset = 1) address.
 * <p>
 * Unsafe.setMemory uses memset only when the address or length is odd, otherwise it stores words in a loop.
 * The *Odd variants zero the first byte separately so the bulk fill starts at an odd address, as LogBuffer.read does.
 */
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = "--enable-native-access=ALL-UNNAMED")
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FfmZeroBenchmark {

    private static final int CAPACITY = 64 * 1024 + FfmSupport.ALIGNMENT;

    @Param({"4096", "65536"})
    public int size;

    @Param({"0", "1"})
    public int offset;

    private final MemorySegment memoryU = FfmSupport.allocateNative(CAPACITY);
    private final long addressU = memoryU.address();

    private final MemorySegment segmentF = FfmSupport.allocateNative(CAPACITY);

    private final MemorySegment memoryFg = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment segmentFg = FfmSupport.globalView(memoryFg);

    private final MemorySegment zeros = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment segmentC = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment segmentL = FfmSupport.allocateNative(CAPACITY);

    private final MemorySegment memoryP = FfmSupport.allocateNative(CAPACITY);
    private final long addressP = memoryP.address();

    private MemorySegment rebuildP() {
        return MemorySegment.ofAddress(addressP).reinterpret(CAPACITY);
    }

    @Benchmark
    public void zeroU() {
        UNSAFE.setMemory(addressU + offset, size, (byte) 0);
    }

    @Benchmark
    public void zeroUOdd() {
        final long address = addressU + offset;
        UNSAFE.putByte(address, (byte) 0);
        UNSAFE.setMemory(address + 1, size - 1, (byte) 0);
    }

    @Benchmark
    public void zeroF() {
        segmentF.asSlice(offset, size).fill((byte) 0);
    }

    @Benchmark
    public void zeroFOdd() {
        segmentF.set(JAVA_BYTE, offset, (byte) 0);
        segmentF.asSlice(offset + 1, size - 1).fill((byte) 0);
    }

    @Benchmark
    public void zeroFgOdd() {
        segmentFg.set(JAVA_BYTE, offset, (byte) 0);
        segmentFg.asSlice(offset + 1, size - 1).fill((byte) 0);
    }

    @Benchmark
    public void zeroCopy() {
        MemorySegment.copy(zeros, 0, segmentC, offset, size);
    }

    @Benchmark
    public void zeroCopyOdd() {
        segmentC.set(JAVA_BYTE, offset, (byte) 0);
        MemorySegment.copy(zeros, 0, segmentC, offset + 1, size - 1);
    }

    @Benchmark
    public void zeroLongs() {
        final int end = offset + size;
        int i = offset;

        for (; i <= end - Long.BYTES; i += Long.BYTES) {
            segmentL.set(JAVA_LONG_UNALIGNED, i, 0L);
        }

        for (; i < end; i++) {
            segmentL.set(JAVA_BYTE, i, (byte) 0);
        }
    }

    @Benchmark
    public void zeroP() {
        rebuildP().asSlice(offset, size).fill((byte) 0);
    }

    @Benchmark
    public void zeroPOdd() {
        rebuildP().set(JAVA_BYTE, offset, (byte) 0);
        rebuildP().asSlice(offset + 1, size - 1).fill((byte) 0);
    }

}
