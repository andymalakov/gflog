package com.epam.deltix.gflog.core.service;

import com.epam.deltix.gflog.core.util.Buffer;
import com.epam.deltix.gflog.core.util.MutableBuffer;
import com.epam.deltix.gflog.core.util.SegmentBuffer;
import com.epam.deltix.gflog.core.util.Util;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static java.lang.foreign.ValueLayout.JAVA_LONG_UNALIGNED;

// the counters live in padded fields of a class hierarchy, because the JVM lays out superclass fields first
// and keeps them apart, so each counter sits on its own pair of cache lines

abstract class LogBufferPadding0 {

    long p000, p001, p002, p003, p004, p005, p006, p007, p008, p009, p010, p011, p012, p013, p014, p015;

}

abstract class LogBufferTail extends LogBufferPadding0 {

    long tail;

}

abstract class LogBufferPadding1 extends LogBufferTail {

    long p100, p101, p102, p103, p104, p105, p106, p107, p108, p109, p110, p111, p112, p113, p114, p115;

}

abstract class LogBufferHead extends LogBufferPadding1 {

    long head;

}

abstract class LogBufferPadding2 extends LogBufferHead {

    long p200, p201, p202, p203, p204, p205, p206, p207, p208, p209, p210, p211, p212, p213, p214, p215;

}

abstract class LogBufferHeadCache extends LogBufferPadding2 {

    long headCache;

}

abstract class LogBufferPadding3 extends LogBufferHeadCache {

    long p300, p301, p302, p303, p304, p305, p306, p307, p308, p309, p310, p311, p312, p313, p314, p315;

}

final class LogBuffer extends LogBufferPadding3 {

    static final int MIN_CAPACITY = 64 * 1024;
    static final int MAX_CAPACITY = 1024 * 1024 * 1024;

    private static final int MAX_READ_LENGTH = 64 * 1024;
    private static final int INSUFFICIENT_SPACE = -1;

    private static final VarHandle TAIL;
    private static final VarHandle HEAD;
    private static final VarHandle HEAD_CACHE;
    // a byte buffer view costs the JIT fewer nodes per access than a memory segment one
    private static final VarHandle INT = MethodHandles.byteBufferViewVarHandle(int[].class, ByteOrder.nativeOrder());

    static {
        try {
            final MethodHandles.Lookup lookup = MethodHandles.lookup();
            TAIL = lookup.findVarHandle(LogBufferTail.class, "tail", long.class);
            HEAD = lookup.findVarHandle(LogBufferHead.class, "head", long.class);
            HEAD_CACHE = lookup.findVarHandle(LogBufferHeadCache.class, "headCache", long.class);
        } catch (final ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final MemorySegment data;
    private final ByteBuffer bytes;
    private final SegmentBuffer buffer;

    private final int capacity;
    private final int mask;
    private final int maxRecordLength;

    LogBuffer(final int capacity) {
        verify(capacity);

        this.capacity = capacity;
        this.mask = capacity - 1;
        this.maxRecordLength = capacity >>> 3;

        // a direct byte buffer has no memory session, unlike a view of an arena segment, so the accesses and
        // the bulk copies through it skip the session checks
        this.buffer = SegmentBuffer.allocateDirectAligned(capacity, Util.DOUBLE_CACHE_LINE_SIZE);
        this.bytes = buffer.byteBuffer();
        this.data = MemorySegment.ofBuffer(bytes);
    }

    public MutableBuffer buffer() {
        return buffer;
    }

    public int capacity() {
        return capacity;
    }

    public int maxRecordLength() {
        return maxRecordLength;
    }

    public MemorySegment data() {
        return data;
    }

    public ByteBuffer bytes() {
        return bytes;
    }

    // region Producers

    // the rare paths (wrap around, stale head cache, backpressure) live in separate methods,
    // so that the JIT keeps them out of the caller and the inlined fast path stays small

    public int tryClaim(final int length) {
        final int required = Util.align(length, LogRecordEncoder.ALIGNMENT);
        final long head = (long) HEAD_CACHE.getVolatile(this);
        final long tail = (long) TAIL.getVolatile(this);
        final int offset = (int) tail & mask;

        if (required <= capacity - offset && tail + required - head <= capacity && TAIL.compareAndSet(this, tail, tail + required)) {
            return offset;
        }

        return tryClaimSlow(required);
    }

    private int tryClaimSlow(final int required) {
        long head = (long) HEAD_CACHE.getVolatile(this);

        int offset;
        int padding;

        while (true) {
            final long tail = (long) TAIL.getVolatile(this);
            offset = (int) tail & mask;

            final int continuous = capacity - offset;

            padding = (required > continuous) ? continuous : 0;
            final long tailNext = tail + required + padding;

            if (tailNext - head > capacity) {
                head = (long) HEAD.getVolatile(this);

                if (tailNext - head > capacity) {
                    return INSUFFICIENT_SPACE;
                }

                HEAD_CACHE.setRelease(this, head);
            }

            if (TAIL.compareAndSet(this, tail, tailNext)) {
                break;
            }
        }

        if (padding != 0) {
            INT.setRelease(bytes, offset, -padding);
            offset = 0;
        }

        return offset;
    }

    public int claim(final int length, final BackpressureCallback callback) {
        final int required = Util.align(length, LogRecordEncoder.ALIGNMENT);
        final long tail = (long) TAIL.getAndAdd(this, (long) required);
        final int offset = (int) tail & mask;

        if (required <= capacity - offset && tail + required - (long) HEAD_CACHE.getVolatile(this) <= capacity) {
            return offset;
        }

        return claimSlow(tail, required, callback);
    }

    private int claimSlow(final long claimed, final int required, final BackpressureCallback callback) {
        long tail = claimed;

        while (true) {
            final long tailNext = tail + required;

            final int offset = (int) tail & mask;
            final int continuous = capacity - offset;

            long head = (long) HEAD_CACHE.getVolatile(this);

            if (tailNext - head > capacity) {
                head = (long) HEAD.getVolatile(this);

                while (tailNext - head > capacity) {
                    callback.onBackpressure();
                    head = (long) HEAD.getVolatile(this);
                }

                HEAD_CACHE.setRelease(this, head);
            }

            if (required > continuous) {
                INT.setRelease(bytes, offset, -continuous);
                INT.setRelease(bytes, 0, continuous - required);
                tail = (long) TAIL.getAndAdd(this, (long) required);
                continue;
            }

            return offset;
        }
    }

    public void commit(final int offset, final int length) {
        INT.setRelease(bytes, offset, length);
    }

    public void abort(final int offset, final int length) {
        final int padding = Util.align(length, LogRecordEncoder.ALIGNMENT);
        INT.setRelease(bytes, offset, -padding);
    }

    // endregion

    // region Consumer

    public int read(final RecordHandler handler) {
        final long head = (long) HEAD.get(this);

        final int index = (int) head & mask;
        final int limit = Math.min(capacity - index, MAX_READ_LENGTH);

        int read = 0;

        try {
            do {
                final int offset = index + read;
                final int length = (int) INT.getVolatile(bytes, offset);

                if (length == 0) {
                    break;
                }

                if (length < 0) {
                    read += -length;
                    continue;
                }

                read += Util.align(length, LogRecordEncoder.ALIGNMENT);
                handler.onRecord(buffer, offset, length);
            } while (read < limit);
        } finally {
            if (read != 0) {
                // plain stores, because a segment slice to fill would be a new object on every read,
                // the records are aligned, so whole longs cover the read part
                for (int i = index, end = index + read; i < end; i += Long.BYTES) {
                    data.set(JAVA_LONG_UNALIGNED, i, 0L);
                }

                HEAD.setRelease(this, head + read);
            }
        }

        return read;
    }

    public void unblock() {
        final long head = (long) HEAD.get(this);
        HEAD.setRelease(this, head + (1L << 60));
    }

    public boolean isEmpty() {
        final long head = (long) HEAD.get(this);
        final long tail = (long) TAIL.getVolatile(this);

        return tail == head;
    }

    // endregion

    private static void verify(final int capacity) {
        if (capacity < MIN_CAPACITY) {
            throw new IllegalArgumentException("buffer capacity: " + capacity + " is less than min: " + MIN_CAPACITY);
        }

        if (capacity > MAX_CAPACITY) {
            throw new IllegalArgumentException("buffer capacity: " + capacity + " is more than max: " + MAX_CAPACITY);
        }

        if (!Util.isPowerOfTwo(capacity)) {
            throw new IllegalArgumentException("buffer capacity: " + capacity + " is not power of two");
        }
    }

    public interface BackpressureCallback {

        void onBackpressure();

    }

    public interface RecordHandler {

        void onRecord(final Buffer buffer, final int offset, final int length);

    }

}
