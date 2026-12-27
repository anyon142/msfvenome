package com.agy.devhub;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/**
 * Pure-Java Binder interface for {@link ShellUserService}, compatible with
 * Shizuku's UserService lifecycle without requiring an external aidl compiler.
 */
public interface IShellService extends IInterface {

    void destroy() throws RemoteException;

    String exec(String command) throws RemoteException;

    abstract class Stub extends Binder implements IShellService {

        private static final String DESCRIPTOR = "com.agy.devhub.IShellService";
        static final int TRANSACTION_destroy = 16777114;
        static final int TRANSACTION_exec = IBinder.FIRST_CALL_TRANSACTION;

        public Stub() {
            this.attachInterface(this, DESCRIPTOR);
        }

        public static IShellService asInterface(IBinder obj) {
            if (obj == null) return null;
            IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin instanceof IShellService) {
                return (IShellService) iin;
            }
            return new Proxy(obj);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(DESCRIPTOR);
                return true;
            }
            if (code == TRANSACTION_destroy) {
                data.enforceInterface(DESCRIPTOR);
                this.destroy();
                if (reply != null) reply.writeNoException();
                return true;
            }
            if (code == TRANSACTION_exec) {
                data.enforceInterface(DESCRIPTOR);
                String command = data.readString();
                String result = this.exec(command);
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeString(result);
                }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }

        private static final class Proxy implements IShellService {
            private final IBinder remote;

            Proxy(IBinder remote) {
                this.remote = remote;
            }

            @Override
            public IBinder asBinder() {
                return remote;
            }

            @Override
            public void destroy() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_destroy, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public String exec(String command) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(command);
                    remote.transact(TRANSACTION_exec, data, reply, 0);
                    reply.readException();
                    return reply.readString();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }
        }
    }
}
