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
import com.epam.deltix.gflog.benchmark.ffm.Target.PlainArrayTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.SegmentTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.StaticHeapTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.StaticNativeTarget;
import com.epam.deltix.gflog.benchmark.ffm.Target.UnsafeTarget;
import com.epam.deltix.gflog.core.util.Formatting;
import com.epam.deltix.gflog.core.util.UnsafeBuffer;
import com.epam.deltix.gflog.core.util.Util;

import java.lang.foreign.MemorySegment;
import java.util.Arrays;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;

/**
 * Checks that every Tables/Target combination formats exactly like Formatting. Run with --enable-native-access=ALL-UNNAMED.
 */
public final class FfmSelfCheck {

    private static final int CAPACITY = FfmFormattingBenchmark.CAPACITY;
    private static final int OFFSET = 3;

    private FfmSelfCheck() {
    }

    public static void main(final String[] args) {
        final Tables[] tables = {UnsafeTables.INSTANCE, SegmentTables.INSTANCE, ArrayTables.INSTANCE};

        int checks = 0;

        for (final Tables table : tables) {
            final byte[] array = new byte[CAPACITY];
            checks += check(table, new UnsafeTarget(array, Util.ARRAY_BYTE_BASE_OFFSET, CAPACITY), MemorySegment.ofArray(array));
            checks += check(table, new SegmentTarget(MemorySegment.ofArray(array)), MemorySegment.ofArray(array));
            checks += check(table, new HeapSegmentTarget(array), MemorySegment.ofArray(array));
            checks += check(table, new HeapRebuiltTarget(array), MemorySegment.ofArray(array));
            checks += check(table, new ArrayViewTarget(array), MemorySegment.ofArray(array));
            checks += check(table, new PlainArrayTarget(array), MemorySegment.ofArray(array));
            checks += check(table, new BufferViewTarget(java.nio.ByteBuffer.wrap(array)), MemorySegment.ofArray(array));
            checks += check(table, new StaticHeapTarget(), StaticHeapTarget.SEGMENT);

            final MemorySegment memory = FfmSupport.allocateNative(CAPACITY);
            checks += check(table, new UnsafeTarget(null, memory.address(), CAPACITY), memory);
            checks += check(table, new SegmentTarget(memory), memory);
            checks += check(table, new NativeSegmentTarget(memory), memory);
            checks += check(table, new NativeRebuiltTarget(memory.address(), CAPACITY), memory);
            checks += check(table, new BufferViewTarget(memory.asByteBuffer()), memory);

            final UnsafeBuffer direct = UnsafeBuffer.allocateDirectAligned(CAPACITY, FfmSupport.ALIGNMENT);
            checks += check(table, new BufferViewTarget(direct.byteBuffer()), MemorySegment.ofBuffer(direct.byteBuffer()));
            checks += check(table, new StaticNativeTarget(), StaticNativeTarget.SEGMENT);
        }

        checkCopyAndZero();
        System.out.println("FfmSelfCheck OK: " + checks + " formatting checks");
    }

    private static int check(final Tables tables, final Target target, final MemorySegment memory) {
        final byte[] expected = new byte[CAPACITY];
        final int[] ints = FfmSupport.uint8DigitValues();
        final long[] timestamps = FfmSupport.timestamps();
        final long[] extraTimestamps = {0, 951782400000L, 951868800000L, Formatting.MAX_VALUE_OF_TIMESTAMP - 1}; // 1970, 2000-02-29, 2000-03-01

        int checks = 0;

        for (final int value : ints) {
            final int expectedEnd = Formatting.formatUInt8Digits(value, expected, OFFSET);
            final int actualEnd = TargetFormatting.formatUInt8Digits(value, tables, target, OFFSET);
            verify(tables, target, memory, expected, expectedEnd, actualEnd, "int " + value);
            checks++;
        }

        for (final long[] values : new long[][]{timestamps, extraTimestamps}) {
            for (final long value : values) {
                final int expectedEnd = Formatting.formatTimestamp(value, expected, OFFSET);
                final int actualEnd = TargetFormatting.formatTimestamp(value, tables, target, OFFSET);
                verify(tables, target, memory, expected, expectedEnd, actualEnd, "timestamp " + value);
                checks++;
            }
        }

        return checks;
    }

    private static void verify(final Tables tables, final Target target, final MemorySegment memory,
                               final byte[] expected, final int expectedEnd, final int actualEnd, final String what) {
        final byte[] actual = memory.asSlice(OFFSET, expectedEnd - OFFSET).toArray(JAVA_BYTE);
        final byte[] wanted = Arrays.copyOfRange(expected, OFFSET, expectedEnd);

        if (expectedEnd != actualEnd || !Arrays.equals(wanted, actual)) {
            throw new AssertionError(tables.getClass().getSimpleName() + "/" + target.getClass().getSimpleName() +
                    " " + what + ": expected " + new String(wanted) + " got " + new String(actual));
        }
    }

    private static void checkCopyAndZero() {
        final MemorySegment memory = FfmSupport.allocateNative(1024);
        final byte[] bytes = new byte[512];
        Arrays.fill(bytes, (byte) 7);

        MemorySegment.copy(bytes, 0, MemorySegment.ofAddress(memory.address()).reinterpret(1024), JAVA_BYTE, 1, bytes.length);
        memory.set(JAVA_BYTE, 1, (byte) 0);
        memory.asSlice(2, bytes.length - 1).fill((byte) 0);

        for (int i = 0; i < 1024; i++) {
            if (memory.get(JAVA_BYTE, i) != 0) {
                throw new AssertionError("zero failed at " + i);
            }
        }
    }

}
