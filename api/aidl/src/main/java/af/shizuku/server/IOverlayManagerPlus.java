package af.shizuku.server;
public interface IOverlayManagerPlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IOverlayManagerPlus
  {

    @Override public boolean setOverlayEnabled(java.lang.String packageName, boolean enabled) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setHighestPriority(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.util.List<java.lang.String> getAllOverlays() throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean injectResourceOverlay(java.lang.String targetPackage, java.lang.String resourceName, int type, java.lang.String value) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean prepareShadowMount(java.lang.String callingPackage, java.lang.String partition) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean setActiveThemePackage(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IOverlayManagerPlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IOverlayManagerPlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IOverlayManagerPlus))) {
        return ((af.shizuku.server.IOverlayManagerPlus)iin);
      }
      return new af.shizuku.server.IOverlayManagerPlus.Stub.Proxy(obj);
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
        case TRANSACTION_setOverlayEnabled:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _arg1;
          _arg1 = (0!=data.readInt());
          boolean _result = this.setOverlayEnabled(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setHighestPriority:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.setHighestPriority(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getAllOverlays:
        {
          java.util.List<java.lang.String> _result = this.getAllOverlays();
          reply.writeNoException();
          reply.writeStringList(_result);
          break;
        }
        case TRANSACTION_injectResourceOverlay:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          int _arg2;
          _arg2 = data.readInt();
          java.lang.String _arg3;
          _arg3 = data.readString();
          boolean _result = this.injectResourceOverlay(_arg0, _arg1, _arg2, _arg3);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_prepareShadowMount:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.prepareShadowMount(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_setActiveThemePackage:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.setActiveThemePackage(_arg0);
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
    private static class Proxy implements af.shizuku.server.IOverlayManagerPlus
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

      @Override public boolean setOverlayEnabled(java.lang.String packageName, boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setOverlayEnabled, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setHighestPriority(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setHighestPriority, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<java.lang.String> getAllOverlays() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<java.lang.String> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getAllOverlays, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createStringArrayList();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean injectResourceOverlay(java.lang.String targetPackage, java.lang.String resourceName, int type, java.lang.String value) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(targetPackage);
          _data.writeString(resourceName);
          _data.writeInt(type);
          _data.writeString(value);
          boolean _status = mRemote.transact(Stub.TRANSACTION_injectResourceOverlay, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean prepareShadowMount(java.lang.String callingPackage, java.lang.String partition) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(callingPackage);
          _data.writeString(partition);
          boolean _status = mRemote.transact(Stub.TRANSACTION_prepareShadowMount, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setActiveThemePackage(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setActiveThemePackage, _data, _reply, 0);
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
    static final int TRANSACTION_setOverlayEnabled = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_setHighestPriority = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_getAllOverlays = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_injectResourceOverlay = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_prepareShadowMount = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_setActiveThemePackage = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IOverlayManagerPlus";

  public boolean setOverlayEnabled(java.lang.String packageName, boolean enabled) throws android.os.RemoteException;

  public boolean setHighestPriority(java.lang.String packageName) throws android.os.RemoteException;

  public java.util.List<java.lang.String> getAllOverlays() throws android.os.RemoteException;

  public boolean injectResourceOverlay(java.lang.String targetPackage, java.lang.String resourceName, int type, java.lang.String value) throws android.os.RemoteException;

  public boolean prepareShadowMount(java.lang.String callingPackage, java.lang.String partition) throws android.os.RemoteException;

  public boolean setActiveThemePackage(java.lang.String packageName) throws android.os.RemoteException;
}
