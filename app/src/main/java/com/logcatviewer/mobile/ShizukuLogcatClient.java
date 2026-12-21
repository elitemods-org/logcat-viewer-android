package com.logcatviewer.mobile;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

/**
 * Small Java facade over the generated AIDL interface. The Kotlin source set
 * cannot reference AIDL-generated Java symbols directly in this module, so all
 * binder calls go through this class.
 */
public final class ShizukuLogcatClient {
    private final ILogcatUserService service;

    public ShizukuLogcatClient(IBinder binder) {
        this.service = ILogcatUserService.Stub.asInterface(binder);
    }

    public ParcelFileDescriptor startLogcat(String command) throws RemoteException {
        return service.startLogcat(command);
    }

    public void stopLogcat() throws RemoteException {
        service.stopLogcat();
    }

    public String exec(String command) throws RemoteException {
        return service.exec(command);
    }

    public int getUid() throws RemoteException {
        return service.getUid();
    }

    public boolean pingBinder() {
        try {
            return service.asBinder().pingBinder();
        } catch (Exception exception) {
            return false;
        }
    }
}
