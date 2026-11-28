package com.epam.deltix.gflog.core.service;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED;


@RunWith(Parameterized.class)
public class LogBufferTest {

    private final LogBuffer buffer;
    private final Producer[] producers;

    @Parameterized.Parameters(name = "capacity={0}, producers={1}")
    public static Collection<?> parameters() {
        final int[] capacities = {64 * 1024, 1024 * 1024, 8 * 1024 * 1024};
        final int[] producers = {1, 2, 3, 4};

        final ArrayList<Object[]> parameters = new ArrayList<>();

        for (final int capacity : capacities) {
            for (final int producer : producers) {
                final Object[] oneCase = {capacity, producer};
                parameters.add(oneCase);
            }
        }

        return parameters;
    }

    public LogBufferTest(final int capacity, final int producers) {
        this.buffer = new LogBuffer(capacity);
        this.producers = IntStream.range(0, producers)
                .mapToObj(Producer::new)
                .toArray(Producer[]::new);
    }

    @Before
    public void initialize() {
        for (final Producer producer : producers) {
            producer.start();
        }
    }

    @After
    public void destroy() throws Exception {
        for (final Producer producer : producers) {
            producer.close();
        }
    }

    @Test
    public void producersShouldNotBlock() throws Exception {
        final LogBuffer.RecordHandler handler = (buffer, offset, length) -> {
            Assert.assertTrue(offset >= 0);
            Assert.assertTrue(length >= 0);
            Assert.assertTrue(Integer.MAX_VALUE - offset - length >= 0);

            if (length > 4) {
                final byte number = buffer.getByte(offset + 4);
                Assert.assertTrue(number >= 0 && number < producers.length);

                for (int index = 5; index < length; index++) {
                    Assert.assertEquals(number, buffer.getByte(offset + index));
                }
            }
        };

        final long deadline = System.currentTimeMillis() + 1000;
        while (System.currentTimeMillis() < deadline) {
            buffer.read(handler);
        }

        Thread.sleep(1000);
        buffer.unblock();
        Thread.sleep(1000);
    }

    private final class Producer extends Thread implements AutoCloseable {

        private final int number;

        private volatile boolean active = true;

        Producer(final int number) {
            super("producer-" + number);

            this.number = number;
        }

        @Override
        public void run() {
            final ThreadLocalRandom random = ThreadLocalRandom.current();
            final LogBuffer.BackpressureCallback callback = () -> {
            };

            while (active) {
                final boolean claim = random.nextBoolean();
                final boolean commit = random.nextBoolean();

                final int length = random.nextInt(4, 4096);
                final int offset = claim ?
                        buffer.claim(length, callback) :
                        buffer.tryClaim(length);

                if (offset < 0) {
                    continue;
                }

                final MemorySegment data = buffer.data();
                data.set(JAVA_INT_UNALIGNED, offset, 0);

                for (int index = 4; index < length; index++) {
                    data.set(JAVA_BYTE, offset + index, (byte) number);
                }

                if (commit) {
                    buffer.commit(offset, length);
                } else {
                    buffer.abort(offset, length);
                }
            }
        }

        @Override
        public void close() throws Exception {
            active = false;
            join(5000);
        }

    }

}
