package af.shizuku.server;

public interface IPrivilegedDataSource extends android.os.IInterface
{

  public static class Default implements af.shizuku.server.IPrivilegedDataSource
  {

    @Override public android.os.ParcelFileDescriptor screenshotAsPfd() throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean injectTap(int x, int y) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean injectText(java.lang.String text) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean injectSwipe(int startX, int startY, int endX, int endY, int durationMs) throws android.os.RemoteException
    {
      return false;
    }

    @Override public boolean injectKeyEvent(int keyCode) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.util.List<android.os.Bundle> getSmsMessages(java.lang.String folder, int maxCount) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean sendSms(java.lang.String recipient, java.lang.String body) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.util.List<android.os.Bundle> getContacts(int maxCount) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<android.os.Bundle> getCallLog(int maxCount) throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.Bundle getPhoneInfo() throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<android.os.Bundle> getCalendarEvents(int maxCount) throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.util.List<android.os.Bundle> getAccounts() throws android.os.RemoteException
    {
      return null;
    }

    @Override public android.os.Bundle getLastKnownLocation() throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean setAppOpsMode(java.lang.String packageName, java.lang.String op, java.lang.String mode) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.lang.String getAppOpsMode(java.lang.String packageName, java.lang.String op) throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean dismissKeyguard() throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.util.List<android.os.Bundle> getSavedWifiNetworks() throws android.os.RemoteException
    {
      return null;
    }

    @Override public java.lang.String getClipboard() throws android.os.RemoteException
    {
      return null;
    }

    @Override public boolean setClipboard(java.lang.String text) throws android.os.RemoteException
    {
      return false;
    }

    @Override public java.lang.String getNotifications() throws android.os.RemoteException
    {
      return null;
    }
    @Override
    public android.os.IBinder asBinder() {
      return null;
    }
  }

  public static abstract class Stub extends android.os.Binder implements af.shizuku.server.IPrivilegedDataSource
  {

    @SuppressWarnings("this-escape")
    public Stub()
    {
      this.attachInterface(this, DESCRIPTOR);
    }

    public static af.shizuku.server.IPrivilegedDataSource asInterface(android.os.IBinder obj)
    {
      if ((obj==null)) {
        return null;
      }
      android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
      if (((iin!=null)&&(iin instanceof af.shizuku.server.IPrivilegedDataSource))) {
        return ((af.shizuku.server.IPrivilegedDataSource)iin);
      }
      return new af.shizuku.server.IPrivilegedDataSource.Stub.Proxy(obj);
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
        case TRANSACTION_screenshotAsPfd:
        {
          android.os.ParcelFileDescriptor _result = this.screenshotAsPfd();
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_injectTap:
        {
          int _arg0;
          _arg0 = data.readInt();
          int _arg1;
          _arg1 = data.readInt();
          boolean _result = this.injectTap(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_injectText:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.injectText(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_injectSwipe:
        {
          int _arg0;
          _arg0 = data.readInt();
          int _arg1;
          _arg1 = data.readInt();
          int _arg2;
          _arg2 = data.readInt();
          int _arg3;
          _arg3 = data.readInt();
          int _arg4;
          _arg4 = data.readInt();
          boolean _result = this.injectSwipe(_arg0, _arg1, _arg2, _arg3, _arg4);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_injectKeyEvent:
        {
          int _arg0;
          _arg0 = data.readInt();
          boolean _result = this.injectKeyEvent(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getSmsMessages:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          int _arg1;
          _arg1 = data.readInt();
          java.util.List<android.os.Bundle> _result = this.getSmsMessages(_arg0, _arg1);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_sendSms:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          boolean _result = this.sendSms(_arg0, _arg1);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getContacts:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.util.List<android.os.Bundle> _result = this.getContacts(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getCallLog:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.util.List<android.os.Bundle> _result = this.getCallLog(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getPhoneInfo:
        {
          android.os.Bundle _result = this.getPhoneInfo();
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getCalendarEvents:
        {
          int _arg0;
          _arg0 = data.readInt();
          java.util.List<android.os.Bundle> _result = this.getCalendarEvents(_arg0);
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getAccounts:
        {
          java.util.List<android.os.Bundle> _result = this.getAccounts();
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getLastKnownLocation:
        {
          android.os.Bundle _result = this.getLastKnownLocation();
          reply.writeNoException();
          _Parcel.writeTypedObject(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_setAppOpsMode:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.lang.String _arg2;
          _arg2 = data.readString();
          boolean _result = this.setAppOpsMode(_arg0, _arg1, _arg2);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getAppOpsMode:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          java.lang.String _arg1;
          _arg1 = data.readString();
          java.lang.String _result = this.getAppOpsMode(_arg0, _arg1);
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_dismissKeyguard:
        {
          boolean _result = this.dismissKeyguard();
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getSavedWifiNetworks:
        {
          java.util.List<android.os.Bundle> _result = this.getSavedWifiNetworks();
          reply.writeNoException();
          _Parcel.writeTypedList(reply, _result, android.os.Parcelable.PARCELABLE_WRITE_RETURN_VALUE);
          break;
        }
        case TRANSACTION_getClipboard:
        {
          java.lang.String _result = this.getClipboard();
          reply.writeNoException();
          reply.writeString(_result);
          break;
        }
        case TRANSACTION_setClipboard:
        {
          java.lang.String _arg0;
          _arg0 = data.readString();
          boolean _result = this.setClipboard(_arg0);
          reply.writeNoException();
          reply.writeInt(((_result)?(1):(0)));
          break;
        }
        case TRANSACTION_getNotifications:
        {
          java.lang.String _result = this.getNotifications();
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
    private static class Proxy implements af.shizuku.server.IPrivilegedDataSource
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

      @Override public android.os.ParcelFileDescriptor screenshotAsPfd() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.ParcelFileDescriptor _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_screenshotAsPfd, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.ParcelFileDescriptor.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean injectTap(int x, int y) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(x);
          _data.writeInt(y);
          boolean _status = mRemote.transact(Stub.TRANSACTION_injectTap, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean injectText(java.lang.String text) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(text);
          boolean _status = mRemote.transact(Stub.TRANSACTION_injectText, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean injectSwipe(int startX, int startY, int endX, int endY, int durationMs) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(startX);
          _data.writeInt(startY);
          _data.writeInt(endX);
          _data.writeInt(endY);
          _data.writeInt(durationMs);
          boolean _status = mRemote.transact(Stub.TRANSACTION_injectSwipe, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean injectKeyEvent(int keyCode) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(keyCode);
          boolean _status = mRemote.transact(Stub.TRANSACTION_injectKeyEvent, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> getSmsMessages(java.lang.String folder, int maxCount) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(folder);
          _data.writeInt(maxCount);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getSmsMessages, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean sendSms(java.lang.String recipient, java.lang.String body) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(recipient);
          _data.writeString(body);
          boolean _status = mRemote.transact(Stub.TRANSACTION_sendSms, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> getContacts(int maxCount) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(maxCount);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getContacts, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> getCallLog(int maxCount) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(maxCount);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getCallLog, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle getPhoneInfo() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getPhoneInfo, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> getCalendarEvents(int maxCount) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeInt(maxCount);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getCalendarEvents, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> getAccounts() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getAccounts, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public android.os.Bundle getLastKnownLocation() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        android.os.Bundle _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getLastKnownLocation, _data, _reply, 0);
          _reply.readException();
          _result = _Parcel.readTypedObject(_reply, android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setAppOpsMode(java.lang.String packageName, java.lang.String op, java.lang.String mode) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(op);
          _data.writeString(mode);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setAppOpsMode, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getAppOpsMode(java.lang.String packageName, java.lang.String op) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(packageName);
          _data.writeString(op);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getAppOpsMode, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean dismissKeyguard() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_dismissKeyguard, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.util.List<android.os.Bundle> getSavedWifiNetworks() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.util.List<android.os.Bundle> _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getSavedWifiNetworks, _data, _reply, 0);
          _reply.readException();
          _result = _reply.createTypedArrayList(android.os.Bundle.CREATOR);
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getClipboard() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getClipboard, _data, _reply, 0);
          _reply.readException();
          _result = _reply.readString();
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public boolean setClipboard(java.lang.String text) throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        boolean _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          _data.writeString(text);
          boolean _status = mRemote.transact(Stub.TRANSACTION_setClipboard, _data, _reply, 0);
          _reply.readException();
          _result = (0!=_reply.readInt());
        }
        finally {
          _reply.recycle();
          _data.recycle();
        }
        return _result;
      }

      @Override public java.lang.String getNotifications() throws android.os.RemoteException
      {
        android.os.Parcel _data = android.os.Parcel.obtain();
        android.os.Parcel _reply = android.os.Parcel.obtain();
        java.lang.String _result;
        try {
          _data.writeInterfaceToken(DESCRIPTOR);
          boolean _status = mRemote.transact(Stub.TRANSACTION_getNotifications, _data, _reply, 0);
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
    static final int TRANSACTION_screenshotAsPfd = (android.os.IBinder.FIRST_CALL_TRANSACTION + 0);
    static final int TRANSACTION_injectTap = (android.os.IBinder.FIRST_CALL_TRANSACTION + 1);
    static final int TRANSACTION_injectText = (android.os.IBinder.FIRST_CALL_TRANSACTION + 2);
    static final int TRANSACTION_injectSwipe = (android.os.IBinder.FIRST_CALL_TRANSACTION + 3);
    static final int TRANSACTION_injectKeyEvent = (android.os.IBinder.FIRST_CALL_TRANSACTION + 4);
    static final int TRANSACTION_getSmsMessages = (android.os.IBinder.FIRST_CALL_TRANSACTION + 5);
    static final int TRANSACTION_sendSms = (android.os.IBinder.FIRST_CALL_TRANSACTION + 6);
    static final int TRANSACTION_getContacts = (android.os.IBinder.FIRST_CALL_TRANSACTION + 7);
    static final int TRANSACTION_getCallLog = (android.os.IBinder.FIRST_CALL_TRANSACTION + 8);
    static final int TRANSACTION_getPhoneInfo = (android.os.IBinder.FIRST_CALL_TRANSACTION + 9);
    static final int TRANSACTION_getCalendarEvents = (android.os.IBinder.FIRST_CALL_TRANSACTION + 10);
    static final int TRANSACTION_getAccounts = (android.os.IBinder.FIRST_CALL_TRANSACTION + 11);
    static final int TRANSACTION_getLastKnownLocation = (android.os.IBinder.FIRST_CALL_TRANSACTION + 12);
    static final int TRANSACTION_setAppOpsMode = (android.os.IBinder.FIRST_CALL_TRANSACTION + 13);
    static final int TRANSACTION_getAppOpsMode = (android.os.IBinder.FIRST_CALL_TRANSACTION + 14);
    static final int TRANSACTION_dismissKeyguard = (android.os.IBinder.FIRST_CALL_TRANSACTION + 15);
    static final int TRANSACTION_getSavedWifiNetworks = (android.os.IBinder.FIRST_CALL_TRANSACTION + 16);
    static final int TRANSACTION_getClipboard = (android.os.IBinder.FIRST_CALL_TRANSACTION + 17);
    static final int TRANSACTION_setClipboard = (android.os.IBinder.FIRST_CALL_TRANSACTION + 18);
    static final int TRANSACTION_getNotifications = (android.os.IBinder.FIRST_CALL_TRANSACTION + 19);
  }

  public static final java.lang.String DESCRIPTOR = "af.shizuku.server.IPrivilegedDataSource";

  public android.os.ParcelFileDescriptor screenshotAsPfd() throws android.os.RemoteException;

  public boolean injectTap(int x, int y) throws android.os.RemoteException;

  public boolean injectText(java.lang.String text) throws android.os.RemoteException;

  public boolean injectSwipe(int startX, int startY, int endX, int endY, int durationMs) throws android.os.RemoteException;

  public boolean injectKeyEvent(int keyCode) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getSmsMessages(java.lang.String folder, int maxCount) throws android.os.RemoteException;

  public boolean sendSms(java.lang.String recipient, java.lang.String body) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getContacts(int maxCount) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getCallLog(int maxCount) throws android.os.RemoteException;

  public android.os.Bundle getPhoneInfo() throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getCalendarEvents(int maxCount) throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getAccounts() throws android.os.RemoteException;

  public android.os.Bundle getLastKnownLocation() throws android.os.RemoteException;

  public boolean setAppOpsMode(java.lang.String packageName, java.lang.String op, java.lang.String mode) throws android.os.RemoteException;

  public java.lang.String getAppOpsMode(java.lang.String packageName, java.lang.String op) throws android.os.RemoteException;

  public boolean dismissKeyguard() throws android.os.RemoteException;

  public java.util.List<android.os.Bundle> getSavedWifiNetworks() throws android.os.RemoteException;

  public java.lang.String getClipboard() throws android.os.RemoteException;

  public boolean setClipboard(java.lang.String text) throws android.os.RemoteException;

  public java.lang.String getNotifications() throws android.os.RemoteException;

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
