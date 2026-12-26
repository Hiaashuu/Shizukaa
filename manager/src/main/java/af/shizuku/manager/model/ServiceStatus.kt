package af.shizuku.manager.model

data class ServiceStatus(
    val uid: Int = -1,
    val apiVersion: Int = -1,
    val patchVersion: Int = -1,
    val seContext: String? = null,
    val permission: Boolean = false,

    val running: Boolean = false,
    val startMethod: String? = null,
) {
    val isRunning: Boolean
        get() = running
}
