package dev.appbuntu.runtime

/** Guest-side service ports. Under proot these are directly on 127.0.0.1; under AVF they sit behind vsock. */
object GuestPorts {
    const val AGENT = 7680
    const val TTYD = 7681
    const val NOVNC = 6080
    /** vsock port the AVF guest forwards to 127.0.0.1:[NOVNC]. */
    const val VSOCK_NOVNC = 7682
    const val VNC = 5901
}
