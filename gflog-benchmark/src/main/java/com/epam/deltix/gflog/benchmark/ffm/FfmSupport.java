package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.core.util.Formatting;
import com.epam.deltix.gflog.core.util.Util;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.reflect.Field;
import java.nio.ByteOrder;
import java.util.Random;


final class FfmSupport {

    static final int ALIGNMENT = Util.DOUBLE_CACHE_LINE_SIZE;
    static final int VALUES = 1024;
    static final int VALUES_MASK = VALUES - 1;

    private static final long MIN_TIMESTAMP = 946684800000L; // 2000-01-01
    private static final long MAX_TIMESTAMP = Formatting.MAX_VALUE_OF_TIMESTAMP;

    static {
        if (ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN) {
            throw new IllegalStateException("plain byte store variants assume little endian");
        }
    }

    private FfmSupport() {
    }

    static MemorySegment allocateNative(final int capacity) {
        return Arena.ofAuto().allocate(capacity, ALIGNMENT);
    }

    // global-scope view of owner's memory: no liveness check, so the caller must keep owner reachable
    static MemorySegment globalView(final MemorySegment owner) {
        return MemorySegment.ofAddress(owner.address()).reinterpret(owner.byteSize());
    }

    static int[] uint8DigitValues() {
        final Random random = new Random(42);
        final int[] values = new int[VALUES];

        for (int i = 0; i < VALUES; i++) {
            values[i] = random.nextInt(100_000_000);
        }

        return values;
    }

    static long[] timestamps() {
        final Random random = new Random(43);
        final long[] values = new long[VALUES];

        for (int i = 0; i < VALUES; i++) {
            values[i] = random.nextLong(MIN_TIMESTAMP, MAX_TIMESTAMP);
        }

        return values;
    }

    static Object formattingField(final String name) {
        try {
            final Field field = Formatting.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

}
