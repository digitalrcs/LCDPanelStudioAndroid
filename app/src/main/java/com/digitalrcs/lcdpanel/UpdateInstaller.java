package com.digitalrcs.lcdpanel;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.*;

/** Android remains the final installer; only a newer APK with our current signer is offered. */
public final class UpdateInstaller {
  public static void validate(Context context, File apk, String version) throws Exception {
    PackageManager pm = context.getPackageManager();
    int flags =
        Build.VERSION.SDK_INT >= 28
            ? PackageManager.GET_SIGNING_CERTIFICATES
            : PackageManager.GET_SIGNATURES;
    PackageInfo installed = pm.getPackageInfo(context.getPackageName(), flags),
        candidate = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
    if (candidate == null
        || !context.getPackageName().equals(candidate.packageName)
        || !version.replaceFirst("^v", "").equals(candidate.versionName))
      throw new IOException("Downloaded APK does not match this app and release");
    long
        current =
            Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode,
        newCode =
            Build.VERSION.SDK_INT >= 28 ? candidate.getLongVersionCode() : candidate.versionCode;
    if (newCode <= current)
      throw new IOException("The downloaded APK is not newer than the installed app");
    Signature[] ours = signers(installed), theirs = signers(candidate);
    if (ours == null
        || theirs == null
        || ours.length == 0
        || ours.length != theirs.length
        || !new HashSet<>(Arrays.asList(ours)).equals(new HashSet<>(Arrays.asList(theirs))))
      throw new IOException("Update signing certificate does not match this installation");
  }

  private static Signature[] signers(PackageInfo info) {
    return Build.VERSION.SDK_INT >= 28
        ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners())
        : info.signatures;
  }

  public static void launch(Activity activity, File apk) {
    Intent intent =
        new Intent(Intent.ACTION_VIEW)
            .setDataAndType(
                FileProvider.getUriForFile(activity, activity.getPackageName() + ".updates", apk),
                "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    activity.startActivity(intent);
  }
}
