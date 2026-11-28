package com.epam.deltix.gflog.benchmark.ffm;

import java.lang.foreign.MemorySegment;

import static com.epam.deltix.gflog.benchmark.util.UnsafeAccess.UNSAFE;
import static com.epam.deltix.gflog.core.util.Util.SIZE_OF_SHORT;
import static com.epam.deltix.gflog.core.util.Util.makeShort;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_SHORT_UNALIGNED;

/**
 * Lookup tables used by the formatting code: the same contents as in Formatting, stored three ways.
 */
interface Tables {

    short digits(int value);

    int daysToMonth(boolean leapYear, int days);

    int monthToDays(boolean leapYear, int month);

    /**
     * Off-heap tables of Formatting itself, read with Unsafe (current gflog).
     */
    final class UnsafeTables implements Tables {

        static final UnsafeTables INSTANCE = new UnsafeTables();

        // an own off-heap copy laid out like the original gflog tables, which are on-heap arrays now
        private static final long DIGITS = UNSAFE.allocateMemory(4096);
        private static final long DAYS_TO_MONTH = DIGITS + 256;
        private static final long DAYS_TO_MONTH_LEAP = DAYS_TO_MONTH + ArrayTables.DAYS_TO_MONTH.length;
        private static final long MONTH_TO_DAYS = DAYS_TO_MONTH_LEAP + ArrayTables.DAYS_TO_MONTH_LEAP.length + 1;
        private static final long MONTH_TO_DAYS_LEAP = MONTH_TO_DAYS + 2L * ArrayTables.MONTH_TO_DAYS.length;

        static {
            for (int i = 0; i < ArrayTables.DIGITS.length; i++) {
                UNSAFE.putShort(DIGITS + 2L * i, ArrayTables.DIGITS[i]);
            }
            for (int i = 0; i < ArrayTables.DAYS_TO_MONTH.length; i++) {
                UNSAFE.putByte(DAYS_TO_MONTH + i, ArrayTables.DAYS_TO_MONTH[i]);
            }
            for (int i = 0; i < ArrayTables.DAYS_TO_MONTH_LEAP.length; i++) {
                UNSAFE.putByte(DAYS_TO_MONTH_LEAP + i, ArrayTables.DAYS_TO_MONTH_LEAP[i]);
            }
            for (int i = 0; i < ArrayTables.MONTH_TO_DAYS.length; i++) {
                UNSAFE.putShort(MONTH_TO_DAYS + 2L * i, ArrayTables.MONTH_TO_DAYS[i]);
                UNSAFE.putShort(MONTH_TO_DAYS_LEAP + 2L * i, ArrayTables.MONTH_TO_DAYS_LEAP[i]);
            }
        }

        private UnsafeTables() {
        }

        @Override
        public short digits(final int value) {
            return UNSAFE.getShort(DIGITS + (value << 1));
        }

        @Override
        public int daysToMonth(final boolean leapYear, final int days) {
            return UNSAFE.getByte((leapYear ? DAYS_TO_MONTH_LEAP : DAYS_TO_MONTH) + days);
        }

        @Override
        public int monthToDays(final boolean leapYear, final int month) {
            return UNSAFE.getShort((leapYear ? MONTH_TO_DAYS_LEAP : MONTH_TO_DAYS) + (month << 1));
        }

    }

    /**
     * Off-heap tables in one static final native segment.
     */
    final class SegmentTables implements Tables {

        static final SegmentTables INSTANCE = new SegmentTables();

        private static final MemorySegment TABLES;
        private static final long DIGITS;
        private static final long DAYS_TO_MONTH;
        private static final long DAYS_TO_MONTH_LEAP;
        private static final long MONTH_TO_DAYS;
        private static final long MONTH_TO_DAYS_LEAP;

        static {
            final short[] digits = ArrayTables.DIGITS;
            final byte[] daysToMonth = ArrayTables.DAYS_TO_MONTH;
            final byte[] daysToMonthLeap = ArrayTables.DAYS_TO_MONTH_LEAP;
            final short[] monthToDays = ArrayTables.MONTH_TO_DAYS;
            final short[] monthToDaysLeap = ArrayTables.MONTH_TO_DAYS_LEAP;

            DIGITS = 0;
            MONTH_TO_DAYS = DIGITS + (long) digits.length * SIZE_OF_SHORT;
            MONTH_TO_DAYS_LEAP = MONTH_TO_DAYS + (long) monthToDays.length * SIZE_OF_SHORT;
            DAYS_TO_MONTH = MONTH_TO_DAYS_LEAP + (long) monthToDaysLeap.length * SIZE_OF_SHORT;
            DAYS_TO_MONTH_LEAP = DAYS_TO_MONTH + daysToMonth.length;

            TABLES = FfmSupport.allocateNative((int) (DAYS_TO_MONTH_LEAP + daysToMonthLeap.length));

            MemorySegment.copy(digits, 0, TABLES, JAVA_SHORT_UNALIGNED, DIGITS, digits.length);
            MemorySegment.copy(monthToDays, 0, TABLES, JAVA_SHORT_UNALIGNED, MONTH_TO_DAYS, monthToDays.length);
            MemorySegment.copy(monthToDaysLeap, 0, TABLES, JAVA_SHORT_UNALIGNED, MONTH_TO_DAYS_LEAP, monthToDaysLeap.length);
            MemorySegment.copy(daysToMonth, 0, TABLES, JAVA_BYTE, DAYS_TO_MONTH, daysToMonth.length);
            MemorySegment.copy(daysToMonthLeap, 0, TABLES, JAVA_BYTE, DAYS_TO_MONTH_LEAP, daysToMonthLeap.length);
        }

        private SegmentTables() {
        }

        @Override
        public short digits(final int value) {
            return TABLES.get(JAVA_SHORT_UNALIGNED, DIGITS + (value << 1));
        }

        @Override
        public int daysToMonth(final boolean leapYear, final int days) {
            return TABLES.get(JAVA_BYTE, (leapYear ? DAYS_TO_MONTH_LEAP : DAYS_TO_MONTH) + days);
        }

        @Override
        public int monthToDays(final boolean leapYear, final int month) {
            return TABLES.get(JAVA_SHORT_UNALIGNED, (leapYear ? MONTH_TO_DAYS_LEAP : MONTH_TO_DAYS) + (month << 1));
        }

    }

    /**
     * Plain Java arrays.
     */
    final class ArrayTables implements Tables {

        static final ArrayTables INSTANCE = new ArrayTables();

        private static final short[] DIGITS = new short[100];
        private static final byte[] DAYS_TO_MONTH = ((byte[]) FfmSupport.formattingField("DAYS_TO_MONTH_TABLE")).clone();
        private static final byte[] DAYS_TO_MONTH_LEAP = ((byte[]) FfmSupport.formattingField("DAYS_TO_MONTH_LEAP_TABLE")).clone();
        private static final short[] MONTH_TO_DAYS = ((short[]) FfmSupport.formattingField("MONTH_TO_DAYS_TABLE")).clone();
        private static final short[] MONTH_TO_DAYS_LEAP = ((short[]) FfmSupport.formattingField("MONTH_TO_DAYS_LEAP_TABLE")).clone();

        static {
            for (int i = 0; i < 10; i++) {
                for (int j = 0; j < 10; j++) {
                    DIGITS[10 * i + j] = makeShort(i + '0', j + '0');
                }
            }
        }

        private ArrayTables() {
        }

        @Override
        public short digits(final int value) {
            return DIGITS[value];
        }

        @Override
        public int daysToMonth(final boolean leapYear, final int days) {
            return (leapYear ? DAYS_TO_MONTH_LEAP : DAYS_TO_MONTH)[days];
        }

        @Override
        public int monthToDays(final boolean leapYear, final int month) {
            return (leapYear ? MONTH_TO_DAYS_LEAP : MONTH_TO_DAYS)[month];
        }

    }

}
