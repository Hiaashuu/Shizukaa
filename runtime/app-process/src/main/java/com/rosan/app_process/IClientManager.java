/*
 * This file is auto-generated.  DO NOT MODIFY.
 * Using: aidl -p/data/user/0/com.agy/files/.gemini/antigravity-app/brain/41b41f73-775d-4cfb-820d-5c084c3ba8e9/scratch/framework.aidl -o/data/user/0/com.agy/files/.gemini/antigravity-app/brain/41b41f73-775d-4cfb-820d-5c084c3ba8e9/scratch/out_app_process -I/storage/emulated/0/AndroidCSProjects/ShizukaaX/runtime/app-process/src/main/aidl /storage/emulated/0/AndroidCSProjects/ShizukaaX/runtime/app-process/src/main/aidl/com/rosan/app_process/IClientManager.aidl
 *
 * DO NOT CHECK THIS FILE INTO A CODE TREE (e.g. git, etc..).
 * ALWAYS GENERATE THIS FILE FROM UPDATED AIDL COMPILER
 * AS A BUILD INTERMEDIATE ONLY. THIS IS NOT SOURCE CODE.
 */
package com.rosan.app_process;
public interface IClientManager extends android.os.IInterface
{
  /** Default implementation for IClientManager. */
  public static class Default implements com.rosan.app_process.IClientManager
  {
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }
  /** Local-side IPC implementation stub class. */
  public static abstract class Stub extends android.os.Binder implements com.rosan.app_process.IClientManager
  {
    /** Construct the stub and attach it to the interface. */
    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }
    /**
     * Cast an IBinder object into an com.rosan.app_process.IClientManager interface,
     * generating a proxy if needed.
     */
    public static com.rosan.app_process.IClientManager asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof com.rosan.app_process.IClientManager))) {
        return ((com.rosan.app_process.IClientManager)iin);
      }
      return new com.rosan.app_process.IClientManager.Stub.Proxy(obj);
    }
    @Override public android.os.IBinder asBinder()
    {
      return this;
    }
    @Override public boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags) throws android.os.RemoteException
    {
      java.lang.String descriptor = DESCRIPTOR;
      if (code == INTERFACE_TRANSACTION) {
        reply.writeString(descriptor);
        return true;
      }
      switch (code)
      {
        default:
        {
          return super.onTransact(code, data, reply, flags);
        }
      }
    }
    private static class Proxy implements com.rosan.app_process.IClientManager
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
    }
  }
  /** @hide */
  public static final java.lang.String DESCRIPTOR = "com.rosan.app_process.IClientManager";
}
