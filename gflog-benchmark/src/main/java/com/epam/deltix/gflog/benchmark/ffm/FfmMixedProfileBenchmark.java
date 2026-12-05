package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.benchmark.ffm.Tables.ArrayTables;
import com.epam.deltix.gflog.benchmark.ffm.Tables.SegmentTables;
import com.epam.deltix.gflog.benchmark.ffm.Tables.UnsafeTables;
import com.epam.deltix.gflog.benchmark.ffm.Target.ArrayViewTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.BufferViewTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.HeapRebuiltTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.HeapSegmentTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.NativeRebuiltTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.NativeSegmentTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.SegmentTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.UnsafeTarget;
import com.epam.deltix.gflog.benchmark.util.UnsafeAccess;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.BenchmarkParams;

import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeUnit;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_SHORT_UNALIGNED;

/**
 * Formatting into native memory after the same code was warmed with native only (profile = direct)
 * or with heap and native targets alternating (profile = mixed), like gflog's consumer path.
 * <p>
 * The trial setup warms only the variant of the running benchmark, so other variants do not pollute its profile.
 * F2 is F with separate final classes for heap and native segments; G is F2 with a global-scope native segment.
 * H measures F after heap segments were used by unrelated code; A is F with heap written by a byte[] view VarHandle.
 * Vb is V with ByteBuffer.allocate() and ByteBuffer.allocateDirect() buffers.
 * U is the Unsafe reference through Target/Tables, like Usink in FfmFormattingBenchmark.
 */
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 2, jvmArgsAppend = "--enable-native-access=ALL-UNNAMED")
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FfmMixedProfileBenchmark {

    private static final int CAPACITY = FfmFormattingBenchmark.CAPACITY;
    private static final int WARMUP_CALLS = 1_000_000;

    @Param({"direct", "mixed"})
    public String profile;

    private final int[] ints = FfmSupport.uint8DigitValues();
    private final long[] timestamps = FfmSupport.timestamps();

    private int index;
    private int offset = 3;

    private final MemorySegment directPMemory = FfmSupport.allocateNative(CAPACITY);
    private final MemorySegment directVMemory = FfmSupport.allocateNative(CAPACITY);

    // keeps Arena.ofAuto() memory reachable while only its address is used
    private final MemorySegment directUMemory = FfmSupport.allocateNative(CAPACITY);
    private final Target heapU = new UnsafeTarget(new byte[CAPACITY], UnsafeAccess.ARRAY_BYTE_BASE_OFFSET, CAPACITY);
    private final Target directU = new UnsafeTarget(null, directUMemory.address(), CAPACITY);

    private final Target heapF = new SegmentTarget(MemorySegment.ofArray(new byte[CAPACITY]));
    private final Target directF = new SegmentTarget(FfmSupport.allocateNative(CAPACITY));

    private final Target heapF2 = new HeapSegmentTarget(new byte[CAPACITY]);
    private final Target directF2 = new NativeSegmentTarget(FfmSupport.allocateNative(CAPACITY));

    private final MemorySegment directGMemory = FfmSupport.allocateNative(CAPACITY);
    private final Target heapG = new HeapSegmentTarget(new byte[CAPACITY]);
    private final Target directG = new NativeSegmentTarget(FfmSupport.globalView(directGMemory));

    private final MemorySegment heapH = MemorySegment.ofArray(new byte[CAPACITY]);
    private final Target directH = new SegmentTarget(FfmSupport.allocateNative(CAPACITY));

    private final Target heapA = new ArrayViewTarget(new byte[CAPACITY]);
    private final Target directA = new SegmentTarget(FfmSupport.allocateNative(CAPACITY));

    private final Target heapVb = new BufferViewTarget(ByteBuffer.allocate(CAPACITY));
    private final Target directVb = new BufferViewTarget(UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT).byteBuffer());

    private final Target heapP = new HeapRebuiltTarget(new byte[CAPACITY]);
    private final Target directP = new NativeRebuiltTarget(directPMemory.address(), CAPACITY);

    private final Target heapV = new BufferViewTarget(ByteBuffer.allocate(CAPACITY));
    private final Target directV = new BufferViewTarget(directVMemory.asByteBuffer());

    @Setup(Level.Trial)
    public void warmup(final BenchmarkParams params) {
        final String benchmark = params.getBenchmark();
        final char variant = benchmark.charAt(benchmark.length() - 1);
        final boolean mixed = "mixed".equals(profile);

        for (int i = 0; i < WARMUP_CALLS; i++) {
            final boolean heap = mixed && (i & 1) == 0;

            switch (variant) {
                case 'U':
                    warmup(UnsafeTables.INSTANCE, heap ? heapU : directU);
                    break;
                case 'F':
                    warmup(SegmentTables.INSTANCE, heap ? heapF : directF);
                    break;
                case '2':
                    warmup(SegmentTables.INSTANCE, heap ? heapF2 : directF2);
                    break;
                case 'G':
                    warmup(SegmentTables.INSTANCE, heap ? heapG : directG);
                    break;
                case 'H':
                    if (heap) {
                        warmupUnrelated(heapH);
                    } else {
                        warmup(SegmentTables.INSTANCE, directH);
                    }
                    break;
                case 'A':
                    warmup(SegmentTables.INSTANCE, heap ? heapA : directA);
                    break;
                case 'b':
                    warmup(ArrayTables.INSTANCE, heap ? heapVb : directVb);
                    break;
                case 'P':
                    warmup(SegmentTables.INSTANCE, heap ? heapP : directP);
                    break;
                case 'V':
                    warmup(ArrayTables.INSTANCE, heap ? heapV : directV);
                    break;
                default:
                    throw new IllegalArgumentException("unknown variant: " + benchmark);
            }
        }
    }

    private void warmup(final Tables tables, final Target target) {
        TargetFormatting.formatUInt8Digits(nextInt(), tables, target, offset);
        TargetFormatting.formatTimestamp(nextTimestamp(), tables, target, offset);
    }

    // heap segment stores that share nothing with TargetFormatting or the measured target except the JDK code
    private void warmupUnrelated(final MemorySegment segment) {
        final int value = nextInt();
        segment.set(JAVA_SHORT_UNALIGNED, value & 127, (short) value);
        segment.set(JAVA_BYTE, value & 255, (byte) value);
    }

    private int nextInt() {
        return ints[index++ & FfmSupport.VALUES_MASK];
    }

    private long nextTimestamp() {
        return timestamps[index++ & FfmSupport.VALUES_MASK];
    }

    @Benchmark
    public int int8U() {
        return TargetFormatting.formatUInt8Digits(nextInt(), UnsafeTables.INSTANCE, directU, offset);
    }

    @Benchmark
    public int int8F() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directF, offset);
    }

    @Benchmark
    public int int8F2() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directF2, offset);
    }

    @Benchmark
    public int int8G() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directG, offset);
    }

    @Benchmark
    public int int8H() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directH, offset);
    }

    @Benchmark
    public int int8A() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directA, offset);
    }

    @Benchmark
    public int int8Vb() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, directVb, offset);
    }

    @Benchmark
    public int int8P() {
        return TargetFormatting.formatUInt8Digits(nextInt(), SegmentTables.INSTANCE, directP, offset);
    }

    @Benchmark
    public int int8V() {
        return TargetFormatting.formatUInt8Digits(nextInt(), ArrayTables.INSTANCE, directV, offset);
    }

    @Benchmark
    public int tsU() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), UnsafeTables.INSTANCE, directU, offset);
    }

    @Benchmark
    public int tsF() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directF, offset);
    }

    @Benchmark
    public int tsF2() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directF2, offset);
    }

    @Benchmark
    public int tsG() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directG, offset);
    }

    @Benchmark
    public int tsH() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directH, offset);
    }

    @Benchmark
    public int tsA() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directA, offset);
    }

    @Benchmark
    public int tsVb() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, directVb, offset);
    }

    @Benchmark
    public int tsP() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), SegmentTables.INSTANCE, directP, offset);
    }

    @Benchmark
    public int tsV() {
        return TargetFormatting.formatTimestamp(nextTimestamp(), ArrayTables.INSTANCE, directV, offset);
    }

}
