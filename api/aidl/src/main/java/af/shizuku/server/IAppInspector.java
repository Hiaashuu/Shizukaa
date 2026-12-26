package af.shizuku.server;

public interface IAppInspector extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IAppInspector
  {

    @Override public android.os.ParcelFileDescriptor backupViaSystemAgent(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean dumpHeap(int pid, java.lang.String destPath) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.lang.String readLogcat(java.lang.String packageName, int maxLines) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<java.lang.String> getOpenFiles(int pid) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<java.lang.String> getExportedProviders(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.Bundle callContentProvider(java.lang.String uri, java.lang.String method, java.lang.String arg) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<android.os.Bundle> queryContentProvider(java.lang.String uri, java.lang.String projection) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.lang.String getDumpsys(java.lang.String serviceName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.lang.String readProcFile(int pid, java.lang.String filename) throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.Bundle getRunningAppPids() throws android.os.RemoteException
    {
      return null;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IAppInspector
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IAppInspector asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IAppInspector))) {
        return ((af.shizuku.server.IAppInspector)iin);
      }
      return new af.shizuku.server.IAppInspector.Stub.Proxy(obj);
    }
    @Override public android.os.IBinder asBinder()
    {
      return this;
    }
    @Override public boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags) throws android.os.RemoteException
    {
      java.lang.String descriptor = DESCRIPTOR;
      if (code >= android.os.IBinder.FIRST_CALL_TRANSACTION && code <= android.os.IBinder.LAST_CALL_TRANSACTION) {
        data.enforceInterface(descriptor);
      }
      if (code == INTERFACE_TRANSACTION) {
        reply.writeString(descriptor);
        return true;
      }
      switch (code)
      {
        case TRANSACTION_backupViaSystemAgent:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.ParcelFileDescriptor _result = this.backupViaSystemAgent(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_dumpHeap:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.dumpHeap(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_readLogcat:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          int _arg1;
          _arg1 = data.readInt();
          java.lang.String _result = this.readLogcat(_arg0, _arg1);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_getOpenFiles:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.util.List<java.lang.String> _result = this.getOpenFiles(_arg0);
          reply.writeNoException();
          reply.writeStringList(_result);
          break;
        }
        case TRANSACTION_getExportedProviders:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.util.List<java.lang.String> _result = this.getExportedProviders(_arg0);
          reply.writeNoException();
          reply.writeStringList(_result);
          break;
        }
        case TRANSACTION_callContentProvider:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.lang.String _arg2;
          _arg2 = data.readString();
          android.os.Bundle _result = this.callContentProvider(_arg0, _arg1, _arg2);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_queryContentProvider:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.util.List<android.os.Bundle> _result = this.queryContentProvider(_arg0, _arg1);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getDumpsys:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _result = this.getDumpsys(_arg0);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_readProcFile:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.lang.String _result = this.readProcFile(_arg0, _arg1);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_getRunningAppPids:
        {
          android.os.Bundle _result = this.getRunningAppPids();
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        default:
        {
          return super.onTransact(code, data, reply, flags);
        }
      }
      return true;
    }
    private static class Proxy implements af.shizuku.server.IAppInspector
    {
      private android.os.IBinder mRemote;
      Proxy(android.os.IBinder remote)
      {
        mRemote = remote;
      }
      @Override public android.os.IBinder asBinder()
      {
        return mRemote;
      }
      public java.lang.String getInterfaceDescriptor()
      {
        return DESCRIPTOR;
      }

      @Override public android.os.ParcelFileDescriptor backupViaSystemAgent(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_backupViaSystemAgent, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean dumpHeap(int pid, java.lang.String destPath) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(pid);
          _data.writeString(destPath);
          boolean _status = mRemote.transact(Stub.TRANSACTION_dumpHeap, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String readLogcat(java.lang.String packageName, int maxLines) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeInt(maxLines);
          boolean _status = mRemote.transact(Stub.TRANSACTION_readLogcat, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<java.lang.String> getOpenFiles(int pid) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<java.lang.String> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(pid);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getOpenFiles, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createStringArrayList();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<java.lang.String> getExportedProviders(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<java.lang.String> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getExportedProviders, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createStringArrayList();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle callContentProvider(java.lang.String uri, java.lang.String method, java.lang.String arg) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(uri);
          _data.writeString(method);
          _data.writeString(arg);
          boolean _status = mRemote.transact(Stub.TRANSACTION_callContentProvider, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> queryContentProvider(java.lang.String uri, java.lang.String projection) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(uri);
          _data.writeString(projection);
          boolean _status = mRemote.transact(Stub.TRANSACTION_queryContentProvider, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getDumpsys(java.lang.String serviceName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(serviceName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getDumpsys, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String readProcFile(int pid, java.lang.String filename) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(pid);
          _data.writeString(filename);
          boolean _status = mRemote.transact(Stub.TRANSACTION_readProcFile, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle getRunningAppPids() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getRunningAppPids, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
    }
    static final int TRANSACTION_backupViaSystemAgent = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_dumpHeap = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_readLogcat = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_getOpenFiles = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_getExportedProviders = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_callContentProvider = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_queryContentProvider = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_getDumpsys = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
    static final int TRANSACTION_readProcFile = (android.os.IBinder.FIRST_CALL_TRANSACTION + 8);
    static final int TRANSACTION_getRunningAppPids = (android.os.IBinder.FIRST_CALL_TRANSACTION + 9);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IAppInspector";

  public android.os.ParcelFileDescriptor backupViaSystemAgent(java.lang.String packageName) throws android.os.RemoteException;

  public boolean dumpHeap(int pid, java.lang.String destPath) throws android.os.RemoteException;

  public java.lang.String readLogcat(java.lang.String packageName, int maxLines) throws android.os.RemoteException;

  public java.util.List<java.lang.String> getOpenFiles(int pid) throws android.os.RemoteException;

  public java.util.List<java.lang.String> getExportedProviders(java.lang.String packageName) throws android.os.RemoteException;

  public android.os.Bundle callContentProvider(java.lang.String uri, java.lang.String method, java.lang.String arg) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> queryContentProvider(java.lang.String uri, java.lang.String projection) throws android.os.RemoteException;

  public java.lang.String getDumpsys(java.lang.String serviceName) throws android.os.RemoteException;

  public java.lang.String readProcFile(int pid, java.lang.String filename) throws android.os.RemoteException;

  public android.os.Bundle getRunningAppPids() throws android.os.RemoteException;

  static class _Parcel {
    static private <T> T readTypedObject(
        android.os.Parcel parcel,
        android.os.Parcelable.Creator<T> c) {
      if (parcel.readInt() != 0) {
          return c.createFromParcel(parcel);
      } else {
          return null;
      }
    }
    static private <T extends android.os.Parcelable> void writeTypedObject(
        android.os.Parcel parcel, T value, int parcelableFlags) {
      if (value != null) {
        parcel.writeInt(1);
        value.writeToParcel(parcel, parcelableFlags);
      } else {
        parcel.writeInt(0);
      }
    }
    static private <T extends android.os.Parcelable> void writeTypedList(
        android.os.Parcel parcel, java.util.List<T> value, int parcelableFlags) {
      if (value == null) {
        parcel.writeInt(-1);
      } else {
        int N = value.size();
        int i = 0;
        parcel.writeInt(N);
        while (i < N) {
    writeTypedObject(parcel, value.get(i), parcelableFlags);
          i++;
        }
      }
    }
  }
}
