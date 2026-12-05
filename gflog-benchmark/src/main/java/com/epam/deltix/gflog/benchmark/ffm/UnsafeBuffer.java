package com.epam.deltix.gflog.benchmark.ffm;

import com.epam.deltix.gflog.benchmark.util.UnsafeAccess;
import com.epam.deltix.gflog.core.util.Util;

import java.nio.ByteBuffer;

import static com.epam.deltix.gflog.benchmark.util.UnsafeAccess.UNSAFE;


/**
 * The Unsafe-based MutableBuffer that gflog-core used before it moved to SegmentBuffer, kept as a reference for the
 * FFM benchmarks. MutableBuffer is sealed now, so this one has the same methods without implementing it and can't be
 * passed to gflog-core code.
 */
public final class UnsafeBuffer {

    private static final long BYTE_BUFFER_HB_FIELD_OFFSET;
    private static final long BYTE_BUFFER_OFFSET_FIELD_OFFSET;
    private static final long BYTE_BUFFER_ADDRESS_FIELD_OFFSET;

    static {
        try {
            BYTE_BUFFER_HB_FIELD_OFFSET = UNSAFE.objectFieldOffset(ByteBuffer.class.getDeclaredField("hb"));
            BYTE_BUFFER_OFFSET_FIELD_OFFSET = UNSAFE.objectFieldOffset(ByteBuffer.class.getDeclaredField("offset"));
            BYTE_BUFFER_ADDRESS_FIELD_OFFSET = UNSAFE.objectFieldOffset(java.nio.Buffer.class.getDeclaredField("address"));
        } catch (final Exception e) {
            throw new Error(e);
        }
    }

    private long addressOffset;
    private int capacity;
    private byte[] byteArray;
    private ByteBuffer byteBuffer;

    public UnsafeBuffer() {
    }

    public UnsafeBuffer(final byte[] buffer) {
        wrap(buffer);
    }

    public UnsafeBuffer(final byte[] buffer, final int offset, final int length) {
        wrap(buffer, offset, length);
    }

    public UnsafeBuffer(final ByteBuffer buffer) {
        wrap(buffer);
    }

    public UnsafeBuffer(final ByteBuffer buffer, final int offset, final int length) {
        wrap(buffer, offset, length);
    }

    public UnsafeBuffer(final UnsafeBuffer buffer) {
        wrap(buffer);
    }

    public UnsafeBuffer(final UnsafeBuffer buffer, final int offset, final int length) {
        wrap(buffer, offset, length);
    }

    public UnsafeBuffer(final long address, final int length) {
        wrap(address, length);
    }

    public void wrap(final byte[] buffer) {
        addressOffset = UnsafeAccess.ARRAY_BYTE_BASE_OFFSET;
        capacity = buffer.length;
        byteArray = buffer;
        byteBuffer = null;
    }

    public void wrap(final byte[] buffer, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(buffer, offset, length);
        }

        addressOffset = UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + offset;
        capacity = length;
        byteArray = buffer;
        byteBuffer = null;
    }

    public void wrap(final ByteBuffer buffer) {
        byteBuffer = buffer;

        if (buffer.isDirect()) {
            byteArray = null;
            addressOffset = address(buffer);
        } else {
            byteArray = array(byteBuffer);
            addressOffset = UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + arrayOffset(byteBuffer);
        }

        capacity = buffer.capacity();
    }

    public void wrap(final ByteBuffer buffer, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(offset, length, buffer.capacity());
        }

        byteBuffer = buffer;

        if (buffer.isDirect()) {
            byteArray = null;
            addressOffset = address(buffer) + offset;
        } else {
            byteArray = array(buffer);
            addressOffset = UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + arrayOffset(buffer) + offset;
        }

        capacity = length;
    }

    public void wrap(final UnsafeBuffer buffer) {
        addressOffset = buffer.address();
        capacity = buffer.capacity();
        byteArray = buffer.byteArray();
        byteBuffer = buffer.byteBuffer();
    }

    public void wrap(final UnsafeBuffer buffer, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(offset, length, buffer.capacity());
        }

        addressOffset = buffer.address() + offset;
        capacity = length;
        byteArray = buffer.byteArray();
        byteBuffer = buffer.byteBuffer();
    }

    public void wrap(final long address, final int length) {
        addressOffset = address;
        capacity = length;
        byteArray = null;
        byteBuffer = null;
    }

    public long address() {
        return addressOffset;
    }

    public byte[] byteArray() {
        return byteArray;
    }

    public ByteBuffer byteBuffer() {
        return byteBuffer;
    }

    public void setMemory(final int index, final int length, final byte value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
        }

        final long indexOffset = addressOffset + index;
        if (0 == (indexOffset & 1) && length > 64) {
            //TODO: check if setMemory uses memset for even addresses
            UNSAFE.putByte(byteArray, indexOffset, value);
            UNSAFE.setMemory(byteArray, indexOffset + 1, length - 1, value);
        } else {
            UNSAFE.setMemory(byteArray, indexOffset, length, value);
        }
    }

    public int capacity() {
        return capacity;
    }

    public long getLong(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_LONG, capacity);
        }

        return UNSAFE.getLong(byteArray, addressOffset + index);
    }

    public void putLong(final int index, final long value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_LONG, capacity);
        }

        UNSAFE.putLong(byteArray, addressOffset + index, value);
    }

    public int getInt(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_INT, capacity);
        }

        return UNSAFE.getInt(byteArray, addressOffset + index);
    }

    public void putInt(final int index, final int value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_INT, capacity);
        }

        UNSAFE.putInt(byteArray, addressOffset + index, value);
    }

    public short getShort(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_SHORT, capacity);
        }

        return UNSAFE.getShort(byteArray, addressOffset + index);
    }

    public void putShort(final int index, final short value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_SHORT, capacity);
        }

        UNSAFE.putShort(byteArray, addressOffset + index, value);
    }

    public byte getByte(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, capacity);
        }

        return UNSAFE.getByte(byteArray, addressOffset + index);
    }

    public void putByte(final int index, final byte value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, capacity);
        }

        UNSAFE.putByte(byteArray, addressOffset + index, value);
    }

    public void getBytes(final int index, final byte[] dst) {
        getBytes(index, dst, 0, dst.length);
    }

    public void getBytes(final int index, final byte[] dst, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(dst, offset, length);
        }

        UNSAFE.copyMemory(byteArray, addressOffset + index, dst, UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + offset, length);
    }

    public void getBytes(final int index, final UnsafeBuffer dstBuffer, final int dstIndex, final int length) {
        dstBuffer.putBytes(dstIndex, this, index, length);
    }

    public void getBytes(final int index, final ByteBuffer dstBuffer, final int length) {
        final int dstOffset = dstBuffer.position();
        getBytes(index, dstBuffer, dstOffset, length);
        dstBuffer.position(dstOffset + length);
    }

    public void getBytes(final int index, final ByteBuffer dstBuffer, final int dstOffset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(dstBuffer, dstOffset, length);
        }

        final byte[] dstByteArray;
        final long dstBaseOffset;
        if (dstBuffer.isDirect()) {
            dstByteArray = null;
            dstBaseOffset = address(dstBuffer);
        } else {
            dstByteArray = array(dstBuffer);
            dstBaseOffset = UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + arrayOffset(dstBuffer);
        }

        UNSAFE.copyMemory(byteArray, addressOffset + index, dstByteArray, dstBaseOffset + dstOffset, length);
    }

    public void putBytes(final int index, final byte[] src) {
        putBytes(index, src, 0, src.length);
    }

    public void putBytes(final int index, final byte[] src, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(src, offset, length);
        }

        UNSAFE.copyMemory(src, UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + offset, byteArray, addressOffset + index, length);
    }

    public void putBytes(final int index, final ByteBuffer srcBuffer, final int length) {
        final int srcIndex = srcBuffer.position();
        putBytes(index, srcBuffer, srcIndex, length);
        srcBuffer.position(srcIndex + length);
    }

    public void putBytes(final int index, final ByteBuffer srcBuffer, final int srcIndex, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(srcBuffer, srcIndex, length);
        }

        final byte[] srcByteArray;
        final long srcBaseOffset;
        if (srcBuffer.isDirect()) {
            srcByteArray = null;
            srcBaseOffset = address(srcBuffer);
        } else {
            srcByteArray = array(srcBuffer);
            srcBaseOffset = UnsafeAccess.ARRAY_BYTE_BASE_OFFSET + arrayOffset(srcBuffer);
        }

        UNSAFE.copyMemory(srcByteArray, srcBaseOffset + srcIndex, byteArray, addressOffset + index, length);
    }

    public void putBytes(final int index, final UnsafeBuffer srcBuffer) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, srcBuffer.capacity(), capacity);
        }

        UNSAFE.copyMemory(
                srcBuffer.byteArray(),
                srcBuffer.address(),
                byteArray,
                addressOffset + index,
                srcBuffer.capacity());
    }

    public void putBytes(final int index, final UnsafeBuffer srcBuffer, final int srcIndex, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(srcIndex, length, srcBuffer.capacity());
        }

        UNSAFE.copyMemory(
                srcBuffer.byteArray(),
                srcBuffer.address() + srcIndex,
                byteArray,
                addressOffset + index,
                length);
    }

    public char getChar(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_CHAR, capacity);
        }

        return UNSAFE.getChar(byteArray, addressOffset + index);
    }

    public void putChar(final int index, final char value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_CHAR, capacity);
        }

        UNSAFE.putChar(byteArray, addressOffset + index, value);
    }

    public static UnsafeBuffer allocateHeap(final int capacity) {
        return new UnsafeBuffer(ByteBuffer.allocate(capacity));
    }

    public static UnsafeBuffer allocateDirect(final int capacity) {
        return new UnsafeBuffer(ByteBuffer.allocateDirect(capacity));
    }

    public static UnsafeBuffer allocateDirectAligned(final int capacity, final int alignment) {
        final ByteBuffer buffer = ByteBuffer.allocateDirect(capacity + alignment);
        final int offset = (alignment - buffer.alignmentOffset(0, alignment)) & (alignment - 1);
        return new UnsafeBuffer(buffer.position(offset).limit(offset + capacity).slice());
    }

    private static long address(final ByteBuffer buffer) {
        return UNSAFE.getLong(buffer, BYTE_BUFFER_ADDRESS_FIELD_OFFSET);
    }

    private static byte[] array(final ByteBuffer buffer) {
        return (byte[]) UNSAFE.getObject(buffer, BYTE_BUFFER_HB_FIELD_OFFSET);
    }

    private static int arrayOffset(final ByteBuffer buffer) {
        return UNSAFE.getInt(buffer, BYTE_BUFFER_OFFSET_FIELD_OFFSET);
    }

}
