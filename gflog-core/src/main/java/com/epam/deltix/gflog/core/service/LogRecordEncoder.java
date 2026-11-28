package com.epam.deltix.gflog.core.service;

import com.epam.deltix.gflog.core.util.Buffer;
import com.epam.deltix.gflog.core.util.MutableBuffer;


final class LogRecordEncoder {

    static final int LENGTH_OFFSET = 0;
    static final int LOG_NAME_OFFSET = 4;
    static final int TIMESTAMP_OFFSET = 8;
    static final int APPENDER_MASK_OFFSET = 16;
    static final int LOG_LEVEL_OFFSET = 24;
    static final int THREAD_NAME_LENGTH_OFFSET = 25;

    static final int EXCEPTION_POSITION_OFFSET = 8;
    static final int EXCEPTION_REAL_LENGTH_OFFSET = 4;

    static final int ROOT_BLOCK_SIZE = 26;
    static final int MIN_SIZE = ROOT_BLOCK_SIZE + Byte.MAX_VALUE;
    static final int ALIGNMENT = 8;

    static int size(final Buffer threadName, final int messageLength) {
        return ROOT_BLOCK_SIZE + threadName.capacity() + messageLength;
    }

    static void encode(final long timestamp,
                       final long appenderMask,
                       final int logName,
                       final int logLevel,
                       final Buffer threadName,
                       final byte[] messageBuffer,
                       final int messageLength,
                       final MutableBuffer buffer,
                       final int offset) {

        final int threadNameLength = threadName.capacity();
        final int threadNameOffset = offset + ROOT_BLOCK_SIZE;
        final int messageOffset = threadNameOffset + threadNameLength;

        buffer.putInt(offset + LOG_NAME_OFFSET, logName);
        buffer.putLong(offset + TIMESTAMP_OFFSET, timestamp);
        buffer.putLong(offset + APPENDER_MASK_OFFSET, appenderMask);
        buffer.putByte(offset + LOG_LEVEL_OFFSET, (byte) logLevel);
        buffer.putByte(offset + THREAD_NAME_LENGTH_OFFSET, (byte) threadNameLength);

        buffer.putBytes(threadNameOffset, threadName, 0, threadNameLength);
        buffer.putBytes(messageOffset, messageBuffer, 0, messageLength);
    }

}
