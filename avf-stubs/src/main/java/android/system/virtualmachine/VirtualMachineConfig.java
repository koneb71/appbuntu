package android.system.virtualmachine;

import android.content.Context;

/** Stub of the @SystemApi class. Only the builder methods the AVF backend calls are declared. */
public final class VirtualMachineConfig {
    public static final int DEBUG_LEVEL_NONE = 0;
    public static final int DEBUG_LEVEL_FULL = 1;

    public static final int CPU_TOPOLOGY_ONE_CPU = 0;
    public static final int CPU_TOPOLOGY_MATCH_HOST = 1;

    private VirtualMachineConfig() {}

    public VirtualMachineCustomImageConfig getCustomImageConfig() {
        throw new RuntimeException("Stub!");
    }

    public int getDebugLevel() {
        throw new RuntimeException("Stub!");
    }

    public boolean isProtectedVm() {
        throw new RuntimeException("Stub!");
    }

    public long getMemoryBytes() {
        throw new RuntimeException("Stub!");
    }

    public int getCpuTopology() {
        throw new RuntimeException("Stub!");
    }

    public static final class Builder {
        public Builder(Context context) {
            throw new RuntimeException("Stub!");
        }

        public VirtualMachineConfig build() {
            throw new RuntimeException("Stub!");
        }

        public Builder setCustomImageConfig(VirtualMachineCustomImageConfig customImageConfig) {
            throw new RuntimeException("Stub!");
        }

        public Builder setDebugLevel(int debugLevel) {
            throw new RuntimeException("Stub!");
        }

        public Builder setProtectedVm(boolean protectedVm) {
            throw new RuntimeException("Stub!");
        }

        public Builder setMemoryBytes(long memoryBytes) {
            throw new RuntimeException("Stub!");
        }

        public Builder setCpuTopology(int cpuTopology) {
            throw new RuntimeException("Stub!");
        }

        /** Serial device for VM console input, e.g. "hvc0". Lives here in AOSP, not on the custom-image builder. */
        public Builder setConsoleInputDevice(String consoleInputDevice) {
            throw new RuntimeException("Stub!");
        }

        public Builder setVmOutputCaptured(boolean captured) {
            throw new RuntimeException("Stub!");
        }

        public Builder setVmConsoleInputSupported(boolean supported) {
            throw new RuntimeException("Stub!");
        }

        public Builder setConnectVmConsole(boolean supported) {
            throw new RuntimeException("Stub!");
        }
    }
}
