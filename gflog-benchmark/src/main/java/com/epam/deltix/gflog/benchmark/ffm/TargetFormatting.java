package com.epam.deltix.gflog.benchmark.ffm;

import static com.epam.deltix.gflog.core.util.Formatting.*;

/**
 * The MutableBuffer overloads of Formatting.formatUInt8Digits and Formatting.formatTimestamp, with table reads and
 * stores going through Tables and Target.
 */
final class TargetFormatting {

    private static final long TIMESTAMP_BASE_MS = (DAYS_IN_LEAP_YEAR + DAYS_IN_YEAR) * (long) DAY_MS;
    private static final int TIMESTAMP_BASE_YEAR = 1968;

    private TargetFormatting() {
    }

    static int formatUInt8Digits(int value, final Tables tables, final Target target, final int offset) {
        int newValue = (int) (2748779070L * (long) value >>> 38);
        int remainder = value - 100 * newValue;

        short digits = tables.digits(remainder);
        target.putShort(offset + 6, digits);

        value = (int) (2748779070L * (long) newValue >>> 38);
        remainder = newValue - 100 * value;

        digits = tables.digits(remainder);
        target.putShort(offset + 4, digits);

        newValue = (int) (2748779070L * (long) value >>> 38);
        remainder = value - 100 * newValue;

        digits = tables.digits(remainder);
        target.putShort(offset + 2, digits);

        digits = tables.digits(newValue);
        target.putShort(offset, digits);

        return offset + 8;
    }

    static int formatTimestamp(final long timestamp, final Tables tables, final Target target, int offset) {
        offset = formatDate(timestamp, tables, target, offset);
        target.putByte(offset++, T);
        offset = formatTime(timestamp, tables, target, offset);
        target.putByte(offset++, Z);

        return offset;
    }

    private static int formatDate(long timestamp, final Tables tables, final Target target, int offset) {
        timestamp += TIMESTAMP_BASE_MS;

        int days = (int) (timestamp / DAY_MS);
        final int cycles4 = days / DAYS_IN_4_CYCLE;
        days -= cycles4 * DAYS_IN_4_CYCLE;

        final boolean leapYear = days < DAYS_IN_LEAP_YEAR;

        int year = TIMESTAMP_BASE_YEAR + (cycles4 << 2);
        final int yearsInCycle = (days - 1) / DAYS_IN_YEAR;

        year += yearsInCycle;
        days -= yearsInCycle * DAYS_IN_YEAR;

        final int month = tables.daysToMonth(leapYear, days);
        final int day = days - tables.monthToDays(leapYear, month);

        offset = formatUInt4Digits(year, tables, target, offset);
        target.putByte(offset++, MINUS);
        offset = formatUInt2Digits(month, tables, target, offset);
        target.putByte(offset++, MINUS);
        offset = formatUInt2Digits(day, tables, target, offset);

        return offset;
    }

    private static int formatTime(final long timestamp, final Tables tables, final Target target, int offset) {
        int ms = (int) (timestamp % DAY_MS);

        final int hour = ms / HOUR_MS;
        ms -= hour * HOUR_MS;

        final int minute = ms / MINUTE_MS;
        ms -= minute * MINUTE_MS;

        final int second = ms / SECOND_MS;
        ms -= second * SECOND_MS;

        offset = formatUInt2Digits(hour, tables, target, offset);
        target.putByte(offset++, COLON);

        offset = formatUInt2Digits(minute, tables, target, offset);
        target.putByte(offset++, COLON);

        offset = formatUInt2Digits(second, tables, target, offset);
        target.putByte(offset++, DOT);

        offset = formatUInt3Digits(ms, tables, target, offset);
        return offset;
    }

    private static int formatUInt2Digits(final int value, final Tables tables, final Target target, final int offset) {
        target.putShort(offset, tables.digits(value));
        return offset + 2;
    }

    private static int formatUInt3Digits(final int value, final Tables tables, final Target target, final int offset) {
        final int leftPart = (int) (2748779070L * (long) value >>> 38);
        final int rightPart = value - leftPart * 100;

        target.putByte(offset, (byte) (leftPart + ZERO));
        target.putShort(offset + 1, tables.digits(rightPart));

        return offset + 3;
    }

    private static int formatUInt4Digits(final int value, final Tables tables, final Target target, final int offset) {
        final int leftPart = (int) (2748779070L * (long) value >>> 38);
        final int rightPart = value - leftPart * 100;

        target.putShort(offset, tables.digits(leftPart));
        target.putShort(offset + 2, tables.digits(rightPart));

        return offset + 4;
    }

}
