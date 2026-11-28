package com.epam.deltix.gflog.core.service;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;

/**
 * FFM spike: LogEntryBenchmark split by argument type, to attribute the Stage 3a regression.
 */
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class FfmEntryPartsBenchmark {

    private final LogAsciiEntry ascii = new LogAsciiEntry(">>", 4096, 64 * 1024);
    private final LogUtf8Entry utf8 = new LogUtf8Entry(">>", 4096, 64 * 1024);

    private int intValue = 2312312;
    private long longValue = 432423423L;
    private boolean booleanValue = true;
    private char charValue = 'a';
    private String stringValue = "1234567890";

    @Benchmark
    public LogAsciiEntry asciiString() {
        ascii.clear();
        ascii.append(stringValue).append(stringValue).append(stringValue).append(stringValue).append(stringValue);
        return ascii;
    }

    @Benchmark
    public LogAsciiEntry asciiInt() {
        ascii.clear();
        ascii.append(intValue).append(intValue).append(intValue).append(intValue).append(intValue);
        return ascii;
    }

    @Benchmark
    public LogAsciiEntry asciiLong() {
        ascii.clear();
        ascii.append(longValue).append(longValue).append(longValue).append(longValue).append(longValue);
        return ascii;
    }

    @Benchmark
    public LogAsciiEntry asciiBoolean() {
        ascii.clear();
        ascii.append(booleanValue).append(booleanValue).append(booleanValue).append(booleanValue).append(booleanValue);
        return ascii;
    }

    @Benchmark
    public LogAsciiEntry asciiChar() {
        ascii.clear();
        ascii.append(charValue).append(charValue).append(charValue).append(charValue).append(charValue);
        return ascii;
    }

    @Benchmark
    public LogUtf8Entry utf8String() {
        utf8.clear();
        utf8.append(stringValue).append(stringValue).append(stringValue).append(stringValue).append(stringValue);
        return utf8;
    }

    @Benchmark
    public LogUtf8Entry utf8Int() {
        utf8.clear();
        utf8.append(intValue).append(intValue).append(intValue).append(intValue).append(intValue);
        return utf8;
    }

    @Benchmark
    public LogAsciiEntry asciiStringConst() {
        ascii.clear();
        ascii.append("1234567890").append("1234567890").append("1234567890").append("1234567890").append("1234567890");
        return ascii;
    }

    @Benchmark
    public LogUtf8Entry utf8StringConst() {
        utf8.clear();
        utf8.append("1234567890").append("1234567890").append("1234567890").append("1234567890").append("1234567890");
        return utf8;
    }

    @Benchmark
    public LogAsciiEntry asciiIntConst() {
        ascii.clear();
        ascii.append(2312312).append(2312312).append(2312312).append(2312312).append(2312312);
        return ascii;
    }

    @Benchmark
    public LogUtf8Entry utf8Mixed() {
        utf8.clear();
        utf8.append("1234567890").append(2312312).append("1234567890").append(432423423L).append("1234567890");
        utf8.append(true).append("1234567890").append('a').append("1234567890");
        return utf8;
    }

    @Benchmark
    public LogUtf8Entry utf8StrInt() {
        utf8.clear();
        utf8.append("1234567890").append(2312312).append("1234567890").append(2312312).append("1234567890");
        return utf8;
    }

    @Benchmark
    public LogUtf8Entry utf8StrLong() {
        utf8.clear();
        utf8.append("1234567890").append(432423423L).append("1234567890").append(432423423L).append("1234567890");
        return utf8;
    }

    @Benchmark
    public LogUtf8Entry utf8StrBool() {
        utf8.clear();
        utf8.append("1234567890").append(true).append("1234567890").append(true).append("1234567890");
        return utf8;
    }

    @Benchmark
    public LogUtf8Entry utf8StrChar() {
        utf8.clear();
        utf8.append("1234567890").append('a').append("1234567890").append('a').append("1234567890");
        return utf8;
    }

    @Benchmark
    public LogUtf8Entry utf8Char() {
        utf8.clear();
        utf8.append(charValue).append(charValue).append(charValue).append(charValue).append(charValue);
        return utf8;
    }

}
