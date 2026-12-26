package af.shizuku.server;

public interface IPackageGovernorPlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IPackageGovernorPlus
  {

    @Override public boolean grantPermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean revokePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.util.List<java.lang.String> getGrantedPermissions(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean uninstallForUser(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean restoreSystemApp(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean suspendApp(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean unsuspendApp(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean isAppSuspended(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean installApk(java.lang.String apkPath) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean isAppDebuggable(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean isBackupAllowed(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.lang.String getAppDataDir(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IPackageGovernorPlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IPackageGovernorPlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IPackageGovernorPlus))) {
        return ((af.shizuku.server.IPackageGovernorPlus)iin);
      }
      return new af.shizuku.server.IPackageGovernorPlus.Stub.Proxy(obj);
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
        case TRANSACTION_grantPermission:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.grantPermission(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_revokePermission:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.revokePermission(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getGrantedPermissions:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.util.List<java.lang.String> _result = this.getGrantedPermissions(_arg0);
          reply.writeNoException();
          reply.writeStringList(_result);
          break;
        }
        case TRANSACTION_uninstallForUser:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.uninstallForUser(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_restoreSystemApp:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.restoreSystemApp(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_suspendApp:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.suspendApp(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_unsuspendApp:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.unsuspendApp(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_isAppSuspended:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.isAppSuspended(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_installApk:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.installApk(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_isAppDebuggable:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.isAppDebuggable(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_isBackupAllowed:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.isBackupAllowed(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getAppDataDir:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _result = this.getAppDataDir(_arg0);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        default:
        {
          return super.onTransact(code, data, reply, flags);
        }
      }
      return true;
    }
    private static class Proxy implements af.shizuku.server.IPackageGovernorPlus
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

      @Override public boolean grantPermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(permission);
          boolean _status = mRemote.transact(Stub.TRANSACTION_grantPermission, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean revokePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(permission);
          boolean _status = mRemote.transact(Stub.TRANSACTION_revokePermission, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<java.lang.String> getGrantedPermissions(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<java.lang.String> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getGrantedPermissions, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createStringArrayList();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean uninstallForUser(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_uninstallForUser, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean restoreSystemApp(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_restoreSystemApp, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean suspendApp(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_suspendApp, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean unsuspendApp(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_unsuspendApp, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean isAppSuspended(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_isAppSuspended, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean installApk(java.lang.String apkPath) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(apkPath);
          boolean _status = mRemote.transact(Stub.TRANSACTION_installApk, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean isAppDebuggable(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_isAppDebuggable, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean isBackupAllowed(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_isBackupAllowed, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getAppDataDir(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getAppDataDir, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
    }
    static final int TRANSACTION_grantPermission = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_revokePermission = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_getGrantedPermissions = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_uninstallForUser = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_restoreSystemApp = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_suspendApp = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_unsuspendApp = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_isAppSuspended = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
    static final int TRANSACTION_installApk = (android.os.IBinder.FIRST_CALL_TRANSACTION + 8);
    static final int TRANSACTION_isAppDebuggable = (android.os.IBinder.FIRST_CALL_TRANSACTION + 9);
    static final int TRANSACTION_isBackupAllowed = (android.os.IBinder.FIRST_CALL_TRANSACTION + 10);
    static final int TRANSACTION_getAppDataDir = (android.os.IBinder.FIRST_CALL_TRANSACTION + 11);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IPackageGovernorPlus";

  public boolean grantPermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException;

  public boolean revokePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException;

  public java.util.List<java.lang.String> getGrantedPermissions(java.lang.String packageName) throws android.os.RemoteException;

  public boolean uninstallForUser(java.lang.String packageName) throws android.os.RemoteException;

  public boolean restoreSystemApp(java.lang.String packageName) throws android.os.RemoteException;

  public boolean suspendApp(java.lang.String packageName) throws android.os.RemoteException;

  public boolean unsuspendApp(java.lang.String packageName) throws android.os.RemoteException;

  public boolean isAppSuspended(java.lang.String packageName) throws android.os.RemoteException;

  public boolean installApk(java.lang.String apkPath) throws android.os.RemoteException;

  public boolean isAppDebuggable(java.lang.String packageName) throws android.os.RemoteException;

  public boolean isBackupAllowed(java.lang.String packageName) throws android.os.RemoteException;

  public java.lang.String getAppDataDir(java.lang.String packageName) throws android.os.RemoteException;
}
