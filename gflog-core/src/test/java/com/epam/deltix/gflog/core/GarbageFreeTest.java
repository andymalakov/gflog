package com.epam.deltix.gflog.core;

import com.epam.deltix.gflog.api.AppendableEntry;
import com.epam.deltix.gflog.api.Log;
import com.epam.deltix.gflog.api.LogFactory;
import com.epam.deltix.gflog.api.LogLevel;
import com.epam.deltix.gflog.api.Loggable;
import com.epam.deltix.gflog.core.appender.Appender;
import com.epam.deltix.gflog.core.appender.ConsoleAppenderFactory;
import com.epam.deltix.gflog.core.appender.DailyRollingFileAppenderFactory;
import com.epam.deltix.gflog.core.appender.FileAppenderFactory;
import com.epam.deltix.gflog.core.appender.NioAppenderFactory;
import com.epam.deltix.gflog.core.layout.TemplateLayout;
import com.epam.deltix.gflog.core.service.AsyncLogServiceFactory;
import com.epam.deltix.gflog.core.service.LogServiceFactory;
import com.epam.deltix.gflog.core.service.SyncLogServiceFactory;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.io.File;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.function.IntConsumer;

/**
 * Logging must not allocate, neither on the calling thread nor on the gflog thread.
 * <p>
 * The garbageFreeTest task runs this with -XX:-DoEscapeAnalysis, so that the JIT can't hide an allocation
 * by scalar replacement, which it does in some inlining contexts and not in others.
 */
@RunWith(Parameterized.class)
public class GarbageFreeTest {

    private static final int WARMUP_MESSAGES = 50_000;
    private static final int MESSAGES = 50_000;
    // a one-off allocation, like a call site linked late, can hit one attempt, an allocation per message or per batch hits all
    private static final int ATTEMPTS = 3;
    private static final long TIMEOUT_NS = 60_000_000_000L;

    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static final String TEXT = "string";
    private static final String NON_ASCII = "caf\u00e9 \u65e5\u672c \u0434\u0430";
    private static final StringBuilder BUILDER = new StringBuilder("a mutable char sequence");
    private static final Point POINT = new Point();

    private final String service;
    private final String appender;
    private final String encoding;

    private final CountingAppender counter = new CountingAppender();
    private volatile Thread worker;
    private volatile long turn;
    private long expected;

    private File directory;
    private PrintStream stdout;

    public GarbageFreeTest(final String service, final String appender, final String encoding) {
        this.service = service;
        this.appender = appender;
        this.encoding = encoding;
    }

    @Parameterized.Parameters(name = "service={0}, appender={1}, encoding={2}")
    public static Collection<?> parameters() {
        final String[] services = {"async", "sync"};
        final String[] appenders = {"file", "daily-rolling-file", "console"};
        final String[] encodings = {"ASCII", "UTF-8"};

        final ArrayList<Object[]> parameters = new ArrayList<>();

        for (final String service : services) {
            for (final String appender : appenders) {
                for (final String encoding : encodings) {
                    parameters.add(new Object[]{service, appender, encoding});
                }
            }
        }

        return parameters;
    }

    @Before
    public void configure() throws Exception {
        Assume.assumeTrue("thread allocation counters are not supported", THREADS.isThreadAllocatedMemorySupported());
        THREADS.setThreadAllocatedMemoryEnabled(true);

        directory = Files.createTempDirectory("gflog-garbage-free").toFile();
        stdout = System.out;

        final LogConfig config = new LogConfig();
        final Appender output = createAppender();

        config.setService(createService());
        config.addAppender(output);
        config.addAppender(counter);
        config.addLogger(new Logger(LogLevel.INFO, output, counter));

        LogConfigurator.configure(config);
    }

    @After
    public void unconfigure() {
        LogConfigurator.unconfigure();
        System.setOut(stdout);

        final File[] files = directory.listFiles();

        if (files != null) {
            for (final File file : files) {
                file.delete();
            }
        }

        directory.delete();
    }

    @Test
    public void testLoggingAllocatesNothing() throws Exception {
        final Log log = LogFactory.getLog("garbage-free");
        final ArrayList<Case> cases = cases(log);

        for (final Case test : cases) {
            run(test, WARMUP_MESSAGES);
        }

        final StringBuilder failures = new StringBuilder();

        for (final Case test : cases) {
            final StringBuilder attempts = new StringBuilder();
            boolean passed = false;

            for (int attempt = 0; attempt < ATTEMPTS && !passed; attempt++) {
                // lets the gflog thread flush the previous messages outside of the measurement
                Thread.sleep(10);

                final long workerBefore = workerAllocatedBytes();
                final long callerBefore = THREADS.getCurrentThreadAllocatedBytes();

                run(test, MESSAGES);

                final long caller = THREADS.getCurrentThreadAllocatedBytes() - callerBefore;
                final long worker = workerAllocatedBytes() - workerBefore;

                passed = (caller == 0 && worker == 0);
                attempts.append(" [calling thread: ").append(caller).append(" B, gflog thread: ").append(worker).append(" B]");
            }

            if (!passed) {
                failures.append(System.lineSeparator()).append(test.name).append(':').append(attempts);
            }
        }

        Assert.assertTrue("logging allocated over " + MESSAGES + " messages:" + failures, failures.length() == 0);
    }

    // every message comes from another thread than the one before, like on a service shared by threads
    @Test
    public void testLoggingFromTwoThreadsAllocatesNothing() throws Exception {
        Assume.assumeTrue("the threads take turns by spinning", Runtime.getRuntime().availableProcessors() >= 2);

        final Case test = cases(LogFactory.getLog("garbage-free")).get(0);
        final long total = WARMUP_MESSAGES + (long) ATTEMPTS * MESSAGES;
        final Thread other = new Thread(() -> takeTurns(test, 1, 0, total), "other");
        other.start();

        takeTurns(test, 0, 0, WARMUP_MESSAGES);
        awaitTurn(WARMUP_MESSAGES);
        expected += WARMUP_MESSAGES;
        awaitRecords();

        final StringBuilder attempts = new StringBuilder();
        boolean passed = false;

        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            final long start = WARMUP_MESSAGES + (long) attempt * MESSAGES;
            Thread.sleep(10);

            final long workerBefore = workerAllocatedBytes();
            final long otherBefore = THREADS.getThreadAllocatedBytes(other.threadId());
            final long callerBefore = THREADS.getCurrentThreadAllocatedBytes();

            takeTurns(test, 0, start, start + MESSAGES);
            awaitTurn(start + MESSAGES);
            expected += MESSAGES;
            awaitRecords();

            final long caller = THREADS.getCurrentThreadAllocatedBytes() - callerBefore;
            final long others = THREADS.getThreadAllocatedBytes(other.threadId()) - otherBefore;
            final long worker = workerAllocatedBytes() - workerBefore;

            passed |= (caller == 0 && others == 0 && worker == 0);
            attempts.append(" [calling threads: ").append(caller).append(" B and ").append(others)
                    .append(" B, gflog thread: ").append(worker).append(" B]");
        }

        other.join();
        Assert.assertTrue("logging from two threads allocated over " + MESSAGES + " messages:" + attempts, passed);
    }

    private void takeTurns(final Case test, final int parity, final long from, final long to) {
        for (long i = from + parity; i < to; i += 2) {
            awaitTurn(i);
            test.body.accept((int) i);
            turn = i + 1;
        }
    }

    private void awaitTurn(final long i) {
        final long deadline = System.nanoTime() + TIMEOUT_NS;

        while (turn != i) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("turn " + i + " did not come, the turn is " + turn);
            }

            Thread.onSpinWait();
        }
    }

    private void run(final Case test, final int messages) {
        for (int i = 0; i < messages; i++) {
            test.body.accept(i);
        }

        if (test.records) {
            expected += messages;
        }

        awaitRecords();
    }

    private void awaitRecords() {
        final long deadline = System.nanoTime() + TIMEOUT_NS;

        while (counter.count() < expected) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("gflog processed " + counter.count() + " of " + expected + " messages");
            }

            Thread.onSpinWait();
        }
    }

    private long workerAllocatedBytes() {
        final Thread thread = worker;
        return (thread == null) ? 0 : THREADS.getThreadAllocatedBytes(thread.threadId());
    }

    private LogServiceFactory createService() {
        final LogServiceFactory factory;

        if (service.equals("async")) {
            final AsyncLogServiceFactory async = new AsyncLogServiceFactory();
            async.setThreadFactory(runnable -> {
                final Thread thread = new Thread(runnable, "gflog");
                worker = thread;
                return thread;
            });

            factory = async;
        } else {
            factory = new SyncLogServiceFactory();
        }

        factory.setEntryEncoding(encoding);
        return factory;
    }

    private Appender createAppender() {
        final NioAppenderFactory factory;

        if (appender.equals("file")) {
            final FileAppenderFactory file = new FileAppenderFactory();
            file.setFile(new File(directory, "file.log").getPath());
            factory = file;
        } else if (appender.equals("daily-rolling-file")) {
            final DailyRollingFileAppenderFactory file = new DailyRollingFileAppenderFactory();
            file.setFile(new File(directory, "daily-rolling-file.log").getPath());
            factory = file;
        } else {
            System.setOut(new PrintStream(OutputStream.nullOutputStream()));

            final ConsoleAppenderFactory console = new ConsoleAppenderFactory();
            console.setWrap(true);
            factory = console;
        }

        factory.setLayout(new TemplateLayout("%d %p '%c' [%t] %m%n", ZoneId.systemDefault()));
        return factory.create();
    }

    // logging an exception is left out: Throwable.getStackTrace() returns a new copy of the stack trace
    private static ArrayList<Case> cases(final Log log) {
        final ArrayList<Case> cases = new ArrayList<>();

        cases.add(new Case("entry with String, char, int and long", true, i -> log.info()
                .append("s=").append(TEXT).append(',').append('c').append(',').append(i).append(',').append(12345678901234L + i)
                .commit()));
        cases.add(new Case("entry with double", true, i -> log.info().append("d=").append(i * 0.37).commit()));
        cases.add(new Case("entry with double and precision", true, i -> log.info().append("d=").append(i * 0.37, 3).commit()));
        cases.add(new Case("entry with boolean", true, i -> log.info().append("b=").append((i & 1) == 0).commit()));
        cases.add(new Case("entry with StringBuilder", true, i -> log.info().append("sb=").append(BUILDER).commit()));
        cases.add(new Case("entry with CharSequence range", true, i -> log.info().append("sb=").append(BUILDER, 2, 9).commit()));
        cases.add(new Case("entry with non-ASCII String", true, i -> log.info().append("u=").append(NON_ASCII).commit()));
        cases.add(new Case("entry with Loggable", true, i -> log.info().append("p=").append(POINT).commit()));
        cases.add(new Case("entry with decimal64", true, i -> log.info().append("dec=").appendDecimal64(3584865303386914817L + i).commit()));
        cases.add(new Case("entry with timestamp", true, i -> log.info().append("t=").appendTimestamp(1764800000000L + i).commit()));
        cases.add(new Case("entry with timestamp ns", true, i -> log.info().append("t=").appendTimestampNs(1764800000000000000L + i).commit()));
        cases.add(new Case("template with 5 arguments", true, i ->
                log.info("%s %s %s %s %s").with(TEXT).with(i).with(i * 0.37).with((i & 1) == 0).with(BUILDER)));
        cases.add(new Case("template with Loggable and non-ASCII String", true, i -> log.info("%s %s").with(POINT).with(NON_ASCII)));
        cases.add(new Case("disabled entry", false, i -> log.debug().append("x=").append(i).commit()));
        cases.add(new Case("disabled template", false, i -> log.debug("x=%s").with(i)));

        return cases;
    }

    private static final class Case {

        final String name;
        final boolean records;
        final IntConsumer body;

        Case(final String name, final boolean records, final IntConsumer body) {
            this.name = name;
            this.records = records;
            this.body = body;
        }

    }

    private static final class Point implements Loggable {

        @Override
        public void appendTo(final AppendableEntry entry) {
            entry.append("Point(").append(12).append(',').append(-34).append(')');
        }

    }

    private static final class CountingAppender extends Appender {

        private volatile long count;

        CountingAppender() {
            super("counter", LogLevel.TRACE);
        }

        long count() {
            return count;
        }

        @Override
        public void open() {
        }

        @Override
        public void close() {
        }

        @Override
        public int append(final LogRecord record) {
            count++;
            return 1;
        }

        @Override
        public int flush() {
            return 0;
        }

    }

}
