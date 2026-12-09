package dev.appbuntu.runtime

object BackendSelector {
    /** Preferred order when the user has not chosen. */
    val order: List<BackendId> = listOf(BackendId.AVF, BackendId.PROOT)

    fun select(capabilities: Map<BackendId, Capability>, override: BackendId?): BackendId? {
        if (override != null && capabilities[override]?.available == true) return override
        return order.firstOrNull { capabilities[it]?.available == true }
    }
}
