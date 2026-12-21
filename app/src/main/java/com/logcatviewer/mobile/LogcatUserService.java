package com.logcatviewer.mobile;

import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/**
 * Runs inside Shizuku's user-service process with shell or root identity.
 * The class is instantiated reflectively by the Shizuku server; it is written
 * in Java because the AIDL Stub is generated as a Java source.
 */
public class LogcatUserService extends ILogcatUserService.Stub {
    private Process process;
    private Thread pump;

    @Override
    public synchronized ParcelFileDescriptor startLogcat(String command) throws RemoteException {
        stopLogcatInternal();
        try {
            ProcessBuilder builder = new ProcessBuilder("sh", "-c", command);
            builder.redirectErrorStream(true);
            process = builder.start();
            final Process started = process;

            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            final ParcelFileDescriptor.AutoCloseOutputStream write =
                    new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
            pump = new Thread(() -> {
                try {
                    InputStream input = started.getInputStream();
                    try {
                        byte[] buffer = new byte[64 * 1024];
                        int count;
                        while ((count = input.read(buffer)) >= 0) {
                            write.write(buffer, 0, count);
                        }
                    } finally {
                        try {
                            input.close();
                        } catch (IOException ignored) {
                        }
                        try {
                            write.close();
                        } catch (IOException ignored) {
                        }
                    }
                } catch (IOException ignored) {
                    // Expected when the app closes the pipe or stops the stream.
                } finally {
                    started.destroy();
                }
            }, "logcat-pump");
            pump.setDaemon(true);
            pump.start();
            return pipe[0];
        } catch (IOException exception) {
            throw new RemoteException("Could not start logcat: " + exception.getMessage());
        }
    }

    @Override
    public synchronized void stopLogcat() throws RemoteException {
        stopLogcatInternal();
    }

    private void stopLogcatInternal() {
        Process current = process;
        process = null;
        if (current != null) {
            current.destroy();
        }
        Thread thread = pump;
        pump = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    @Override
    public String exec(String command) throws RemoteException {
        Process started = null;
        try {
            ProcessBuilder builder = new ProcessBuilder("sh", "-c", command);
            builder.redirectErrorStream(true);
            started = builder.start();
            final Process proc = started;
            final StringBuffer output = new StringBuffer();            Thread reader = new Thread(() -> {
                try {
                    InputStream input = proc.getInputStream();
                    byte[] buffer = new byte[8 * 1024];
                    int count;
                    while ((count = input.read(buffer)) >= 0) {
                        output.append(new String(buffer, 0, count, java.nio.charset.StandardCharsets.UTF_8));
                    }
                } catch (IOException ignored) {
                }
            }, "shell-reader");
            reader.setDaemon(true);
            reader.start();

            boolean finished = started.waitFor(30, TimeUnit.SECONDS);
            if (!finished) {
                started.destroy();
                reader.interrupt();
            }
            reader.join(2000);
            int code = finished ? started.exitValue() : -1;
            return "EXIT:" + code + "\n" + output;
        } catch (Exception exception) {
            if (started != null) {
                started.destroy();
            }
            return "EXIT:-1\n" + exception;
        }
    }

    @Override
    public int getUid() {
        return android.os.Process.myUid();
    }

    @Override
    public void destroy() {
        stopLogcatInternal();
        System.exit(0);
    }
}
