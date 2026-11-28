package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.benchmark.ffm.Tables.ArrayTables;
import com.epam.deltix.gflog.benchmark.ffm.Tables.SegmentTables;
import com.epam.deltix.gflog.benchmark.ffm.Tables.UnsafeTables;
import com.epam.deltix.gflog.benchmark.ffm.Target.ArrayViewTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.BufferViewTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.HeapRebuiltTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.NativeRebuiltTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.PlainArrayTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.SegmentTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.StaticHeapTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.StaticNativeTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.UnsafeTarget;
import com.epam.deltix.gflog.core.util.Formatting;
import com.epam.deltix.gflog.core.util.MutableBuffer;
import com.epam.deltix.gflog.core.util.UnsafeBuffer;
import com.epam.deltix.gflog.core.util.Util;
import org.openjdk.jmh.annotations.*;

import java.lang.foreign.MemorySegment;
import java.util.concurrent.TimeUnit;

/**
 * Formatting an 8-digit int and a timestamp into a heap byte[] (Array) and into native memory (Direct).
 * <p>
 * U is the real gflog code; Usink is the same Unsafe access through Target/Tables (checks the harness overhead).
 * Tables: U/Usink use the Unsafe off-heap tables, F/P/S use a static final native segment, Fa/V/J use Java arrays.
 * V writes to a buffer from MemorySegment.asByteBuffer(), Vb to one from ByteBuffer.allocateDirect().
 * Fg is F with a global-scope segment (no liveness check) instead of an Arena.ofAuto() one.
 */
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = "--enable-native-access=ALL-UNNAMED")
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FfmFormattingBenchmark {

    static final int CAPACITY = 256;

    private final int[] ints = FfmSupport.uint8DigitValues();
    private final long[] timestamps = FfmSupport.timestamps();

    private int index;
    private int offset = 3;

    private final byte[] array = new byte[CAPACITY];
    private final Target arrayUsink = new UnsafeTarget(array, Util.ARRAY_BYTE_BASE_OFFSET, CAPACITY);
    private final Target arrayF = new SegmentTarget(MemorySegment.ofArray(array));
    private final Target arrayP = new HeapRebuiltTarget(array);
    private final Target arrayS = new StaticHeapTarget();
    private final Target arrayV = new ArrayViewTarget(array);
    private final Target arrayJ = new PlainArrayTarget(array);

    // keeps Arena.ofAuto() memory reachable while only its address is used
    private final MemorySegment directPMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment directVMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment directFgMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment directUsinkMemory = FfmSupport.allocateNative(CAPACITY);

    private final MutableBuffer directU = UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT);
    private final Target directUsink = new UnsafeTarget(null, directUsinkMemory.address(), CAPACITY);
    private final Target directF = new SegmentTarget(FfmSupport.allocateNative(CAPACITY));
    private final Target directFg = new SegmentTarget(FfmSupport.globalView(directFgMemory));
    private final Target directP = new NativeRebuiltTarget(directPMemory.address(), CAPACITY);
    private final Target directS = new StaticNativeTarget();
    private final Target directV = new BufferViewTarget(directVMemory.asByteBuffer());
    private final Target directVb = new BufferViewTarget(UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT).byteBuffer());

    private int nextInt() {
        return ints[index++ & FfmSupport.VALUES_MASK];
    }

    private long nextTimestamp() {
        return timestamps[index++ & FfmSupport.VALUES_MASK];
    }

    // region 8-digit int into byte[]

    @Benchmark
    public int int8ArrayU() {
        return Formatting.formatUInt8Digits(nextInt(), array, offset);
    }

    @Benchmark
    public int int8ArrayUsink() {
        return TargetFormatting.formatUInt8Digits(nextInt(), UnsafeTables.INSTANCE, arrayUsink, offset);
    }

    @Benchmark
    public int int8ArrayF() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, arrayF, offset);
    }

    @Benchmark
    public int int8ArrayP() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, arrayP, offset);
    }

    @Benchmark
    public int int8ArrayS() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, arrayS, offset);
    }

    @Benchmark
    public int int8ArrayV() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, arrayV, offset);
    }

    @Benchmark
    public int int8ArrayJ() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, arrayJ, offset);
    }

    // endregion

    // region 8-digit int into native memory

    @Benchmark
    public int int8DirectU() {
        return Formatting.formatUInt8Digits(nextInt(), directU, offset);
    }

    @Benchmark
    public int int8DirectUsink() {
        return TargetFormatting.formatUInt8Digits(nextInt(), UnsafeTables.INSTANCE, directUsink, offset);
    }

    @Benchmark
    public int int8DirectF() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directF, offset);
    }

    @Benchmark
    public int int8DirectFa() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, directF, offset);
    }

    @Benchmark
    public int int8DirectFg() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directFg, offset);
    }

    @Benchmark
    public int int8DirectP() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directP, offset);
    }

    @Benchmark
    public int int8DirectS() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directS, offset);
    }

    @Benchmark
    public int int8DirectV() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, directV, offset);
    }

    @Benchmark
    public int int8DirectVb() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, directVb, offset);
    }

    // endregion

    // region timestamp into byte[]

    @Benchmark
    public int tsArrayU() {
        return Formatting.formatTimestamp(nextTimestamp(), array, offset);
    }

    @Benchmark
    public int tsArrayUsink() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), UnsafeTables.INSTANCE, arrayUsink, offset);
    }

    @Benchmark
    public int tsArrayF() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, arrayF, offset);
    }

    @Benchmark
    public int tsArrayP() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, arrayP, offset);
    }

    @Benchmark
    public int tsArrayS() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, arrayS, offset);
    }

    @Benchmark
    public int tsArrayV() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, arrayV, offset);
    }

    @Benchmark
    public int tsArrayJ() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, arrayJ, offset);
    }

    // endregion

    // region timestamp into native memory

    @Benchmark
    public int tsDirectU() {
        return Formatting.formatTimestamp(nextTimestamp(), directU, offset);
    }

    @Benchmark
    public int tsDirectUsink() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), UnsafeTables.INSTANCE, directUsink, offset);
    }

    @Benchmark
    public int tsDirectF() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directF, offset);
    }

    @Benchmark
    public int tsDirectFa() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, directF, offset);
    }

    @Benchmark
    public int tsDirectFg() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directFg, offset);
    }

    @Benchmark
    public int tsDirectP() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directP, offset);
    }

    @Benchmark
    public int tsDirectS() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directS, offset);
    }

    @Benchmark
    public int tsDirectV() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, directV, offset);
    }

    @Benchmark
    public int tsDirectVb() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, directVb, offset);
    }

    // endregion

}
