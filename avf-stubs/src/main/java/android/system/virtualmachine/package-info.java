/**
 * Hand-written signatures of the system-only Android Virtualization Framework API that backend-avf calls.
 * Verified against AOSP packages/modules/Virtualization/libs/framework-virtualization (main and android16-release,
 * identical public surface). Compiled with compileOnly and never packaged; AvfLinkageTest checks every member
 * against the device framework reflectively.
 */
package android.system.virtualmachine;
