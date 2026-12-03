package com.clockstar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.IBinder;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

public final class SetupCli {
    private static final String TARGET_PKG = "com.clockstar";
    public static final int SHIZUKU_REQ_CODE = 7702;
    public static final String ADB_SETUP_CMD =
            "adb shell 'CLASSPATH=$(pm path com.clockstar | cut -d: -f2) app_process / com.clockstar.SetupCli'";

    private interface BinderLookup {
        IBinder getService(String name) throws Exception;
    }

    private SetupCli() {}

    public static void main(String[] args) {
        try {
            BinderLookup lookup = name -> (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, name);
            int uid = resolvePackageUid(lookup, TARGET_PKG, 0);
            Object inm = grantPermissionsAndPromoted(lookup, TARGET_PKG, uid, 0);
            execBroadcast("ensure_channel");
            lockChannelSecret(inm, TARGET_PKG, uid);
            execBroadcast("apply");
            System.out.println("SUCCESS: ClockStar setup completed (uid=" + uid + ").");
        } catch (Throwable t) {
            System.err.println("ERROR: SetupCli failed: " + t.getMessage());
            t.printStackTrace(System.err);
            System.exit(1);
        }
    }

    public static boolean isShizukuAvailable() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean hasShizukuPermission() {
        try {
            return isShizukuAvailable()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void requestShizukuPermission() {
        try {
            if (isShizukuAvailable()) Shizuku.requestPermission(SHIZUKU_REQ_CODE);
        } catch (Throwable ignored) {
        }
    }

    public static boolean isChannelLockscreenSecret(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        NotificationChannel ch = nm.getNotificationChannel(ClockChipManager.CHANNEL_ID);
        return ch != null && ch.getLockscreenVisibility() == Notification.VISIBILITY_SECRET;
    }

    public static boolean areNotificationsAllowed(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null
                && nm.areNotificationsEnabled()
                && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isFullSetupComplete(Context c) {
        return SamsungClockPrefs.hasWriteSecureSettings(c)
                && isChannelLockscreenSecret(c)
                && areNotificationsAllowed(c);
    }

    public static boolean runShizukuSetup(Context c) throws Exception {
        if (!hasShizukuPermission()) return false;
        Context appCtx = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        ClockChipManager.ensureChannelExists(appCtx);
        int uid = appCtx.getApplicationInfo().uid;
        BinderLookup lookup = name -> {
            IBinder raw = SystemServiceHelper.getSystemService(name);
            return raw != null ? new ShizukuBinderWrapper(raw) : null;
        };
        Object inm = grantPermissionsAndPromoted(lookup, appCtx.getPackageName(), uid, uid / 100000);
        lockChannelSecret(inm, appCtx.getPackageName(), uid);
        ClockChipManager.apply(appCtx);
        return isFullSetupComplete(appCtx);
    }

    private static int resolvePackageUid(BinderLookup lookup, String pkg, int userId) throws Exception {
        Object ipm = asInterface("android.content.pm.IPackageManager$Stub", lookup.getService("package"));
        int uid;
        try {
            uid = (Integer) call(ipm, "getPackageUid", new Class<?>[] {String.class, long.class, int.class}, pkg, 0L, userId);
        } catch (NoSuchMethodException ignored) {
            uid = (Integer) call(ipm, "getPackageUid", new Class<?>[] {String.class, int.class, int.class}, pkg, 0, userId);
        }
        if (uid > 0) return uid;
        throw new IllegalStateException("Could not resolve UID for " + pkg);
    }

    private static Object grantPermissionsAndPromoted(
            BinderLookup lookup, String pkg, int uid, int userId) throws Exception {
        IBinder permBinder = lookup.getService("permissionmgr");
        if (permBinder != null) {
            Object ipm = asInterface("android.permission.IPermissionManager$Stub", permBinder);
            grantSinglePermission(ipm, pkg, "android.permission.WRITE_SECURE_SETTINGS", userId);
            for (String perm : new String[] {
                "android.permission.POST_NOTIFICATIONS", "android.permission.READ_PHONE_STATE"
            }) {
                try {
                    grantSinglePermission(ipm, pkg, perm, userId);
                } catch (Throwable ignored) {
                }
            }
        }

        Object inm = asInterface("android.app.INotificationManager$Stub", lookup.getService("notification"));
        try {
            call(inm, "setCanBePromoted",
                    new Class<?>[] {String.class, int.class, boolean.class, boolean.class},
                    pkg, uid, true, true);
        } catch (NoSuchMethodException ignored) {
        }

        // Move headless installs out of STANDBY_BUCKET_NEVER (50) into ACTIVE (10) so JobScheduler works.
        try {
            IBinder usageBinder = lookup.getService("usagestats");
            if (usageBinder != null) {
                Object iusm = asInterface("android.app.usage.IUsageStatsManager$Stub", usageBinder);
                call(iusm, "setAppStandbyBucket",
                        new Class<?>[] {String.class, int.class, int.class}, pkg, 10, userId);
            }
        } catch (Throwable ignored) {
        }
        return inm;
    }

    private static void grantSinglePermission(Object ipm, String pkg, String perm, int userId)
            throws Exception {
        try {
            call(ipm, "grantRuntimePermission",
                    new Class<?>[] {String.class, String.class, String.class, int.class},
                    pkg, perm, "default:0", userId);
        } catch (NoSuchMethodException e) {
            call(ipm, "grantRuntimePermission",
                    new Class<?>[] {String.class, String.class, int.class}, pkg, perm, userId);
        }
    }

    private static void lockChannelSecret(Object inm, String pkg, int uid) throws Exception {
        call(inm, "updateNotificationChannelForPackage",
                new Class<?>[] {String.class, int.class, NotificationChannel.class},
                pkg, uid, ClockChipManager.buildSecretChannel());
    }

    private static Object asInterface(String stubClass, IBinder binder) throws Exception {
        if (binder == null) throw new IllegalStateException("Service unavailable: " + stubClass);
        return Class.forName(stubClass).getMethod("asInterface", IBinder.class).invoke(null, binder);
    }

    private static Object call(Object target, String name, Class<?>[] types, Object... args)
            throws Exception {
        return target.getClass().getMethod(name, types).invoke(target, args);
    }

    private static void execBroadcast(String op) throws Exception {
        Process p = new ProcessBuilder(
                        "/system/bin/cmd", "activity", "broadcast", "--receiver-foreground",
                        "-n", TARGET_PKG + "/.ShellCmdReceiver", "-a", "com.clockstar.CMD",
                        "--es", "op", op)
                .redirectErrorStream(true)
                .start();
        p.getInputStream().readAllBytes();
        p.waitFor();
    }
}
