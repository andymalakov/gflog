package com.epam.deltix.gflog.benchmark.util;

import sun.misc.Unsafe;

import java.lang.reflect.Field;


/**
 * Unsafe for the benchmarks that compare against it, gflog-core does not use it.
 */
public final class UnsafeAccess {

    public static final Unsafe UNSAFE;
    public static final long ARRAY_BYTE_BASE_OFFSET;

    static {
        try {
            final Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);

            UNSAFE = (Unsafe) field.get(null);
            ARRAY_BYTE_BASE_OFFSET = UNSAFE.arrayBaseOffset(byte[].class);
        } catch (final Exception e) {
            throw new Error(e);
        }
    }

    private UnsafeAccess() {
    }

}
