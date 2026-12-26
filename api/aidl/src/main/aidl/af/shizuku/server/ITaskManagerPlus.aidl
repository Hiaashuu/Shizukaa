package af.shizuku.server;

import android.os.Bundle;

interface ITaskManagerPlus {

    Bundle getRecentTasks(int maxNum, int flags);

    Bundle getTaskThumbnail(int taskId);

    boolean startTaskFromRecents(int taskId, in Bundle options);

    boolean removeTask(int taskId);
}
