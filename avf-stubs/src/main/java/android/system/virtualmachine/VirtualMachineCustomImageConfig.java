package android.system.virtualmachine;

import java.util.List;

/** Stub of the hidden (non-SystemApi) class behind USE_CUSTOM_VIRTUAL_MACHINE. */
public class VirtualMachineCustomImageConfig {
    private VirtualMachineCustomImageConfig() {}

    public Disk[] getDisks() {
        throw new RuntimeException("Stub!");
    }

    public String getInitrdPath() {
        throw new RuntimeException("Stub!");
    }

    public String getKernelPath() {
        throw new RuntimeException("Stub!");
    }

    public String getName() {
        throw new RuntimeException("Stub!");
    }

    public String[] getParams() {
        throw new RuntimeException("Stub!");
    }

    public boolean useNetwork() {
        throw new RuntimeException("Stub!");
    }

    public static final class Disk {
        private Disk() {}

        public static Disk RWDisk(String imagePath) {
            throw new RuntimeException("Stub!");
        }

        public static Disk RODisk(String imagePath) {
            throw new RuntimeException("Stub!");
        }

        public boolean isWritable() {
            throw new RuntimeException("Stub!");
        }

        public String getImagePath() {
            throw new RuntimeException("Stub!");
        }

        public Disk addPartition(Partition p) {
            throw new RuntimeException("Stub!");
        }

        public List<Partition> getPartitions() {
            throw new RuntimeException("Stub!");
        }
    }

    public static final class Partition {
        public final String name;
        public final String imagePath;
        public final boolean writable;
        public final String guid;

        public Partition(String name, String imagePath, boolean writable, String guid) {
            this.name = name;
            this.imagePath = imagePath;
            this.writable = writable;
            this.guid = guid;
        }
    }

    public static final class Builder {
        public Builder() {
            throw new RuntimeException("Stub!");
        }

        public Builder setName(String name) {
            throw new RuntimeException("Stub!");
        }

        public Builder setKernelPath(String kernelPath) {
            throw new RuntimeException("Stub!");
        }

        public Builder setBootloaderPath(String bootloaderPath) {
            throw new RuntimeException("Stub!");
        }

        public Builder setInitrdPath(String initrdPath) {
            throw new RuntimeException("Stub!");
        }

        public Builder addDisk(Disk disk) {
            throw new RuntimeException("Stub!");
        }

        public Builder addParam(String param) {
            throw new RuntimeException("Stub!");
        }

        public Builder useNetwork(boolean network) {
            throw new RuntimeException("Stub!");
        }

        public VirtualMachineCustomImageConfig build() {
            throw new RuntimeException("Stub!");
        }
    }
}
