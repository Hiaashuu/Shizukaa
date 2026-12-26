package af.shizuku.server;
public interface IWindowManagerPlus extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IWindowManagerPlus
  {

    @Override public void forceResizable(java.lang.String packageName, boolean enabled) throws android.os.RemoteException
    {
    }

    @Override public void pinToRegion(int taskId, android.graphics.Rect region) throws android.os.RemoteException
    {
    }

    @Override public void setAsBubble(int taskId, boolean enabled) throws android.os.RemoteException
    {
    }

    @Override public void configureBubbleBar(android.os.Bundle settings) throws android.os.RemoteException
    {
    }

    @Override public void setAlwaysOnTop(int taskId, boolean enabled) throws android.os.RemoteException
    {
    }

    @Override public void setImmersiveMode(boolean enabled) throws android.os.RemoteException
    {
    }

    @Override public void setDexHighRefreshRate(boolean enabled) throws android.os.RemoteException
    {
    }

    @Override public android.os.Bundle getVisibleWindows() throws android.os.RemoteException
    {
      return null;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IWindowManagerPlus
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IWindowManagerPlus asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IWindowManagerPlus))) {
        return ((af.shizuku.server.IWindowManagerPlus)iin);
      }
      return new af.shizuku.server.IWindowManagerPlus.Stub.Proxy(obj);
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
        case TRANSACTION_forceResizable:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _arg1;
          _arg1 = (0!=data.readInt());
          this.forceResizable(_arg0, _arg1);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_pinToRegion:
        {
          int _arg0;
          _arg0 = data.readInt();
          android.graphics.Rect _arg1;
          _arg1 = _Parcel.readTypedObject(data, android.graphics.Rect.CREATOR);
          this.pinToRegion(_arg0, _arg1);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_setAsBubble:
        {
          int _arg0;
          _arg0 = data.readInt();
          boolean _arg1;
          _arg1 = (0!=data.readInt());
          this.setAsBubble(_arg0, _arg1);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_configureBubbleBar:
        {
          android.os.Bundle _arg0;
          _arg0 = _Parcel.readTypedObject(data, android.os.Bundle.CREATOR);
          this.configureBubbleBar(_arg0);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_setAlwaysOnTop:
        {
          int _arg0;
          _arg0 = data.readInt();
          boolean _arg1;
          _arg1 = (0!=data.readInt());
          this.setAlwaysOnTop(_arg0, _arg1);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_setImmersiveMode:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          this.setImmersiveMode(_arg0);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_setDexHighRefreshRate:
        {
          boolean _arg0;
          _arg0 = (0!=data.readInt());
          this.setDexHighRefreshRate(_arg0);
          reply.writeNoException();
          break;
        }
        case TRANSACTION_getVisibleWindows:
        {
          android.os.Bundle _result = this.getVisibleWindows();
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
    private static class Proxy implements af.shizuku.server.IWindowManagerPlus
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

      @Override public void forceResizable(java.lang.String packageName, boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_forceResizable, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public void pinToRegion(int taskId, android.graphics.Rect region) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(taskId);
          _Parcel.writeTypedObject(_data, region, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_pinToRegion, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public void setAsBubble(int taskId, boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(taskId);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAsBubble, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public void configureBubbleBar(android.os.Bundle settings) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _Parcel.writeTypedObject(_data, settings, 0);
          boolean _status = mRemote.transact(Stub.TRANSACTION_configureBubbleBar, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public void setAlwaysOnTop(int taskId, boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(taskId);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAlwaysOnTop, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public void setImmersiveMode(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setImmersiveMode, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public void setDexHighRefreshRate(boolean enabled) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(((enabled)?(1):(0)));
          boolean _status = mRemote.transact(Stub.TRANSACTION_setDexHighRefreshRate, _data, _reply, 0);
          _reply.readException();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
      }

      @Override public android.os.Bundle getVisibleWindows() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getVisibleWindows, _data, _reply, 0);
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
    static final int TRANSACTION_forceResizable = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_pinToRegion = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_setAsBubble = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_configureBubbleBar = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_setAlwaysOnTop = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_setImmersiveMode = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_setDexHighRefreshRate = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_getVisibleWindows = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IWindowManagerPlus";

  public void forceResizable(java.lang.String packageName, boolean enabled) throws android.os.RemoteException;

  public void pinToRegion(int taskId, android.graphics.Rect region) throws android.os.RemoteException;

  public void setAsBubble(int taskId, boolean enabled) throws android.os.RemoteException;

  public void configureBubbleBar(android.os.Bundle settings) throws android.os.RemoteException;

  public void setAlwaysOnTop(int taskId, boolean enabled) throws android.os.RemoteException;

  public void setImmersiveMode(boolean enabled) throws android.os.RemoteException;

  public void setDexHighRefreshRate(boolean enabled) throws android.os.RemoteException;

  public android.os.Bundle getVisibleWindows() throws android.os.RemoteException;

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
