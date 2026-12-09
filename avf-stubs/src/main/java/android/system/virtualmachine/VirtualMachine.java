package android.system.virtualmachine;

import android.os.ParcelFileDescriptor;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.Executor;

/** Stub of the @SystemApi class. Instances come from {@link VirtualMachineManager}. */
public class VirtualMachine implements AutoCloseable {
    public static final String MANAGE_VIRTUAL_MACHINE_PERMISSION = "android.permission.MANAGE_VIRTUAL_MACHINE";
    public static final String USE_CUSTOM_VIRTUAL_MACHINE_PERMISSION = "android.permission.USE_CUSTOM_VIRTUAL_MACHINE";

    public static final long MIN_VSOCK_PORT = 1024;
    public static final long MAX_VSOCK_PORT = (1L << 32) - 1;

    public static final int STATUS_STOPPED = 0;
    public static final int STATUS_RUNNING = 1;
    public static final int STATUS_DELETED = 2;

    private VirtualMachine() {}

    public String getName() {
        throw new RuntimeException("Stub!");
    }

    public VirtualMachineConfig getConfig() {
        throw new RuntimeException("Stub!");
    }

    public int getStatus() {
        throw new RuntimeException("Stub!");
    }

    public void setCallback(Executor executor, VirtualMachineCallback callback) {
        throw new RuntimeException("Stub!");
    }

    public void clearCallback() {
        throw new RuntimeException("Stub!");
    }

    public void run() throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public InputStream getConsoleOutput() throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public OutputStream getConsoleInput() throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public InputStream getLogOutput() throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public void stop() throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    @Override
    public void close() {
        throw new RuntimeException("Stub!");
    }

    public ParcelFileDescriptor connectVsock(long port) throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }
}
