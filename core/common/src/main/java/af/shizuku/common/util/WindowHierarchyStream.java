package af.shizuku.common.util;

import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Parcelable;
import android.os.RemoteException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class WindowHierarchyStream {

    public static final int TRANSACTION_OPEN = 0x00484945;
    public static final String DESCRIPTOR = "af.shizuku.common.IWindowHierarchyStream";

    private WindowHierarchyStream() {}

    public interface Source {
        ParcelFileDescriptor open() throws IOException, RemoteException;
    }

    public static boolean onTransact(int code, Parcel data, Parcel reply, Source source)
            throws RemoteException {
        if (code != TRANSACTION_OPEN) return false;
        data.enforceInterface(DESCRIPTOR);
        if (reply == null) throw new IllegalArgumentException("Hierarchy stream requires a reply");
        try (ParcelFileDescriptor stream = source.open()) {
            reply.writeNoException();
            reply.writeInt(stream == null ? 0 : 1);
            if (stream != null) stream.writeToParcel(reply, Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
        } catch (IOException e) {
            throw new IllegalStateException("Could not open hierarchy stream", e);
        }
        return true;
    }

    public static ParcelFileDescriptor open(IBinder binder) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (!binder.transact(TRANSACTION_OPEN, data, reply, 0)) return null;
            reply.readException();
            return reply.readInt() == 0 ? null : ParcelFileDescriptor.CREATOR.createFromParcel(reply);
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    public static ParcelFileDescriptor pipe(String xml) throws IOException {
        byte[] bytes = xml != null ? xml.getBytes(StandardCharsets.UTF_8) : new byte[0];
        ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createReliablePipe();
        Thread writer = new Thread(() -> {

            ParcelFileDescriptor.AutoCloseOutputStream output =
                    new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
            try {
                output.write(bytes);
                output.close();
            } catch (IOException e) {
                try {
                    pipe[1].closeWithError("Hierarchy stream write failed");
                } catch (IOException ignored) {
                    try {
                        output.close();
                    } catch (IOException ignoredClose) {
                    }
                }
            }
        }, "aicore-hierarchy");
        writer.setDaemon(true);
        try {
            writer.start();
        } catch (RuntimeException | Error e) {
            pipe[0].close();
            pipe[1].close();
            throw e;
        }
        return pipe[0];
    }
}
