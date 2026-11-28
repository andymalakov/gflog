package com.epam.deltix.gflog.core.appender;

import com.epam.deltix.gflog.api.LogDebug;
import com.epam.deltix.gflog.api.LogLevel;
import com.epam.deltix.gflog.core.layout.Layout;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;


public class ConsoleAppender extends NioAppender<WritableByteChannel> {

    protected final boolean wrap;
    protected final boolean stderr;

    protected ConsoleAppender(final String name,
                              final LogLevel level,
                              final int bufferCapacity,
                              final int flushCapacity,
                              final Layout layout,
                              final boolean wrap,
                              final boolean stderr) {
        super(name, level, bufferCapacity, flushCapacity, layout);

        this.wrap = wrap;
        this.stderr = stderr;
    }

    @Override
    protected void closeChannel(final WritableByteChannel channel) {
        // skip
    }

    @Override
    protected WritableByteChannel openChannel() {
        if (!wrap) {
            try {
                // the process stdout/stderr, a stream set with System.setOut/setErr needs wrap
                return new FileOutputStream(stderr ? FileDescriptor.err : FileDescriptor.out).getChannel();
            } catch (final Throwable e) {
                LogDebug.warn("can't open system out/err channel. Will use wrapper. Error: " + e.getMessage());
            }
        }

        final PrintStream stream = stderr ? System.err : System.out;
        return Channels.newChannel(stream);
    }

}
