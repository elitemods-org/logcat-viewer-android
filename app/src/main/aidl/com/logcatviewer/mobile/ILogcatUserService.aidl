package com.logcatviewer.mobile;

import android.os.ParcelFileDescriptor;

/**
 * Runs inside Shizuku's user-service process with shell or root identity.
 * The destroy transaction id is reserved by the Shizuku server.
 */
interface ILogcatUserService {
    void destroy() = 16777114;

    void stopLogcat() = 1;

    ParcelFileDescriptor startLogcat(String command) = 2;

    String exec(String command) = 3;

    int getUid() = 4;
}
