package com.epam.deltix.gflog.core.util;

import org.junit.Assert;
import org.junit.Test;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;


public class UtilTest {

    @Test
    public void testUtf8Conversion() {
        verifyUtf8Conversion("1234567890", 11, "1234567890");
        verifyUtf8Conversion("1234567890", 10, "1234567890");
        verifyUtf8Conversion("1234567890", 9, "123456789");
        verifyUtf8Conversion("1234567890", 1, "1");
        verifyUtf8Conversion("1234567890", 0, "");

        verifyUtf8Conversion("123456789И", 12, "123456789И");
        verifyUtf8Conversion("123456789И", 11, "123456789И");
        verifyUtf8Conversion("123456789И", 10, "123456789");
        verifyUtf8Conversion("123456789И", 9, "123456789");

        verifyUtf8Conversion("ИИИИИИ", 11, "ИИИИИ");
        verifyUtf8Conversion("ИИИИИИ", 10, "ИИИИИ");
        verifyUtf8Conversion("ИИИИИИ", 9, "ИИИИ");
        verifyUtf8Conversion("ИИИИИИ", 1, "");
        verifyUtf8Conversion("ИИИИИИ", 0, "");

        verifyUtf8Conversion("在在在在", 11, "在在在");
        verifyUtf8Conversion("在在在在", 10, "在在在");
        verifyUtf8Conversion("在在在在", 9, "在在在");
        verifyUtf8Conversion("在在在在", 9, "在在在");
        verifyUtf8Conversion("在在在在", 2, "");
        verifyUtf8Conversion("在在在在", 1, "");
        verifyUtf8Conversion("在在在在", 0, "");
    }


    @Test
    public void testSetMemory() {
        final int size = 64;
        final int offset = 3;

        for (int index = 0; index < 10; index++) {
            for (int length = 0; index + length <= size - 2 * offset; length++) {
                final byte[] array = new byte[size];
                verifySetMemory(new SegmentBuffer(array, offset, size - 2 * offset), index, length, offset, array);

                final ByteBuffer direct = ByteBuffer.allocateDirect(size);
                verifySetMemory(new SegmentBuffer(direct, offset, size - 2 * offset), index, length, offset, direct);

                final MemorySegment segment = Arena.ofAuto().allocate(size);
                verifySetMemory(new SegmentBuffer(segment.asSlice(offset, size - 2 * offset)), index, length, offset,
                        segment.asByteBuffer());
            }
        }
    }

    private static void verifySetMemory(final SegmentBuffer buffer, final int index, final int length,
                                        final int offset, final Object memory) {
        buffer.setMemory(index, length, (byte) 0x5A);

        final byte[] actual = (memory instanceof byte[]) ? (byte[]) memory : new byte[((ByteBuffer) memory).capacity()];

        if (memory instanceof ByteBuffer) {
            ((ByteBuffer) memory).get(0, actual);
        }

        for (int i = 0; i < actual.length; i++) {
            final boolean inside = i >= offset + index && i < offset + index + length;
            Assert.assertEquals("index: " + index + ", length: " + length + ", byte: " + i, inside ? 0x5A : 0, actual[i]);
        }
    }

    @Test
    public void testViewFollowsRewrapToAnotherArray() {
        final byte[] first = {1, 2, 3, 4};
        final byte[] second = {5, 6, 7, 8};
        final SegmentBuffer buffer = new SegmentBuffer(first);
        final SegmentBuffer view = new SegmentBuffer();

        view.wrap(buffer, 1, 2);
        Assert.assertEquals(2, view.getByte(0));

        buffer.wrap(second);
        view.wrap(buffer, 1, 2);
        Assert.assertEquals(6, view.getByte(0));
        Assert.assertSame(second, view.byteArray());

        final ByteBuffer direct = ByteBuffer.allocateDirect(4).put(0, second);
        buffer.wrap(direct);
        view.wrap(buffer, 2, 2);
        Assert.assertEquals(7, view.getByte(0));
        Assert.assertNull(view.byteArray());
    }

    @Test
    public void testSegment() {
        final byte[] array = {1, 2, 3, 4, 5, 6};
        verifySegment(new SegmentBuffer(array, 1, 4));
        verifySegment(new SegmentBuffer(ByteBuffer.wrap(array).slice(1, 5), 0, 4));
        verifySegment(new SegmentBuffer(ByteBuffer.allocateDirect(6).put(0, array), 1, 4));
        verifySegment(new SegmentBuffer(MemorySegment.ofArray(array).asSlice(1, 4)));
    }

    private static void verifySegment(final Buffer buffer) {
        Assert.assertArrayEquals(new byte[]{2, 3, 4, 5}, buffer.segment().toArray(ValueLayout.JAVA_BYTE));
    }

    @Test
    public void testLimitUtf8Length() {
        byte[] bytes = "123".getBytes(StandardCharsets.UTF_8);

        verifyLimitUtf8Length("123", bytes, 0, 3, 3);
        verifyLimitUtf8Length("12", bytes, 0, 4, 2);
        verifyLimitUtf8Length("2", bytes, 1, 5, 1);
        verifyLimitUtf8Length("", bytes, 1, 1, 0);

        bytes = "ПРИВЕТ".getBytes(StandardCharsets.UTF_8);

        verifyLimitUtf8Length("ПРИВЕТ", bytes, 0, 12, 12);
        verifyLimitUtf8Length("ПРИВЕ", bytes, 0, 12, 11);
        verifyLimitUtf8Length("ПРИВЕ", bytes, 0, 12, 10);
        verifyLimitUtf8Length("РИВ", bytes, 2, Integer.MAX_VALUE, 7);
        verifyLimitUtf8Length("ИВ", bytes, 4, Integer.MAX_VALUE, 4);
        verifyLimitUtf8Length("И", bytes, 4, Integer.MAX_VALUE, 3);
        verifyLimitUtf8Length("И", bytes, 4, Integer.MAX_VALUE, 2);
        verifyLimitUtf8Length("", bytes, 4, Integer.MAX_VALUE, 1);
        verifyLimitUtf8Length("", bytes, 4, Integer.MAX_VALUE, 0);

        bytes = "在在".getBytes(StandardCharsets.UTF_8);
        verifyLimitUtf8Length("在在", bytes, 0, 6, 6);
        verifyLimitUtf8Length("在", bytes, 0, 6, 5);
        verifyLimitUtf8Length("在", bytes, 0, 6, 4);
        verifyLimitUtf8Length("在", bytes, 0, 6, 3);

        bytes = "\uD801\uDC37".getBytes(StandardCharsets.UTF_8);
        verifyLimitUtf8Length("\uD801\uDC37", bytes, 0, 4, 4);
        verifyLimitUtf8Length("", bytes, 0, 4, 3);
        verifyLimitUtf8Length("", bytes, 0, 4, 2);
        verifyLimitUtf8Length("", bytes, 0, 4, 1);
        verifyLimitUtf8Length("", bytes, 0, 4, 0);
    }

    private static void verifyUtf8Conversion(final String value, final int limit, final String expected) {
        final SegmentBuffer buffer = Util.fromUtf8String(value, limit);
        Assert.assertEquals(expected, Util.toUtf8String(buffer));
    }

    private static void verifyLimitUtf8Length(final String expected,
                                              final byte[] bytes,
                                              final int offset,
                                              final int length,
                                              final int limit) {
        final MutableBuffer buffer = new SegmentBuffer(bytes);

        final int newLength = Util.limitUtf8Length(buffer, offset, length, limit);
        final String actual = new String(bytes, offset, newLength, StandardCharsets.UTF_8);

        Assert.assertEquals(expected, actual);
    }

}
