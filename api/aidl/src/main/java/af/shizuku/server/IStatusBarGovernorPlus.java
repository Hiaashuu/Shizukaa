package af.shizuku.server;
public interface IStatusBarGovernorPlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IStatusBarGovernorPlus
  {

    @Override public boolean disableExpansion() throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean enableExpansion() throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean clickTile(java.lang.String component) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.lang.String getCurrentTiles() throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean setTiles(java.lang.String tileList) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean collapse() throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean expandSettings() throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean addTile(java.lang.String tileSpec) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean removeTile(java.lang.String tileSpec) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean moveTileToPosition(java.lang.String tileSpec, int position) throws android.os.RemoteException
    {
      return false;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IStatusBarGovernorPlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IStatusBarGovernorPlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IStatusBarGovernorPlus))) {
        return ((af.shizuku.server.IStatusBarGovernorPlus)iin);
      }
      return new af.shizuku.server.IStatusBarGovernorPlus.Stub.Proxy(obj);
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
        case TRANSACTION_disableExpansion:
        {
          boolean _result = this.disableExpansion();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_enableExpansion:
        {
          boolean _result = this.enableExpansion();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_clickTile:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.clickTile(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getCurrentTiles:
        {
          java.lang.String _result = this.getCurrentTiles();
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_setTiles:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.setTiles(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_collapse:
        {
          boolean _result = this.collapse();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_expandSettings:
        {
          boolean _result = this.expandSettings();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_addTile:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.addTile(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_removeTile:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.removeTile(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_moveTileToPosition:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          int _arg1;
          _arg1 = data.readInt();
          boolean _result = this.moveTileToPosition(_arg0, _arg1);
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
    private static class Proxy implements af.shizuku.server.IStatusBarGovernorPlus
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

      @Override public boolean disableExpansion() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_disableExpansion, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean enableExpansion() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_enableExpansion, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean clickTile(java.lang.String component) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(component);
          boolean _status = mRemote.transact(Stub.TRANSACTION_clickTile, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getCurrentTiles() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getCurrentTiles, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setTiles(java.lang.String tileList) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(tileList);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setTiles, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean collapse() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_collapse, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean expandSettings() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_expandSettings, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean addTile(java.lang.String tileSpec) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(tileSpec);
          boolean _status = mRemote.transact(Stub.TRANSACTION_addTile, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean removeTile(java.lang.String tileSpec) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(tileSpec);
          boolean _status = mRemote.transact(Stub.TRANSACTION_removeTile, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean moveTileToPosition(java.lang.String tileSpec, int position) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(tileSpec);
          _data.writeInt(position);
          boolean _status = mRemote.transact(Stub.TRANSACTION_moveTileToPosition, _data, _reply, 0);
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
    static final int TRANSACTION_disableExpansion = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_enableExpansion = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_clickTile = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_getCurrentTiles = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_setTiles = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_collapse = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_expandSettings = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_addTile = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
    static final int TRANSACTION_removeTile = (android.os.IBinder.FIRST_CALL_TRANSACTION + 8);
    static final int TRANSACTION_moveTileToPosition = (android.os.IBinder.FIRST_CALL_TRANSACTION + 9);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IStatusBarGovernorPlus";

  public boolean disableExpansion() throws android.os.RemoteException;

  public boolean enableExpansion() throws android.os.RemoteException;

  public boolean clickTile(java.lang.String component) throws android.os.RemoteException;

  public java.lang.String getCurrentTiles() throws android.os.RemoteException;

  public boolean setTiles(java.lang.String tileList) throws android.os.RemoteException;

  public boolean collapse() throws android.os.RemoteException;

  public boolean expandSettings() throws android.os.RemoteException;

  public boolean addTile(java.lang.String tileSpec) throws android.os.RemoteException;

  public boolean removeTile(java.lang.String tileSpec) throws android.os.RemoteException;

  public boolean moveTileToPosition(java.lang.String tileSpec, int position) throws android.os.RemoteException;
}
