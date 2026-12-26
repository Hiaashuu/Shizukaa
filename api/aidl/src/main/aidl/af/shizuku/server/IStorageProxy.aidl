package af.shizuku.server;

import android.os.ParcelFileDescriptor;

interface IStorageProxy {

    ParcelFileDescriptor openFile(String path, int mode);

    boolean exists(String path);

    List<String> listFiles(String path);

    boolean delete(String path);

    Bundle getFileInfo(String path);

    boolean mkdir(String path);

    boolean copyFile(String srcPath, String destPath);

    ParcelFileDescriptor openContentUri(String contentUri);

    ParcelFileDescriptor tarDirectory(String dirPath, String packageContext);

    boolean restoreTarDirectory(String destDirPath, String packageContext, in ParcelFileDescriptor tarPfd);
}
