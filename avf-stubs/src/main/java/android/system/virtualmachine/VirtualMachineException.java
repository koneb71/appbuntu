package android.system.virtualmachine;

/**
 * Stub of the @SystemApi class. Constructors are package-private in the framework too; only the framework
 * instantiates it, the app only catches it.
 */
public class VirtualMachineException extends Exception {
    VirtualMachineException(String message) {
        super(message);
    }

    VirtualMachineException(String message, Throwable cause) {
        super(message, cause);
    }

    VirtualMachineException(Throwable cause) {
        super(cause);
    }
}
