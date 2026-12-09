package android.system.virtualmachine;

import android.content.Context;

/** Stub of the @SystemApi class. Obtained at runtime with {@code context.getSystemService("virtualmachine")}. */
public class VirtualMachineManager {
    public static final int CAPABILITY_PROTECTED_VM = 1;
    public static final int CAPABILITY_NON_PROTECTED_VM = 2;

    public VirtualMachineManager(Context context) {
        throw new RuntimeException("Stub!");
    }

    public int getCapabilities() {
        throw new RuntimeException("Stub!");
    }

    public VirtualMachine create(String name, VirtualMachineConfig config) throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public VirtualMachine get(String name) throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public VirtualMachine getOrCreate(String name, VirtualMachineConfig config) throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }

    public void delete(String name) throws VirtualMachineException {
        throw new RuntimeException("Stub!");
    }
}
