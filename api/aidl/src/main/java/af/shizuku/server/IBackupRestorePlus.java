package af.shizuku.server;

public interface IBackupRestorePlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IBackupRestorePlus
  {

    @Override public java.util.List<android.os.Bundle> listInstalledPackages(boolean includeSystem) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<java.lang.String> getApkPaths(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.ParcelFileDescriptor streamApk(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.Bundle getAppDataSize(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean forceStop(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean clearAppData(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public android.os.ParcelFileDescriptor backupAppData(java.lang.String packageName, boolean includeApk, boolean includeShared) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean restoreAppData(android.os.ParcelFileDescriptor backupStream) throws android.os.RemoteException
    {
      return false;
    }

    @Override public android.os.ParcelFileDescriptor backupExternalData(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean restoreExternalData(java.lang.String packageName, android.os.ParcelFileDescriptor tarStream) throws android.os.RemoteException
    {
      return false;
    }

    @Override public int createInstallSession(java.lang.String packageName) throws android.os.RemoteException
    {
      return 0;
    }

    @Override public boolean writeApkToSession(int sessionId, java.lang.String splitName, android.os.ParcelFileDescriptor apkData) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean commitInstallSession(int sessionId) throws android.os.RemoteException
    {
      return false;
    }

    @Override public void abandonInstallSession(int sessionId) throws android.os.RemoteException
    {
    }

    @Override public java.util.List<android.os.Bundle> getPermissionState(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public int restorePermissions(java.lang.String packageName, java.util.List<android.os.Bundle> permissions) throws android.os.RemoteException
    {
      return 0;
    }

    @Override public boolean isBackupEnabled() throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean requestBmgrBackup(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.util.List<android.os.Bundle> listBmgrBackupSets() throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.lang.String getActiveBackupTransport() throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.Bundle dumpSettings(java.lang.String namespace) throws android.os.RemoteException
    {
      return null;
    }

    @Override public int restoreSettings(java.lang.String namespace, android.os.Bundle settings) throws android.os.RemoteException
    {
      return 0;
    }

    @Override public android.os.ParcelFileDescriptor backupObbData(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean restoreObbData(java.lang.String packageName, android.os.ParcelFileDescriptor tarStream) throws android.os.RemoteException
    {
      return false;
    }

    @Override public android.os.Bundle getPackageMetadata(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<android.os.Bundle> listApkSplits(java.lang.String packageName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.ParcelFileDescriptor streamApkSplit(java.lang.String packageName, java.lang.String fileName) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean freezeApp(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean unfreezeApp(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean isAppFrozen(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public int insertSmsMessages(java.util.List<android.os.Bundle> messages) throws android.os.RemoteException
    {
      return 0;
    }

    @Override public boolean revokeRuntimePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean grantRuntimePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
    {
      return false;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IBackupRestorePlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IBackupRestorePlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IBackupRestorePlus))) {
        return ((af.shizuku.server.IBackupRestorePlus)iin);
      }
      return new af.shizuku.server.IBackupRestorePlus.Stub.Proxy(obj);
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
        case TRANSACTION_listInstalledPackages:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          java.util.List<android.os.Bundle> _result = this.listInstalledPackages(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getApkPaths:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.util.List<java.lang.String> _result = this.getApkPaths(_arg0);
          reply.writeNoException();
          reply.writeStringList(_result);
          break;
        }
        case TRANSACTION_streamApk:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.ParcelFileDescriptor _result = this.streamApk(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getAppDataSize:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.Bundle _result = this.getAppDataSize(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_forceStop:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.forceStop(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_clearAppData:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.clearAppData(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_backupAppData:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _arg1;
          _arg1 = (0!=data.readInt());
          boolean _arg2;
          _arg2 = (0!=data.readInt());
          android.os.ParcelFileDescriptor _result = this.backupAppData(_arg0, _arg1, _arg2);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_restoreAppData:
        {
          android.os.ParcelFileDescriptor _arg0;
          _arg0 = _Parcel.readTypedObject(data, android.os.ParcelFileDescriptor.CREATOR);
          boolean _result = this.restoreAppData(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_backupExternalData:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.ParcelFileDescriptor _result = this.backupExternalData(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_restoreExternalData:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.ParcelFileDescriptor _arg1;
          _arg1 = _Parcel.readTypedObject(data, android.os.ParcelFileDescriptor.CREATOR);
          boolean _result = this.restoreExternalData(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_createInstallSession:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          int _result = this.createInstallSession(_arg0);
          reply.writeNoException();
          reply.writeInt(_result);
          break;
        }
        case TRANSACTION_writeApkToSession:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.lang.String _arg1;
          _arg1 = data.readString();
          android.os.ParcelFileDescriptor _arg2;
          _arg2 = _Parcel.readTypedObject(data, android.os.ParcelFileDescriptor.CREATOR);
          boolean _result = this.writeApkToSession(_arg0, _arg1, _arg2);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_commitInstallSession:
        {
          int _arg0;
          _arg0 = data.readInt();
          boolean _result = this.commitInstallSession(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_abandonInstallSession:
        {
          int _arg0;
          _arg0 = data.readInt();
          this.abandonInstallSession(_arg0);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_getPermissionState:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.util.List<android.os.Bundle> _result = this.getPermissionState(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_restorePermissions:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.util.List<android.os.Bundle> _arg1;
          _arg1 = data.createTypedArrayList(android.os.Bundle.CREATOR);
          int _result = this.restorePermissions(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(_result);
          break;
        }
        case TRANSACTION_isBackupEnabled:
        {
          boolean _result = this.isBackupEnabled();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_requestBmgrBackup:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.requestBmgrBackup(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_listBmgrBackupSets:
        {
          java.util.List<android.os.Bundle> _result = this.listBmgrBackupSets();
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getActiveBackupTransport:
        {
          java.lang.String _result = this.getActiveBackupTransport();
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_dumpSettings:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.Bundle _result = this.dumpSettings(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_restoreSettings:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.Bundle _arg1;
          _arg1 = _Parcel.readTypedObject(data, android.os.Bundle.CREATOR);
          int _result = this.restoreSettings(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(_result);
          break;
        }
        case TRANSACTION_backupObbData:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.ParcelFileDescriptor _result = this.backupObbData(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_restoreObbData:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.ParcelFileDescriptor _arg1;
          _arg1 = _Parcel.readTypedObject(data, android.os.ParcelFileDescriptor.CREATOR);
          boolean _result = this.restoreObbData(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getPackageMetadata:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          android.os.Bundle _result = this.getPackageMetadata(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_listApkSplits:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.util.List<android.os.Bundle> _result = this.listApkSplits(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_streamApkSplit:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          android.os.ParcelFileDescriptor _result = this.streamApkSplit(_arg0, _arg1);
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_freezeApp:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.freezeApp(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_unfreezeApp:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.unfreezeApp(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_isAppFrozen:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.isAppFrozen(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_insertSmsMessages:
        {
          java.util.List<android.os.Bundle> _arg0;
          _arg0 = data.createTypedArrayList(android.os.Bundle.CREATOR);
          int _result = this.insertSmsMessages(_arg0);
          reply.writeNoException();
          reply.writeInt(_result);
          break;
        }
        case TRANSACTION_revokeRuntimePermission:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.revokeRuntimePermission(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_grantRuntimePermission:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.grantRuntimePermission(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        default:
        {
          return super.onTransact(code, data, reply, flags);
        }
      }
      return true;
    }
    private static class Proxy implements af.shizuku.server.IBackupRestorePlus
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

      @Override public java.util.List<android.os.Bundle> listInstalledPackages(boolean includeSystem) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((includeSystem)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_listInstalledPackages, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<java.lang.String> getApkPaths(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<java.lang.String> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getApkPaths, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createStringArrayList();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.ParcelFileDescriptor streamApk(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_streamApk, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle getAppDataSize(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getAppDataSize, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean forceStop(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_forceStop, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean clearAppData(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_clearAppData, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.ParcelFileDescriptor backupAppData(java.lang.String packageName, boolean includeApk, boolean includeShared) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeInt(((includeApk)?(1):(0)));
          _data.writeInt(((includeShared)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_backupAppData, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean restoreAppData(android.os.ParcelFileDescriptor backupStream) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _Parcel.writeTypedObject(_data, backupStream, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_restoreAppData, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.ParcelFileDescriptor backupExternalData(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_backupExternalData, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean restoreExternalData(java.lang.String packageName, android.os.ParcelFileDescriptor tarStream) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _Parcel.writeTypedObject(_data, tarStream, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_restoreExternalData, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public int createInstallSession(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        int _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_createInstallSession, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readInt();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean writeApkToSession(int sessionId, java.lang.String splitName, android.os.ParcelFileDescriptor apkData) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(sessionId);
          _data.writeString(splitName);
          _Parcel.writeTypedObject(_data, apkData, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_writeApkToSession, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean commitInstallSession(int sessionId) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(sessionId);
          boolean _status = mRemote.transact(Stub.TRANSACTION_commitInstallSession, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public void abandonInstallSession(int sessionId) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(sessionId);
          boolean _status = mRemote.transact(Stub.TRANSACTION_abandonInstallSession, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public java.util.List<android.os.Bundle> getPermissionState(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getPermissionState, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public int restorePermissions(java.lang.String packageName, java.util.List<android.os.Bundle> permissions) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        int _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _Parcel.writeTypedList(_data, permissions, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_restorePermissions, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readInt();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean isBackupEnabled() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_isBackupEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean requestBmgrBackup(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_requestBmgrBackup, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> listBmgrBackupSets() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_listBmgrBackupSets, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getActiveBackupTransport() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getActiveBackupTransport, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle dumpSettings(java.lang.String namespace) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(namespace);
          boolean _status = mRemote.transact(Stub.TRANSACTION_dumpSettings, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public int restoreSettings(java.lang.String namespace, android.os.Bundle settings) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        int _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(namespace);
          _Parcel.writeTypedObject(_data, settings, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_restoreSettings, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readInt();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.ParcelFileDescriptor backupObbData(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_backupObbData, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean restoreObbData(java.lang.String packageName, android.os.ParcelFileDescriptor tarStream) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _Parcel.writeTypedObject(_data, tarStream, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_restoreObbData, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle getPackageMetadata(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getPackageMetadata, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> listApkSplits(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_listApkSplits, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.ParcelFileDescriptor streamApkSplit(java.lang.String packageName, java.lang.String fileName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(fileName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_streamApkSplit, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean freezeApp(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_freezeApp, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean unfreezeApp(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_unfreezeApp, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean isAppFrozen(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_isAppFrozen, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public int insertSmsMessages(java.util.List<android.os.Bundle> messages) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        int _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _Parcel.writeTypedList(_data, messages, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_insertSmsMessages, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readInt();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean revokeRuntimePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(permission);
          boolean _status = mRemote.transact(Stub.TRANSACTION_revokeRuntimePermission, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean grantRuntimePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(permission);
          boolean _status = mRemote.transact(Stub.TRANSACTION_grantRuntimePermission, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }
    }
    static final int TRANSACTION_listInstalledPackages = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_getApkPaths = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_streamApk = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_getAppDataSize = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_forceStop = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_clearAppData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_backupAppData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_restoreAppData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
    static final int TRANSACTION_backupExternalData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 8);
    static final int TRANSACTION_restoreExternalData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 9);
    static final int TRANSACTION_createInstallSession = (android.os.IBinder.FIRST_CALL_TRANSACTION + 10);
    static final int TRANSACTION_writeApkToSession = (android.os.IBinder.FIRST_CALL_TRANSACTION + 11);
    static final int TRANSACTION_commitInstallSession = (android.os.IBinder.FIRST_CALL_TRANSACTION + 12);
    static final int TRANSACTION_abandonInstallSession = (android.os.IBinder.FIRST_CALL_TRANSACTION + 13);
    static final int TRANSACTION_getPermissionState = (android.os.IBinder.FIRST_CALL_TRANSACTION + 14);
    static final int TRANSACTION_restorePermissions = (android.os.IBinder.FIRST_CALL_TRANSACTION + 15);
    static final int TRANSACTION_isBackupEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 16);
    static final int TRANSACTION_requestBmgrBackup = (android.os.IBinder.FIRST_CALL_TRANSACTION + 17);
    static final int TRANSACTION_listBmgrBackupSets = (android.os.IBinder.FIRST_CALL_TRANSACTION + 18);
    static final int TRANSACTION_getActiveBackupTransport = (android.os.IBinder.FIRST_CALL_TRANSACTION + 19);
    static final int TRANSACTION_dumpSettings = (android.os.IBinder.FIRST_CALL_TRANSACTION + 20);
    static final int TRANSACTION_restoreSettings = (android.os.IBinder.FIRST_CALL_TRANSACTION + 21);
    static final int TRANSACTION_backupObbData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 22);
    static final int TRANSACTION_restoreObbData = (android.os.IBinder.FIRST_CALL_TRANSACTION + 23);
    static final int TRANSACTION_getPackageMetadata = (android.os.IBinder.FIRST_CALL_TRANSACTION + 24);
    static final int TRANSACTION_listApkSplits = (android.os.IBinder.FIRST_CALL_TRANSACTION + 25);
    static final int TRANSACTION_streamApkSplit = (android.os.IBinder.FIRST_CALL_TRANSACTION + 26);
    static final int TRANSACTION_freezeApp = (android.os.IBinder.FIRST_CALL_TRANSACTION + 27);
    static final int TRANSACTION_unfreezeApp = (android.os.IBinder.FIRST_CALL_TRANSACTION + 28);
    static final int TRANSACTION_isAppFrozen = (android.os.IBinder.FIRST_CALL_TRANSACTION + 29);
    static final int TRANSACTION_insertSmsMessages = (android.os.IBinder.FIRST_CALL_TRANSACTION + 30);
    static final int TRANSACTION_revokeRuntimePermission = (android.os.IBinder.FIRST_CALL_TRANSACTION + 31);
    static final int TRANSACTION_grantRuntimePermission = (android.os.IBinder.FIRST_CALL_TRANSACTION + 32);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IBackupRestorePlus";

  public java.util.List<android.os.Bundle> listInstalledPackages(boolean includeSystem) throws android.os.RemoteException;

  public java.util.List<java.lang.String> getApkPaths(java.lang.String packageName) throws android.os.RemoteException;

  public android.os.ParcelFileDescriptor streamApk(java.lang.String packageName) throws android.os.RemoteException;

  public android.os.Bundle getAppDataSize(java.lang.String packageName) throws android.os.RemoteException;

  public boolean forceStop(java.lang.String packageName) throws android.os.RemoteException;

  public boolean clearAppData(java.lang.String packageName) throws android.os.RemoteException;

  public android.os.ParcelFileDescriptor backupAppData(java.lang.String packageName, boolean includeApk, boolean includeShared) throws android.os.RemoteException;

  public boolean restoreAppData(android.os.ParcelFileDescriptor backupStream) throws android.os.RemoteException;

  public android.os.ParcelFileDescriptor backupExternalData(java.lang.String packageName) throws android.os.RemoteException;

  public boolean restoreExternalData(java.lang.String packageName, android.os.ParcelFileDescriptor tarStream) throws android.os.RemoteException;

  public int createInstallSession(java.lang.String packageName) throws android.os.RemoteException;

  public boolean writeApkToSession(int sessionId, java.lang.String splitName, android.os.ParcelFileDescriptor apkData) throws android.os.RemoteException;

  public boolean commitInstallSession(int sessionId) throws android.os.RemoteException;

  public void abandonInstallSession(int sessionId) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getPermissionState(java.lang.String packageName) throws android.os.RemoteException;

  public int restorePermissions(java.lang.String packageName, java.util.List<android.os.Bundle> permissions) throws android.os.RemoteException;

  public boolean isBackupEnabled() throws android.os.RemoteException;

  public boolean requestBmgrBackup(java.lang.String packageName) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> listBmgrBackupSets() throws android.os.RemoteException;

  public java.lang.String getActiveBackupTransport() throws android.os.RemoteException;

  public android.os.Bundle dumpSettings(java.lang.String namespace) throws android.os.RemoteException;

  public int restoreSettings(java.lang.String namespace, android.os.Bundle settings) throws android.os.RemoteException;

  public android.os.ParcelFileDescriptor backupObbData(java.lang.String packageName) throws android.os.RemoteException;

  public boolean restoreObbData(java.lang.String packageName, android.os.ParcelFileDescriptor tarStream) throws android.os.RemoteException;

  public android.os.Bundle getPackageMetadata(java.lang.String packageName) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> listApkSplits(java.lang.String packageName) throws android.os.RemoteException;

  public android.os.ParcelFileDescriptor streamApkSplit(java.lang.String packageName, java.lang.String fileName) throws android.os.RemoteException;

  public boolean freezeApp(java.lang.String packageName) throws android.os.RemoteException;

  public boolean unfreezeApp(java.lang.String packageName) throws android.os.RemoteException;

  public boolean isAppFrozen(java.lang.String packageName) throws android.os.RemoteException;

  public int insertSmsMessages(java.util.List<android.os.Bundle> messages) throws android.os.RemoteException;

  public boolean revokeRuntimePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException;

  public boolean grantRuntimePermission(java.lang.String packageName, java.lang.String permission) throws android.os.RemoteException;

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
