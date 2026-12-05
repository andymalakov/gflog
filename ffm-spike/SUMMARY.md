# FFM spike: removing sun.misc.Unsafe from gflog-core

Branch `4.0/remove-unsafe-java25`, based on `8f8ae18`, JDK 25 (Corretto 25+36), Linux on WSL2. All numbers come from JMH runs
on this one machine, with the two builds interleaved in the same session.

## Outcome

gflog-core no longer uses `sun.misc.Unsafe`. All 1892 tests pass with `--sun-misc-unsafe-memory-access=deny`, and so
does logging end to end through the file, rolling file and both console appenders.

Logging allocates nothing, on the calling thread and on the gflog thread, the same as the original build. This holds
with C2, with `-XX:-DoEscapeAnalysis` and with `-Xint`, so it doesn't depend on the JIT removing temporary objects
(see Allocation below).

The cost against the original Unsafe build: 10 interleaved rounds of 3 forks each, the file appender writing to
`/dev/null`, the change paired by round with a 95% confidence interval
(`ROUNDS=10 FORKS=3 LOG_FILE=/dev/null BASELINE_JAR=... run-final.sh`, then `compare-final.py`):

| Benchmark | Original | Stage 4b | Stage 4c | Change at 4c |
|---|---|---|---|---|
| `entry1Arg`, noop appender | 11.99M ops/s | 12.96M ops/s | 12.05M ops/s | +0.5% ±1.0% |
| `template5Args`, noop appender | 7.97M ops/s | 7.50M ops/s | 7.74M ops/s | −2.8% ±1.2% |
| `entry1Arg`, file appender (gflog thread is the bottleneck) | 9.65M ops/s | 7.93M ops/s | 9.24M ops/s | −4.3% ±0.5% |
| `template5Args`, file appender (gflog thread is the bottleneck) | 9.49M ops/s | 7.85M ops/s | 8.99M ops/s | −5.3% ±1.3% |

The original column is the Stage 4c run; the Stage 4b run measured it within 1% of that. With the file appender,
the producer waits for the gflog thread, so these rows measure the consumer: decoding, layout formatting into the
appender's direct buffer, and `FileChannel.write`.

The noop rows aren't the producer alone either. The gflog thread still decodes every record, and the faster it is,
the closer it follows the producer, reading and zeroing cache lines the producer has just written. Stage 4c's
`wrapView` change runs only on the gflog thread, yet on its own it lowers `entry1Arg` noop by 7.4% and
`template5Args` noop by 2.6% (4 interleaved rounds against Stage 4b). So Stage 4b's +8.7% came from its slower
consumer, and with the consumer back near the original's speed, so is the producer. Writing to a file on the WSL2 virtual
disk instead caps both builds at 4–5M ops/s on page cache write-back, which hides most of the gap (−4% to −5% in a
3-round run) and makes single iterations vary by 10–16%, against 1.2–1.5% with `/dev/null`.

The original runs with `--sun-misc-unsafe-memory-access=allow`, because the JDK 25 default (`warn`) makes every
Unsafe memory access also read a volatile flag (`isMemoryAccessWarned()` in `sun.misc.Unsafe.beforeMemoryAccess`).
In a 10-round `/dev/null` run of the original with and without the flag, `warn` cost it 3.4% ±0.8% in
`template5Args` with the file appender and nothing measurable in the other three (−1.1% to −0.3%, each within its
interval). Against the original in the default mode, the FFM build is −4.0% ±0.6% and −1.0% ±1.1% with the file
appender, and +1.5% ±1.5% and −1.1% ±0.6% with the noop appender (`results/warn-devnull`).

`BASELINE_JAR` for the `/dev/null` run is built from `8f8ae18` with the Stage 0 `build.gradle` and the
`benchmark.file` property in `GflogBenchmarkUtil`; its gflog-core and gflog-api classes are byte-identical to the
baseline jar's.

## Stages

| Stage | Commit | What changed | Script |
|---|---|---|---|
| 0–1 | `fbf9a69` | Baseline, plus micro-benchmarks of every Unsafe-free way to access memory (`benchmark.ffm`) | `run-baseline.sh`, `run-stage1*.sh` |
| 2 | `fbf9a69` | `LogBuffer` on a native `MemorySegment` with VarHandles for the counters and record headers | `run-stage2*.sh` |
| 3a | `f7e9e47` | Producer formats into `byte[]` with plain stores and `Util` helpers; straight-line `formatUInt` | `run-stage2.sh` |
| 3b | `5191d3e` | `SegmentBuffer` replaces `UnsafeBuffer` on the consumer side | `run-stage3b.sh` |
| 4 | `cddee1e` | No Unsafe left in core: `Util.UNSAFE` removed, `ConsoleAppender` without reflection | tests under `deny` |
| 4b | `f2a5d1c` | `LogBuffer.read` and `SegmentBuffer.setMemory` zero with plain stores instead of filling a new slice | `garbageFreeTest` |
| 4c | see `git log` | `LogBuffer` memory from `ByteBuffer.allocateDirect` instead of an arena; `wrapView` keeps the fields when the memory is the same | `run-final.sh` |

What the stages showed:

- Stage 1: memory segment accessors cost the most when one call site sees both heap and native memory (48 ns against
  25 ns for Unsafe to format a timestamp), which is what layouts do. Byte buffer view VarHandles stay within about
  10% of Unsafe.
- Stage 3a: rewriting `formatUInt` without a loop made every single-type append as fast as or faster than Unsafe.
  The UTF-8 mix in `LogEntryBenchmark.utf8` stayed 27% slower (not re-measured since); with `-XX:-UseSuperWord` most of the gap goes away,
  so it comes from C2 vectorization, not from the stores.
- Stage 3b: `SegmentBuffer` built on memory segment accessors made layouts 18–32% slower. Rebuilt on byte buffer view
  VarHandles, with direct `byte[]` access for writable heap memory, layouts are within −8% to +4% of Stage 3a.
  Formatting into a direct buffer, which the file and console appenders use, is about 12% slower, almost all of it
  from the bulk copies: `FfmBufferCopyBenchmark` measures about 1.2 ns more per copy than Unsafe, with or without
  the gflog bounds checks.
- Stage 4c: JFR execution sampling of the gflog thread (`entry1Arg`, file appender to `/dev/null`) put it at 144 ns
  per record against 110 ns for the original. Decoding took 23.7 ns against 10.8, and copying the thread name, logger
  name and message into the output buffer 20.3 ns against 6.9. Most of the difference was memory session checks
  (`Buffer.session`, `MemorySessionImpl.checkValidStateRaw`, `ScopedMemoryAccess`). A `ByteBuffer` gets a session
  only when it's a view of a memory segment, so the arena-allocated ring buffer paid them on every header read and
  every copy out of it, while the appenders' `allocateDirect` buffers didn't. Allocating the ring buffer with
  `ByteBuffer.allocateDirect` took `entry1Arg` with the file appender from 7.93M to 8.55M ops/s in a quick run. The
  next item was `SegmentBuffer.wrapView` (6.1% self time against 3.2% for `UnsafeBuffer.wrap`), which the decoder
  calls twice per record and which stored seven fields each time; storing only the offset and the capacity when the
  memory is the same took it to 9.18M.

## Allocation

Up to Stage 4 the gflog thread allocated a `MemorySegment` slice on every `LogBuffer.read`, to zero the part it had
read. C2 removed it in most runs, but not always: with the file appenders about one object every few hundred messages
was left (0.04–0.13 B/op against 0.003–0.02 for the original in JMH `-prof gc`), more before C2 compiled the loop, and
4–8 B/op with `-XX:-DoEscapeAnalysis`. The calling thread never allocated. Stage 4b zeroes with a loop of long
stores, which C2 vectorizes and which is faster than both the slice fill and `Unsafe.setMemory` in
`FfmZeroBenchmark` (28.5 ns against 72.6 ns for 4 KB).

The check counts exact bytes per thread with `ThreadMXBean.getThreadAllocatedBytes` over 1M messages per case (20K
with `-Xint`): `String`, `char`, `int`, `long`, `double` with and without precision, `boolean`, `StringBuilder` and a
range of it, non-ASCII strings, `Loggable`, decimal64, both timestamps, templates, and disabled levels, through the
noop, file, rolling file and both console appenders. Every case is 0 bytes on both threads in both builds, except:

- A cached exception costs 24 B per message on the gflog thread in both builds: `Throwable.getStackTrace()` returns a
  copy of the array.
- A single 300–400 byte allocation once per run under C2, and about 31 KB once per run under `-Xint`, on the gflog
  thread in both builds, from the first interpreted runs of its VarHandle call sites. It doesn't grow with the number
  of messages.
- Rolling a file allocates about 2.7 KB, in both builds.

Until the fix after the sealing commit, `SegmentBuffer.wrap(byte[])` made a `ByteBuffer.wrap(array)` whenever the
array differed from the last one it wrapped. The sync service wraps the calling thread's entry array into one shared
buffer, so with more than one thread logging it allocated 56 bytes per message whenever the thread changed; the
original `UnsafeBuffer.wrap(byte[])` only stored fields. A buffer on a `byte[]` now keeps no `ByteBuffer` at all,
since every access goes to the array. The other `wrap` calls on the logging path wrap a `Buffer`, which only copies
fields: the decoder's views of the ring buffer and of the sync service's buffer. `wrap(ByteBuffer)` and
`wrap(MemorySegment)` still allocate on a new source, and only configuration code calls them.

`GarbageFreeTest` in gflog-core keeps this from regressing. The `garbageFreeTest` task, part of `check`, runs it with
`-XX:-DoEscapeAnalysis` and `--sun-misc-unsafe-memory-access=deny`, for the async and sync services, the file, daily
rolling file and console appenders, and both encodings. Each case must allocate 0 bytes on the calling thread and on
the gflog thread over 50K messages in one of three attempts. A second test has two threads take turns message by
message, so that every commit comes from another thread than the one before. With the Stage 4 `LogBuffer` it fails every case,
with 1.5–2.7 KB on the gflog thread in every attempt.

## API changes for 4.0

- `Buffer.address()` is replaced by `MemorySegment segment()`.
- `MutableBuffer.wrap(long address, int length)` is replaced by `wrap(MemorySegment segment)`.
- `UnsafeBuffer` is replaced by `SegmentBuffer`, and `allocateDirectAlignedPaded` is renamed to
  `allocateDirectAlignedPadded`. `Util.fromUtf8String` returns a `SegmentBuffer`.
- `Util.UNSAFE` and `Util.ARRAY_*_BASE_OFFSET` are removed.
- `Buffer` and `MutableBuffer` are sealed, with `SegmentBuffer` as the only implementation. `SegmentBuffer.putBytes`
  and `wrap(Buffer)` used to fall back to `segment().asByteBuffer()` for other implementations, which allocates two
  objects per call; none exists in gflog, so the logging path never took it, but the API allowed one. Of the gflog
  users checked, ember (gflog 3.0.8) implements neither interface and uses only the gflog-api, the configuration
  classes and the built-in appender factories. The benchmark module's `UnsafeBuffer` no longer implements
  `MutableBuffer`, so the Unsafe sides of `FfmFormattingBenchmark` (native memory) and `FfmMixedProfileBenchmark` go
  through the `Target`/`Tables` harness instead of gflog-core's `Formatting`.
- `ConsoleAppender` with `wrap=false` (the default) writes to a channel on `FileDescriptor.out` or
  `FileDescriptor.err`. It used to follow `System.out` through its wrapper streams, so it no longer follows a stream
  installed with `System.setOut` or `System.setErr`; such setups need `gflog.console.appender.wrap=true`.

## Open issues

- `template5Args` is 2.8% slower with the noop appender (5.2% at Stage 4b). About every 100,000 records the ring buffer wraps, takes the slow path in
  `LogBuffer.claim` for the first time, and C2 recompiles the caller. By then `LogLocalEntry.doCommit` has its own
  C2 compile of 2.7–3.1 KB, above the size C2 inlines into a recompiled caller (`InlineSmallCode`, 2500 bytes), so
  it becomes an out-of-line call. The original `doCommit` was 1.0–1.3 KB, because the Unsafe copy and release store
  were a few instructions. Three fixes were tried and dropped:
  - A heap `byte[]` ring buffer: since JDK 22 `byte[]` view VarHandles support only plain access, so the
    release store needed to publish a record is not available.
  - A separate view for the last template argument, so that only one `with()` inlines the commit: 6.4% slower,
    because more callees ended up too big to inline after the recompile.
  - A `doCommit` small enough for C1 to inline: C1 lowers its size limit with call depth, so it would depend on
    how deeply user code nests its logging calls.
- The gflog thread is 4–5% slower with the file appender when the disk isn't the bottleneck (18% at Stage 4b). What
  remains in the profile is spread thin: every `putByte` and `getByte` on a direct `ByteBuffer` still calls
  `Buffer.session()`, which returns null, and the JDK index checks (`Buffer.checkIndex`, `Preconditions`), together
  about 6% of the gflog thread. A heap output buffer was tried at Stage 3b and helped one benchmark while hurting the
  other, because `FileChannel.write` then copies every flush.
- A heap `byte[]` ring buffer with the record headers in a separate `int[]` (which supports release and acquire)
  would likely fix both issues: the producer copy becomes `System.arraycopy` and the consumer gets the fast heap
  path. The header array costs 50% of the buffer size at today's 8-byte record alignment; coarser alignment costs
  less memory but wastes more padding per record. Not tried.
- `SegmentBuffer` keeps the gflog bounds checks (`gflog.bounds.check`, on by default) on top of the JDK's own, which
  can't be turned off. Turning the gflog checks off showed no measurable gain in the copy benchmark.
- JMH 1.37 calls Unsafe itself, so benchmarks can't run under `--sun-misc-unsafe-memory-access=deny`. The
  benchmarks that compare against Unsafe get it from `benchmark.util.UnsafeAccess`.

## Reproducing

Build with `./gradlew test checkstyleMain checkstyleTest :gflog-benchmark:shadowJar`, then run the `run-*.sh` script
for a stage under `nohup`. Each script copies the current benchmark jar into its results folder and runs it against
the previous stage's jar (the baseline jar for `run-final.sh`). `summarize.py` prints a JMH JSON file as a table.
`FfmSelfCheck` in the benchmark jar compares every formatting variant from Stage 1 against gflog's own output.
The JMH results and logs are written to `results/` and are not checked in.
