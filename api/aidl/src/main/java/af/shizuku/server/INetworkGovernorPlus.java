package af.shizuku.server;
public interface INetworkGovernorPlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.INetworkGovernorPlus
  {

    @Override public boolean setPrivateDns(java.lang.String mode, java.lang.String hostname) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean restrictAppNetwork(java.lang.String packageName, boolean restricted) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean isAppNetworkRestricted(java.lang.String packageName) throws android.os.RemoteException
    {
      return false;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.INetworkGovernorPlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.INetworkGovernorPlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.INetworkGovernorPlus))) {
        return ((af.shizuku.server.INetworkGovernorPlus)iin);
      }
      return new af.shizuku.server.INetworkGovernorPlus.Stub.Proxy(obj);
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
        case TRANSACTION_setPrivateDns:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.setPrivateDns(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_restrictAppNetwork:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _arg1;
          _arg1 = (0!=data.readInt());
          boolean _result = this.restrictAppNetwork(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_isAppNetworkRestricted:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.isAppNetworkRestricted(_arg0);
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
    private static class Proxy implements af.shizuku.server.INetworkGovernorPlus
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

      @Override public boolean setPrivateDns(java.lang.String mode, java.lang.String hostname) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(mode);
          _data.writeString(hostname);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setPrivateDns, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean restrictAppNetwork(java.lang.String packageName, boolean restricted) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeInt(((restricted)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_restrictAppNetwork, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean isAppNetworkRestricted(java.lang.String packageName) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          boolean _status = mRemote.transact(Stub.TRANSACTION_isAppNetworkRestricted, _data, _reply, 0);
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
    static final int TRANSACTION_setPrivateDns = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_restrictAppNetwork = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_isAppNetworkRestricted = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.INetworkGovernorPlus";

  public boolean setPrivateDns(java.lang.String mode, java.lang.String hostname) throws android.os.RemoteException;

  public boolean restrictAppNetwork(java.lang.String packageName, boolean restricted) throws android.os.RemoteException;

  public boolean isAppNetworkRestricted(java.lang.String packageName) throws android.os.RemoteException;
}
