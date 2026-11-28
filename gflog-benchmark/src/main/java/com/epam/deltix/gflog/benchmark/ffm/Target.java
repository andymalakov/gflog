package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.core.util.Util;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static com.epam.deltix.gflog.benchmark.util.UnsafeAccess.UNSAFE;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_SHORT_UNALIGNED;

/**
 * Store side of the formatting code. Each implementation is one way to write into heap or native memory.
 */
interface Target {

    void putByte(int index, byte value);

    void putShort(int index, short value);

    /**
     * U: base array (null for native) + address, with the bounds check of UnsafeBuffer.
     * The base must be typed byte[] like in UnsafeBuffer: with an Object base C2 assumes the store may alias any field.
     */
    final class UnsafeTarget implements Target {

        private final byte[] base;
        private final long address;
        private final int capacity;

        UnsafeTarget(final byte[] base, final long address, final int capacity) {
            this.base = base;
            this.address = address;
            this.capacity = capacity;
        }

        @Override
        public void putByte(final int index, final byte value) {
            if (Util.BOUNDS_CHECK_ENABLED) {
                Util.verifyBounds(index, capacity);
            }

            UNSAFE.putByte(base, address + index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            if (Util.BOUNDS_CHECK_ENABLED) {
                Util.verifyBounds(index, Util.SIZE_OF_SHORT, capacity);
            }

            UNSAFE.putShort(base, address + index, value);
        }

    }

    /**
     * F: segment in a final instance field.
     */
    final class SegmentTarget implements Target {

        private final MemorySegment segment;

        SegmentTarget(final MemorySegment segment) {
            this.segment = segment;
        }

        @Override
        public void putByte(final int index, final byte value) {
            segment.set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            segment.set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * F2 (heap): F with a class per memory kind, so the segment call site only ever sees heap segments.
     */
    final class HeapSegmentTarget implements Target {

        private final MemorySegment segment;

        HeapSegmentTarget(final byte[] array) {
            this.segment = MemorySegment.ofArray(array);
        }

        @Override
        public void putByte(final int index, final byte value) {
            segment.set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            segment.set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * F2 (native): F with a class per memory kind, so the segment call site only ever sees native segments.
     */
    final class NativeSegmentTarget implements Target {

        private final MemorySegment segment;

        NativeSegmentTarget(final MemorySegment segment) {
            if (!segment.isNative()) {
                throw new IllegalArgumentException("not native: " + segment);
            }

            this.segment = segment;
        }

        @Override
        public void putByte(final int index, final byte value) {
            segment.set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            segment.set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * P (heap): segment rebuilt on every access, as HeapMemorySegmentBuffer in Agrona PR 369.
     */
    final class HeapRebuiltTarget implements Target {

        private final byte[] array;

        HeapRebuiltTarget(final byte[] array) {
            this.array = array;
        }

        private MemorySegment segment() {
            return MemorySegment.ofArray(array);
        }

        @Override
        public void putByte(final int index, final byte value) {
            segment().set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            segment().set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * P (native): segment rebuilt on every access, as the off-heap buffer in Agrona PR 369.
     */
    final class NativeRebuiltTarget implements Target {

        private final long address;
        private final int capacity;

        NativeRebuiltTarget(final long address, final int capacity) {
            this.address = address;
            this.capacity = capacity;
        }

        private MemorySegment segment() {
            return MemorySegment.ofAddress(address).reinterpret(capacity);
        }

        @Override
        public void putByte(final int index, final byte value) {
            segment().set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            segment().set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * S (heap): static final segment over a static array.
     */
    final class StaticHeapTarget implements Target {

        static final byte[] ARRAY = new byte[FfmFormattingBenchmark.CAPACITY];
        static final MemorySegment SEGMENT = MemorySegment.ofArray(ARRAY);

        @Override
        public void putByte(final int index, final byte value) {
            SEGMENT.set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            SEGMENT.set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * S (native): static final native segment.
     */
    final class StaticNativeTarget implements Target {

        static final MemorySegment SEGMENT = FfmSupport.allocateNative(FfmFormattingBenchmark.CAPACITY);

        @Override
        public void putByte(final int index, final byte value) {
            SEGMENT.set(JAVA_BYTE, index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            SEGMENT.set(JAVA_SHORT_UNALIGNED, index, value);
        }

    }

    /**
     * V (heap): MethodHandles.byteArrayViewVarHandle in native order.
     */
    final class ArrayViewTarget implements Target {

        private static final VarHandle SHORT = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.nativeOrder());

        private final byte[] array;

        ArrayViewTarget(final byte[] array) {
            this.array = array;
        }

        @Override
        public void putByte(final int index, final byte value) {
            array[index] = value;
        }

        @Override
        public void putShort(final int index, final short value) {
            SHORT.set(array, index, value);
        }

    }

    /**
     * V (heap or native): MethodHandles.byteBufferViewVarHandle in native order.
     * A buffer from MemorySegment.asByteBuffer() carries the segment's session, one from allocateDirect() does not.
     */
    final class BufferViewTarget implements Target {

        private static final VarHandle SHORT = MethodHandles.byteBufferViewVarHandle(short[].class, ByteOrder.nativeOrder());

        private final ByteBuffer buffer;

        BufferViewTarget(final ByteBuffer buffer) {
            this.buffer = buffer;
        }

        @Override
        public void putByte(final int index, final byte value) {
            buffer.put(index, value);
        }

        @Override
        public void putShort(final int index, final short value) {
            SHORT.set(buffer, index, value);
        }

    }

    /**
     * J: plain byte stores, left to C2 MergeStores (little endian only).
     */
    final class PlainArrayTarget implements Target {

        private final byte[] array;

        PlainArrayTarget(final byte[] array) {
            this.array = array;
        }

        @Override
        public void putByte(final int index, final byte value) {
            array[index] = value;
        }

        @Override
        public void putShort(final int index, final short value) {
            array[index] = (byte) value;
            array[index + 1] = (byte) (value >> 8);
        }

    }

}
