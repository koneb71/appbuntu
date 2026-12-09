package dev.appbuntu.shizuku;

/** Runs in a Shizuku-spawned process as the shell (or root) uid. See AvfGrantUserService. */
interface IAvfGrantService {
    /** Reserved by Shizuku: called by the server before the process is killed. */
    void destroy() = 16777114;

    /**
     * pm grant MANAGE_VIRTUAL_MACHINE + USE_CUSTOM_VIRTUAL_MACHINE, then settings put global
     * hidden_api_blacklist_exemptions. Returns a human-readable transcript; the first line is "OK" or "FAILED".
     */
    String grantAvf(String packageName) = 1;

    /** am force-stop <package>: makes the hidden-API exemption take effect on the next launch. Kills the caller. */
    oneway void forceStop(String packageName) = 2;
}
