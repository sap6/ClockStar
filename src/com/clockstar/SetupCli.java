package com.clockstar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.IBinder;
import java.lang.reflect.Method;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

public final class SetupCli {
    public static final String TARGET_PKG = "com.clockstar";
    public static final int SHIZUKU_REQ_CODE = 7702;
    public static final String ADB_SETUP_CMD =
            "adb shell 'CLASSPATH=$(pm path com.clockstar | cut -d: -f2) app_process / com.clockstar.SetupCli'";

    public interface BinderLookup {
        IBinder getService(String name) throws Exception;
    }

    private SetupCli() {}

    public static void main(String[] args) {
        try {
            BinderLookup lookup =
                    name ->
                            (IBinder)
                                    Class.forName("android.os.ServiceManager")
                                            .getMethod("getService", String.class)
                                            .invoke(null, name);
            int uid = resolvePackageUid(lookup, TARGET_PKG, 0);
            grantPermissionsAndPromoted(lookup, TARGET_PKG, uid, 0);
            execBroadcast("ensure_channel");
            lockChannelSecret(lookup, TARGET_PKG, uid);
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
            if (isShizukuAvailable()) {
                Shizuku.requestPermission(SHIZUKU_REQ_CODE);
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean isChannelLockscreenSecret(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        NotificationChannel ch = nm.getNotificationChannel(ClockChipManager.CHANNEL_ID);
        return ch != null && ch.getLockscreenVisibility() == Notification.VISIBILITY_SECRET;
    }

    public static boolean areNotificationsAllowed(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        return nm != null
                && nm.areNotificationsEnabled()
                && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isFullSetupComplete(Context context) {
        return SamsungClockPrefs.hasWriteSecureSettings(context)
                && isChannelLockscreenSecret(context)
                && areNotificationsAllowed(context);
    }

    public static boolean runShizukuSetup(Context context) throws Exception {
        if (!hasShizukuPermission()) return false;
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        ClockChipManager.ensureChannelExists(appCtx);
        int uid = appCtx.getApplicationInfo().uid;
        BinderLookup lookup =
                name -> {
                    IBinder raw = SystemServiceHelper.getSystemService(name);
                    return raw != null ? new ShizukuBinderWrapper(raw) : null;
                };
        grantPermissionsAndPromoted(lookup, appCtx.getPackageName(), uid, uid / 100000);
        lockChannelSecret(lookup, appCtx.getPackageName(), uid);
        ClockChipManager.apply(appCtx);
        return isFullSetupComplete(appCtx);
    }

    private static int resolvePackageUid(BinderLookup lookup, String pkg, int userId)
            throws Exception {
        IBinder pmBinder = lookup.getService("package");
        if (pmBinder == null) {
            throw new IllegalStateException("Package manager service unavailable");
        }
        Object ipm = asInterface("android.content.pm.IPackageManager$Stub", pmBinder);
        try {
            Method m = ipm.getClass().getMethod("getPackageUid", String.class, long.class, int.class);
            int uid = (Integer) m.invoke(ipm, pkg, 0L, userId);
            if (uid > 0) return uid;
        } catch (NoSuchMethodException ignored) {
            Method m = ipm.getClass().getMethod("getPackageUid", String.class, int.class, int.class);
            int uid = (Integer) m.invoke(ipm, pkg, 0, userId);
            if (uid > 0) return uid;
        }
        throw new IllegalStateException("Could not resolve UID for " + pkg);
    }

    private static void grantPermissionsAndPromoted(
            BinderLookup lookup, String pkg, int uid, int userId) throws Exception {
        IBinder permBinder = lookup.getService("permissionmgr");
        if (permBinder != null) {
            Object ipm = asInterface("android.permission.IPermissionManager$Stub", permBinder);
            grantSinglePermission(ipm, pkg, "android.permission.WRITE_SECURE_SETTINGS", userId);
            for (String optionalPerm :
                    new String[] {
                        "android.permission.POST_NOTIFICATIONS",
                        "android.permission.READ_PHONE_STATE"
                    }) {
                try {
                    grantSinglePermission(ipm, pkg, optionalPerm, userId);
                } catch (Throwable ignored) {
                }
            }
        }

        IBinder notifBinder = lookup.getService("notification");
        if (notifBinder != null) {
            Object inm = asInterface("android.app.INotificationManager$Stub", notifBinder);
            try {
                inm.getClass()
                        .getMethod(
                                "setCanBePromoted",
                                String.class,
                                int.class,
                                boolean.class,
                                boolean.class)
                        .invoke(inm, pkg, uid, true, true);
            } catch (NoSuchMethodException ignored) {
            }
        }

        // Move headless installs out of STANDBY_BUCKET_NEVER (50) into ACTIVE (10) so JobScheduler works.
        try {
            IBinder usageBinder = lookup.getService("usagestats");
            if (usageBinder != null) {
                Object iusm =
                        asInterface("android.app.usage.IUsageStatsManager$Stub", usageBinder);
                iusm.getClass()
                        .getMethod("setAppStandbyBucket", String.class, int.class, int.class)
                        .invoke(iusm, pkg, 10, userId);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void grantSinglePermission(
            Object ipm, String pkg, String permission, int userId) throws Exception {
        try {
            ipm.getClass()
                    .getMethod(
                            "grantRuntimePermission",
                            String.class,
                            String.class,
                            String.class,
                            int.class)
                    .invoke(ipm, pkg, permission, "default:0", userId);
        } catch (NoSuchMethodException e) {
            ipm.getClass()
                    .getMethod("grantRuntimePermission", String.class, String.class, int.class)
                    .invoke(ipm, pkg, permission, userId);
        }
    }

    private static void lockChannelSecret(BinderLookup lookup, String pkg, int uid)
            throws Exception {
        IBinder notifBinder = lookup.getService("notification");
        if (notifBinder == null) {
            throw new IllegalStateException("Notification service unavailable");
        }
        Object inm = asInterface("android.app.INotificationManager$Stub", notifBinder);
        inm.getClass()
                .getMethod(
                        "updateNotificationChannelForPackage",
                        String.class,
                        int.class,
                        NotificationChannel.class)
                .invoke(inm, pkg, uid, ClockChipManager.buildSecretChannel());
    }

    private static Object asInterface(String stubClassName, IBinder binder) throws Exception {
        return Class.forName(stubClassName)
                .getMethod("asInterface", IBinder.class)
                .invoke(null, binder);
    }

    private static void execBroadcast(String op) throws Exception {
        Process proc =
                new ProcessBuilder(
                                "/system/bin/cmd",
                                "activity",
                                "broadcast",
                                "--receiver-foreground",
                                "-n",
                                TARGET_PKG + "/.ShellCmdReceiver",
                                "-a",
                                "com.clockstar.CMD",
                                "--es",
                                "op",
                                op)
                        .redirectErrorStream(true)
                        .start();
        proc.getInputStream().readAllBytes();
        proc.waitFor();
    }
}
