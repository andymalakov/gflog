package com.epam.deltix.gflog.core.util;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;


public final class SegmentBuffer implements MutableBuffer {

    // the byte buffer view handles address heap and native memory as base + offset, like Unsafe, so a call site that
    // sees both kinds of memory stays fast, unlike with memory segment accessors
    private static final VarHandle LONG = MethodHandles.byteBufferViewVarHandle(long[].class, ByteOrder.nativeOrder());
    private static final VarHandle INT = MethodHandles.byteBufferViewVarHandle(int[].class, ByteOrder.nativeOrder());
    private static final VarHandle SHORT = MethodHandles.byteBufferViewVarHandle(short[].class, ByteOrder.nativeOrder());
    private static final VarHandle CHAR = MethodHandles.byteBufferViewVarHandle(char[].class, ByteOrder.nativeOrder());

    // for writable heap memory the array is accessed directly, which saves a few dependent loads and checks per access
    private static final VarHandle ARRAY_LONG = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.nativeOrder());
    private static final VarHandle ARRAY_INT = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.nativeOrder());
    private static final VarHandle ARRAY_SHORT = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.nativeOrder());
    private static final VarHandle ARRAY_CHAR = MethodHandles.byteArrayViewVarHandle(char[].class, ByteOrder.nativeOrder());

    private static final ByteBuffer EMPTY = ByteBuffer.allocate(0);

    // the whole wrapped memory, the buffer is the [offset, offset + capacity) part of it,
    // keeping the whole memory lets re-wrapping avoid allocating a slice
    private ByteBuffer memory = EMPTY;
    // the array behind the memory with the same indexes, if the memory is a writable heap one
    private byte[] array;
    // the array or the byte buffer the memory was made for, if any, and where index 0 of it is in the memory
    private Object memorySource;
    private int memorySourceOffset;
    private int offset;
    private int capacity;
    private byte[] byteArray;
    private ByteBuffer byteBuffer;

    public SegmentBuffer() {
    }

    public SegmentBuffer(final byte[] buffer) {
        wrap(buffer);
    }

    public SegmentBuffer(final byte[] buffer, final int offset, final int length) {
        wrap(buffer, offset, length);
    }

    public SegmentBuffer(final ByteBuffer buffer) {
        wrap(buffer);
    }

    public SegmentBuffer(final ByteBuffer buffer, final int offset, final int length) {
        wrap(buffer, offset, length);
    }

    public SegmentBuffer(final Buffer buffer) {
        wrap(buffer);
    }

    public SegmentBuffer(final Buffer buffer, final int offset, final int length) {
        wrap(buffer, offset, length);
    }

    public SegmentBuffer(final MemorySegment segment) {
        wrap(segment);
    }

    @Override
    public void wrap(final byte[] buffer) {
        wrapArray(buffer, 0, buffer.length);
    }

    @Override
    public void wrap(final byte[] buffer, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(buffer, offset, length);
        }

        wrapArray(buffer, offset, length);
    }

    @Override
    public void wrap(final ByteBuffer buffer) {
        wrapBuffer(buffer, 0, buffer.capacity());
    }

    @Override
    public void wrap(final ByteBuffer buffer, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(offset, length, buffer.capacity());
        }

        wrapBuffer(buffer, offset, length);
    }

    @Override
    public void wrap(final Buffer buffer) {
        wrapView(buffer, 0, buffer.capacity());
    }

    @Override
    public void wrap(final Buffer buffer, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(offset, length, buffer.capacity());
        }

        wrapView(buffer, offset, length);
    }

    @Override
    public void wrap(final MemorySegment segment) {
        memory = segment.asByteBuffer();
        array = null;
        memorySource = null;
        memorySourceOffset = 0;
        offset = 0;
        capacity = Math.toIntExact(segment.byteSize());
        byteArray = null;
        byteBuffer = null;
    }

    private void wrapArray(final byte[] array, final int offset, final int length) {
        if (array != memorySource) {
            memory = ByteBuffer.wrap(array);
            this.array = array;
            memorySource = array;
            memorySourceOffset = 0;
            byteArray = array;
            byteBuffer = null;
        }

        this.offset = offset;
        this.capacity = length;
    }

    private void wrapBuffer(final ByteBuffer buffer, final int offset, final int length) {
        if (buffer != memorySource) {
            if (buffer.hasArray()) {
                array = buffer.array();
                memory = ByteBuffer.wrap(array);
                memorySourceOffset = buffer.arrayOffset();
                byteArray = array;
            } else {
                // an own view, so that the position and the limit of the buffer do not matter
                memory = buffer.duplicate().clear();
                array = null;
                memorySourceOffset = 0;
                byteArray = null;
            }

            memorySource = buffer;
            byteBuffer = buffer;
        }

        this.offset = memorySourceOffset + offset;
        this.capacity = length;
    }

    private void wrapView(final Buffer buffer, final int offset, final int length) {
        if (buffer instanceof SegmentBuffer) {
            final SegmentBuffer other = (SegmentBuffer) buffer;

            // the other fields are always set together with the memory, so they are the same for the same memory
            if (other.memory != memory) {
                memory = other.memory;
                array = other.array;
                memorySource = other.memorySource;
                memorySourceOffset = other.memorySourceOffset;
                byteArray = other.byteArray;
                byteBuffer = other.byteBuffer;
            }

            this.offset = other.offset + offset;
        } else {
            memory = buffer.segment().asByteBuffer();
            array = null;
            memorySource = null;
            memorySourceOffset = 0;
            this.offset = offset;
            byteArray = buffer.byteArray();
            byteBuffer = buffer.byteBuffer();
        }

        this.capacity = length;
    }

    @Override
    public MemorySegment segment() {
        return MemorySegment.ofBuffer(memory).asSlice(offset, capacity);
    }

    @Override
    public byte[] byteArray() {
        return byteArray;
    }

    @Override
    public ByteBuffer byteBuffer() {
        return byteBuffer;
    }

    @Override
    public void setMemory(final int index, final int length, final byte value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
        }

        final byte[] array = this.array;
        int position = offset + index;
        final int end = position + length;

        if (array != null) {
            Arrays.fill(array, position, end, value);
            return;
        }

        // plain stores, because a segment slice to fill would be a new object on every call
        final long word = (value & 0xFFL) * 0x0101010101010101L;

        for (; position <= end - Long.BYTES; position += Long.BYTES) {
            LONG.set(memory, position, word);
        }

        for (; position < end; position++) {
            memory.put(position, value);
        }
    }

    @Override
    public int capacity() {
        return capacity;
    }

    @Override
    public long getLong(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_LONG, capacity);
        }

        final byte[] array = this.array;
        return array != null ? (long) ARRAY_LONG.get(array, offset + index) : (long) LONG.get(memory, offset + index);
    }

    @Override
    public void putLong(final int index, final long value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_LONG, capacity);
        }

        final byte[] array = this.array;

        if (array != null) {
            ARRAY_LONG.set(array, offset + index, value);
        } else {
            LONG.set(memory, offset + index, value);
        }
    }

    @Override
    public int getInt(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_INT, capacity);
        }

        final byte[] array = this.array;
        return array != null ? (int) ARRAY_INT.get(array, offset + index) : (int) INT.get(memory, offset + index);
    }

    @Override
    public void putInt(final int index, final int value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_INT, capacity);
        }

        final byte[] array = this.array;

        if (array != null) {
            ARRAY_INT.set(array, offset + index, value);
        } else {
            INT.set(memory, offset + index, value);
        }
    }

    @Override
    public short getShort(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_SHORT, capacity);
        }

        final byte[] array = this.array;
        return array != null ? (short) ARRAY_SHORT.get(array, offset + index) : (short) SHORT.get(memory, offset + index);
    }

    @Override
    public void putShort(final int index, final short value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_SHORT, capacity);
        }

        final byte[] array = this.array;

        if (array != null) {
            ARRAY_SHORT.set(array, offset + index, value);
        } else {
            SHORT.set(memory, offset + index, value);
        }
    }

    @Override
    public byte getByte(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, capacity);
        }

        final byte[] array = this.array;
        return array != null ? array[offset + index] : memory.get(offset + index);
    }

    @Override
    public void putByte(final int index, final byte value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, capacity);
        }

        final byte[] array = this.array;

        if (array != null) {
            array[offset + index] = value;
        } else {
            memory.put(offset + index, value);
        }
    }

    @Override
    public char getChar(final int index) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_CHAR, capacity);
        }

        final byte[] array = this.array;
        return array != null ? (char) ARRAY_CHAR.get(array, offset + index) : (char) CHAR.get(memory, offset + index);
    }

    @Override
    public void putChar(final int index, final char value) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, Util.SIZE_OF_CHAR, capacity);
        }

        final byte[] array = this.array;

        if (array != null) {
            ARRAY_CHAR.set(array, offset + index, value);
        } else {
            CHAR.set(memory, offset + index, value);
        }
    }

    @Override
    public void getBytes(final int index, final byte[] dst) {
        getBytes(index, dst, 0, dst.length);
    }

    @Override
    public void getBytes(final int index, final byte[] dst, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(dst, offset, length);
        }

        if (array != null) {
            System.arraycopy(array, this.offset + index, dst, offset, length);
        } else {
            memory.get(this.offset + index, dst, offset, length);
        }
    }

    @Override
    public void getBytes(final int index, final MutableBuffer dstBuffer, final int dstIndex, final int length) {
        dstBuffer.putBytes(dstIndex, this, index, length);
    }

    @Override
    public void getBytes(final int index, final ByteBuffer dstBuffer, final int length) {
        final int dstOffset = dstBuffer.position();
        getBytes(index, dstBuffer, dstOffset, length);
        dstBuffer.position(dstOffset + length);
    }

    @Override
    public void getBytes(final int index, final ByteBuffer dstBuffer, final int dstOffset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(dstBuffer, dstOffset, length);
        }

        if (array != null) {
            dstBuffer.put(dstOffset, array, offset + index, length);
        } else {
            dstBuffer.put(dstOffset, memory, offset + index, length);
        }
    }

    @Override
    public void putBytes(final int index, final byte[] src) {
        putBytes(index, src, 0, src.length);
    }

    @Override
    public void putBytes(final int index, final byte[] src, final int offset, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(src, offset, length);
        }

        if (array != null) {
            System.arraycopy(src, offset, array, this.offset + index, length);
        } else {
            memory.put(this.offset + index, src, offset, length);
        }
    }

    @Override
    public void putBytes(final int index, final ByteBuffer srcBuffer, final int length) {
        final int srcIndex = srcBuffer.position();
        putBytes(index, srcBuffer, srcIndex, length);
        srcBuffer.position(srcIndex + length);
    }

    @Override
    public void putBytes(final int index, final ByteBuffer srcBuffer, final int srcIndex, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(srcBuffer, srcIndex, length);
        }

        if (array != null) {
            srcBuffer.get(srcIndex, array, offset + index, length);
        } else {
            memory.put(offset + index, srcBuffer, srcIndex, length);
        }
    }

    @Override
    public void putBytes(final int index, final Buffer srcBuffer) {
        putBytes(index, srcBuffer, 0, srcBuffer.capacity());
    }

    @Override
    public void putBytes(final int index, final Buffer srcBuffer, final int srcIndex, final int length) {
        if (Util.BOUNDS_CHECK_ENABLED) {
            Util.verifyBounds(index, length, capacity);
            Util.verifyBounds(srcIndex, length, srcBuffer.capacity());
        }

        if (srcBuffer instanceof SegmentBuffer) {
            final SegmentBuffer src = (SegmentBuffer) srcBuffer;

            if (array != null) {
                if (src.array != null) {
                    System.arraycopy(src.array, src.offset + srcIndex, array, offset + index, length);
                } else {
                    src.memory.get(src.offset + srcIndex, array, offset + index, length);
                }
            } else if (src.array != null) {
                memory.put(offset + index, src.array, src.offset + srcIndex, length);
            } else {
                memory.put(offset + index, src.memory, src.offset + srcIndex, length);
            }
        } else {
            memory.put(offset + index, srcBuffer.segment().asByteBuffer(), srcIndex, length);
        }
    }

    public static SegmentBuffer allocateHeap(final int capacity) {
        return new SegmentBuffer(ByteBuffer.allocate(capacity));
    }

    public static SegmentBuffer allocateDirect(final int capacity) {
        return new SegmentBuffer(ByteBuffer.allocateDirect(capacity));
    }

    public static SegmentBuffer allocateDirectAligned(final int capacity, final int alignment) {
        return new SegmentBuffer(Util.allocateDirectAligned(capacity, alignment));
    }

    public static SegmentBuffer allocateDirectAlignedPadded(final int capacity, final int alignment) {
        return new SegmentBuffer(Util.allocateDirectAlignedPadded(capacity, alignment));
    }

}
