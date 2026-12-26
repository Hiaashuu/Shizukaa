package af.shizuku.server;

public interface IDeviceControlPlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IDeviceControlPlus
  {

    @Override public boolean setAirplaneModeEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setWifiEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setBluetoothEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setMobileDataEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setNfcEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setUsbFunction(java.lang.String function) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean reboot(java.lang.String reason) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean shutdown() throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setScreenBrightness(int level) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setAutoBrightnessEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setScreenTimeout(int ms) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setAutoRotateEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setStreamVolume(int stream, int level) throws android.os.RemoteException
    {
      return false;
    }

    @Override public int getStreamVolume(int stream) throws android.os.RemoteException
    {
      return 0;
    }

    @Override public boolean setFontScale(float scale) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setAnimationsEnabled(boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean putSetting(java.lang.String namespace, java.lang.String key, java.lang.String value) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.lang.String getSetting(java.lang.String namespace, java.lang.String key) throws android.os.RemoteException
    {
      return null;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IDeviceControlPlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IDeviceControlPlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IDeviceControlPlus))) {
        return ((af.shizuku.server.IDeviceControlPlus)iin);
      }
      return new af.shizuku.server.IDeviceControlPlus.Stub.Proxy(obj);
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
        case TRANSACTION_setAirplaneModeEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setAirplaneModeEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setWifiEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setWifiEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setBluetoothEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setBluetoothEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setMobileDataEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setMobileDataEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setNfcEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setNfcEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setUsbFunction:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.setUsbFunction(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_reboot:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.reboot(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_shutdown:
        {
          boolean _result = this.shutdown();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setScreenBrightness:
        {
          int _arg0;
          _arg0 = data.readInt();
          boolean _result = this.setScreenBrightness(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setAutoBrightnessEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setAutoBrightnessEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setScreenTimeout:
        {
          int _arg0;
          _arg0 = data.readInt();
          boolean _result = this.setScreenTimeout(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setAutoRotateEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setAutoRotateEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setStreamVolume:
        {
          int _arg0;
          _arg0 = data.readInt();
          int _arg1;
          _arg1 = data.readInt();
          boolean _result = this.setStreamVolume(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getStreamVolume:
        {
          int _arg0;
          _arg0 = data.readInt();
          int _result = this.getStreamVolume(_arg0);
          reply.writeNoException();
          reply.writeInt(_result);
          break;
        }
        case TRANSACTION_setFontScale:
        {
          float _arg0;
          _arg0 = data.readFloat();
          boolean _result = this.setFontScale(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setAnimationsEnabled:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          boolean _result = this.setAnimationsEnabled(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_putSetting:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.lang.String _arg2;
          _arg2 = data.readString();
          boolean _result = this.putSetting(_arg0, _arg1, _arg2);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getSetting:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.lang.String _result = this.getSetting(_arg0, _arg1);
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
    private static class Proxy implements af.shizuku.server.IDeviceControlPlus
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

      @Override public boolean setAirplaneModeEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAirplaneModeEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setWifiEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setWifiEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setBluetoothEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setBluetoothEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setMobileDataEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setMobileDataEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setNfcEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setNfcEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setUsbFunction(java.lang.String function) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(function);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setUsbFunction, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean reboot(java.lang.String reason) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(reason);
          boolean _status = mRemote.transact(Stub.TRANSACTION_reboot, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean shutdown() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_shutdown, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setScreenBrightness(int level) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(level);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setScreenBrightness, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setAutoBrightnessEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAutoBrightnessEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setScreenTimeout(int ms) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(ms);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setScreenTimeout, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setAutoRotateEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAutoRotateEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setStreamVolume(int stream, int level) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(stream);
          _data.writeInt(level);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setStreamVolume, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public int getStreamVolume(int stream) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        int _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(stream);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getStreamVolume, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readInt();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setFontScale(float scale) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeFloat(scale);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setFontScale, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setAnimationsEnabled(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAnimationsEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean putSetting(java.lang.String namespace, java.lang.String key, java.lang.String value) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(namespace);
          _data.writeString(key);
          _data.writeString(value);
          boolean _status = mRemote.transact(Stub.TRANSACTION_putSetting, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getSetting(java.lang.String namespace, java.lang.String key) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(namespace);
          _data.writeString(key);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getSetting, _data, _reply, 0);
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
    static final int TRANSACTION_setAirplaneModeEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_setWifiEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_setBluetoothEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_setMobileDataEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_setNfcEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_setUsbFunction = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_reboot = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_shutdown = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
    static final int TRANSACTION_setScreenBrightness = (android.os.IBinder.FIRST_CALL_TRANSACTION + 8);
    static final int TRANSACTION_setAutoBrightnessEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 9);
    static final int TRANSACTION_setScreenTimeout = (android.os.IBinder.FIRST_CALL_TRANSACTION + 10);
    static final int TRANSACTION_setAutoRotateEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 11);
    static final int TRANSACTION_setStreamVolume = (android.os.IBinder.FIRST_CALL_TRANSACTION + 12);
    static final int TRANSACTION_getStreamVolume = (android.os.IBinder.FIRST_CALL_TRANSACTION + 13);
    static final int TRANSACTION_setFontScale = (android.os.IBinder.FIRST_CALL_TRANSACTION + 14);
    static final int TRANSACTION_setAnimationsEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 15);
    static final int TRANSACTION_putSetting = (android.os.IBinder.FIRST_CALL_TRANSACTION + 16);
    static final int TRANSACTION_getSetting = (android.os.IBinder.FIRST_CALL_TRANSACTION + 17);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IDeviceControlPlus";

  public boolean setAirplaneModeEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setWifiEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setBluetoothEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setMobileDataEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setNfcEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setUsbFunction(java.lang.String function) throws android.os.RemoteException;

  public boolean reboot(java.lang.String reason) throws android.os.RemoteException;

  public boolean shutdown() throws android.os.RemoteException;

  public boolean setScreenBrightness(int level) throws android.os.RemoteException;

  public boolean setAutoBrightnessEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setScreenTimeout(int ms) throws android.os.RemoteException;

  public boolean setAutoRotateEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean setStreamVolume(int stream, int level) throws android.os.RemoteException;

  public int getStreamVolume(int stream) throws android.os.RemoteException;

  public boolean setFontScale(float scale) throws android.os.RemoteException;

  public boolean setAnimationsEnabled(boolean enabled) throws android.os.RemoteException;

  public boolean putSetting(java.lang.String namespace, java.lang.String key, java.lang.String value) throws android.os.RemoteException;

  public java.lang.String getSetting(java.lang.String namespace, java.lang.String key) throws android.os.RemoteException;
}
