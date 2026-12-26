/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: aidl -p/data/user/0/com.agy/files/.gemini/antigravity-app/brain/41b41f73-775d-4cfb-820d-5c084c3ba8e9/scratch/framework.aidl -o/data/user/0/com.agy/files/.gemini/antigravity-app/brain/41b41f73-775d-4cfb-820d-5c084c3ba8e9/scratch/out_app_process -I/storage/emulated/0/AndroidCSProjects/ShizukaaX/runtime/app-process/src/main/aidl /storage/emulated/0/AndroidCSProjects/ShizukaaX/runtime/app-process/src/main/aidl/com/rosan/app_process/IProcessManager.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
package com.rosan.app_process;
public interface IProcessManager extends android.os.IInterface
{
  /** Default implementation for IProcessManager. */
  public static class Default implements com.rosan.app_process.IProcessManager
  {
    @Override public void exit(int code) throws android.os.RemoteException
    {
    }
    // remote binder transact: 2
    @Override public com.rosan.app_process.IRemoteProcess remoteProcess(java.util.List<java.lang.String> cmdList, java.util.Map<java.lang.String,java.lang.String> env, java.lang.String directory) throws android.os.RemoteException
    {
      return null;
    }
    @Override public com.rosan.app_process.ParcelableBinder serviceBinder(android.content.ComponentName componentName) throws android.os.RemoteException
    {
      return null;
    }
    @Override public void linkDeathTo(com.rosan.app_process.ParcelableBinder pBinder) throws android.os.RemoteException
    {
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }
  /** Local-side IPC implementation stub class. */
  public static abstract class Stub extends android.os.Binder implements com.rosan.app_process.IProcessManager
  {
    /** Construct the stub and attach it to the interface. */
    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }
    /**
     * Cast an IBinder object into an com.rosan.app_process.IProcessManager interface,
     * generating a proxy if needed.
     */
    public static com.rosan.app_process.IProcessManager asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof com.rosan.app_process.IProcessManager))) {
        return ((com.rosan.app_process.IProcessManager)iin);
      }
      return new com.rosan.app_process.IProcessManager.Stub.Proxy(obj);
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
        case TRANSACTION_exit:
        {
          int _arg0;
          _arg0 = data.readInt();
          this.exit(_arg0);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_remoteProcess:
        {
          java.util.List<java.lang.String> _arg0;
          _arg0 = data.createStringArrayList();
          java.util.Map<java.lang.String,java.lang.String> _arg1;
          {
            int N = data.readInt();
            _arg1 = N < 0 ? null : new java.util.HashMap<>();
            java.util.stream.IntStream.range(0, N).forEach(i -> {
              String k = data.readString();
              java.lang.String v;
              v = data.readString();
              _arg1.put(k, v);
            });
          }
          java.lang.String _arg2;
          _arg2 = data.readString();
          com.rosan.app_process.IRemoteProcess _result = this.remoteProcess(_arg0, _arg1, _arg2);
          reply.writeNoException();
          reply.writeStrongInterface(_result);
          break;
        }
        case TRANSACTION_serviceBinder:
        {
          android.content.ComponentName _arg0;
          _arg0 = _Parcel.readTypedObject(data, android.content.ComponentName.CREATOR);
          com.rosan.app_process.ParcelableBinder _result = this.serviceBinder(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_linkDeathTo:
        {
          com.rosan.app_process.ParcelableBinder _arg0;
          _arg0 = _Parcel.readTypedObject(data, com.rosan.app_process.ParcelableBinder.CREATOR);
          this.linkDeathTo(_arg0);
          reply.writeNoException();
          break;
        }
        default:
        {
          return super.onTransact(code, data, reply, flags);
        }
      }
      return true;
    }
    private static class Proxy implements com.rosan.app_process.IProcessManager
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
      @Override public void exit(int code) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(code);
          boolean _status = mRemote.transact(Stub.TRANSACTION_exit, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }
      // remote binder transact: 2
      @Override public com.rosan.app_process.IRemoteProcess remoteProcess(java.util.List<java.lang.String> cmdList, java.util.Map<java.lang.String,java.lang.String> env, java.lang.String directory) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        com.rosan.app_process.IRemoteProcess _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeStringList(cmdList);
          if (env == null) {
            _data.writeInt(-1);
          } else {
            _data.writeInt(env.size());
            env.forEach((k, v) -> {
              _data.writeString(k);
              _data.writeString(v);
            });
          }
          _data.writeString(directory);
          boolean _status = mRemote.transact(Stub.TRANSACTION_remoteProcess, _data, _reply, 0);
          _reply.readException();
          _result = com.rosan.app_process.IRemoteProcess.Stub.asInterface(_reply.readStrongBinder());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
      @Override public com.rosan.app_process.ParcelableBinder serviceBinder(android.content.ComponentName componentName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        com.rosan.app_process.ParcelableBinder _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _Parcel.writeTypedObject(_data, componentName, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_serviceBinder, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, com.rosan.app_process.ParcelableBinder.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
      @Override public void linkDeathTo(com.rosan.app_process.ParcelableBinder pBinder) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _Parcel.writeTypedObject(_data, pBinder, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_linkDeathTo, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }
    }
    static final int TRANSACTION_exit = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_remoteProcess = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_serviceBinder = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_linkDeathTo = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
  }
  /** @hide */
  public static final java.lang.String DESCRIPTOR = "com.rosan.app_process.IProcessManager";
  public void exit(int code) throws android.os.RemoteException;
  // remote binder transact: 2
  public com.rosan.app_process.IRemoteProcess remoteProcess(java.util.List<java.lang.String> cmdList, java.util.Map<java.lang.String,java.lang.String> env, java.lang.String directory) throws android.os.RemoteException;
  public com.rosan.app_process.ParcelableBinder serviceBinder(android.content.ComponentName componentName) throws android.os.RemoteException;
  public void linkDeathTo(com.rosan.app_process.ParcelableBinder pBinder) throws android.os.RemoteException;
  /** @hide */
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
  }
}
