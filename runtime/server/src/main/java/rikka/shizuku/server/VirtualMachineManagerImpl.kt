package rikka.shizuku.server

import android.os.Bundle
import android.os.ServiceManager
import android.util.Log
import af.shizuku.server.IVirtualMachineManager
import java.util.concurrent.ConcurrentHashMap

class VirtualMachineManagerImpl(private val allowed: java.util.function.BooleanSupplier) : IVirtualMachineManager.Stub() {

    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        rikka.shizuku.server.util.RiskyBinderGate.enforce(code, allowed, "VirtualMachineManager")
        return super.onTransact(code, data, reply, flags)
    }
    companion object {
        private const val TAG = "VirtualMachineManagerImpl"
        private const val VIRTUAL_MACHINE_SERVICE_NAME = "virtualmachine"

        private const val VM_STATUS_STOPPED = 0
        private const val VM_STATUS_RUNNING = 1
        private const val VM_STATUS_DELETED = 2
    }

    private val vmCache = ConcurrentHashMap<String, Any>()

    override fun create(name: String?, config: Bundle?): Boolean {
        if (name == null) {
            Log.w(TAG, "create called with null name")
            return false
        }

        Log.d(TAG, "Creating VM: $name with config: $config")

        return try {
            val vmm = getVirtualMachineManager()
            if (vmm == null) {
                Log.e(TAG, "VirtualMachineManager not available (AVF not supported on this device)")
                return false
            }

            if (exists(name)) {
                Log.w(TAG, "VM '$name' already exists")
                return false
            }

            val vmConfig = buildVmConfig(config)
            if (vmConfig == null) {
                Log.e(TAG, "Failed to build VM configuration")
                return false
            }

            val createMethod = vmm.javaClass.getMethod("create", String::class.java, vmConfig.javaClass)
            val vmInstance = createMethod.invoke(vmm, name, vmConfig)

            if (vmInstance != null) {
                vmCache[name] = vmInstance
                Log.d(TAG, "Successfully created VM: $name")
                return true
            }

            Log.e(TAG, "VM creation returned null")
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create VM: $name", e)
            false
        }
    }

    override fun start(name: String?): Boolean {
        if (name == null) {
            Log.w(TAG, "start called with null name")
            return false
        }

        Log.d(TAG, "Starting VM: $name")

        return try {
            val vmInstance = getOrCreateVmInstance(name)
            if (vmInstance == null) {
                Log.e(TAG, "VM '$name' not found")
                return false
            }

            val runMethod = vmInstance.javaClass.getMethod("run")
            runMethod.invoke(vmInstance)

            Log.d(TAG, "Successfully started VM: $name")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start VM: $name", e)
            false
        }
    }

    override fun stop(name: String?): Boolean {
        if (name == null) {
            Log.w(TAG, "stop called with null name")
            return false
        }

        Log.d(TAG, "Stopping VM: $name")

        return try {
            val vmInstance = getVmInstance(name)
            if (vmInstance == null) {
                Log.w(TAG, "VM '$name' not found or already deleted")
                return false
            }

            val stopMethod = vmInstance.javaClass.getMethod("stop")
            stopMethod.invoke(vmInstance)

            Log.d(TAG, "Successfully stopped VM: $name")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop VM: $name", e)
            false
        }
    }

    override fun delete(name: String?): Boolean {
        if (name == null) {
            Log.w(TAG, "delete called with null name")
            return false
        }

        Log.d(TAG, "Deleting VM: $name")

        return try {
            val vmm = getVirtualMachineManager()
            if (vmm == null) {
                Log.e(TAG, "VirtualMachineManager not available")
                return false
            }

            val deleteMethod = vmm.javaClass.getMethod("delete", String::class.java)
            deleteMethod.invoke(vmm, name)

            vmCache.remove(name)

            Log.d(TAG, "Successfully deleted VM: $name")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete VM: $name", e)
            false
        }
    }

    override fun getStatus(name: String?): String {
        if (name == null) {
            Log.w(TAG, "getStatus called with null name")
            return "Unknown"
        }

        return try {
            val vmInstance = getVmInstance(name)
            if (vmInstance == null) {

                val vmm = getVirtualMachineManager()
                if (vmm != null) {
                    try {
                        val getMethod = vmm.javaClass.getMethod("get", String::class.java)
                        val vm = getMethod.invoke(vmm, name)
                        if (vm != null) {
                            val getStatusMethod = vm.javaClass.getMethod("getStatus")
                            val status = getStatusMethod.invoke(vm) as Int
                            return statusToString(status)
                        }
                    } catch (e: Exception) {
                        Log.d(TAG, "VM not found in VMM", e)
                    }
                }
                return "Unknown"
            }

            val getStatusMethod = vmInstance.javaClass.getMethod("getStatus")
            val status = getStatusMethod.invoke(vmInstance) as Int
            statusToString(status)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get status for VM: $name", e)
            "Unknown"
        }
    }

    override fun list(): List<String> {
        return try {
            val vmm = getVirtualMachineManager()
            if (vmm == null) {
                Log.d(TAG, "VirtualMachineManager not available")
                return emptyList()
            }

            val cachedList = vmCache.keys.toList()

            if (cachedList.isNotEmpty()) {
                Log.d(TAG, "Found ${cachedList.size} cached VMs: ${cachedList.joinToString()}")
            }

            cachedList
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list VMs", e)
            emptyList()
        }
    }

    private fun getVirtualMachineManager(): Any? {
        return try {

            if (android.os.Build.VERSION.SDK_INT < 34) {
                Log.d(TAG, "AVF requires Android 14+ (current: ${android.os.Build.VERSION.SDK_INT})")
                return null
            }

            val binder = ServiceManager.getService(VIRTUAL_MACHINE_SERVICE_NAME)
            if (binder != null) {
                val stubClass = Class.forName("android.system.virtualmachine.VirtualMachineManager\$Stub")
                val asInterfaceMethod = stubClass.getMethod("asInterface", android.os.IBinder::class.java)
                return asInterfaceMethod.invoke(null, binder)
            }

            Log.d(TAG, "VirtualMachineManager service not found via ServiceManager")
            null
        } catch (e: Exception) {
            Log.d(TAG, "VirtualMachineManager not available", e)
            null
        }
    }

    private fun buildVmConfig(config: Bundle?): Any? {
        return try {
            Class.forName("android.system.virtualmachine.VirtualMachineConfig")
            Class.forName("android.system.virtualmachine.VirtualMachineConfig\$Builder")

            val protectedVm = config?.getBoolean("protected_vm", false) ?: false
            val memoryBytes = config?.getLong("memory_bytes", 512 * 1024 * 1024) ?: (512 * 1024 * 1024)
            val cpuCount = config?.getInt("cpu_count", 2) ?: 2
            val storageBytes = config?.getLong("storage_bytes", 100 * 1024 * 1024) ?: (100 * 1024 * 1024)
            config?.getBoolean("debuggable", false) ?: false

            Log.d(TAG, "Building VM config: protected=$protectedVm, memory=$memoryBytes, cpus=$cpuCount, storage=$storageBytes")

            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to build VM config", e)
            null
        }
    }

    private fun getVmInstance(name: String): Any? {
        return vmCache[name]
    }

    private fun getOrCreateVmInstance(name: String): Any? {

        vmCache[name]?.let { return it }

        return try {
            val vmm = getVirtualMachineManager() ?: return null

            val getMethod = vmm.javaClass.getMethod("get", String::class.java)
            val vmInstance = getMethod.invoke(vmm, name)

            if (vmInstance != null) {
                vmCache[name] = vmInstance
            }

            vmInstance
        } catch (e: Exception) {
            Log.d(TAG, "Failed to get VM instance: $name", e)
            null
        }
    }

    private fun exists(name: String): Boolean {
        return vmCache.containsKey(name) || getStatus(name) != "Unknown"
    }

    private fun statusToString(status: Int): String {
        return when (status) {
            VM_STATUS_RUNNING -> "Running"
            VM_STATUS_STOPPED -> "Stopped"
            VM_STATUS_DELETED -> "Deleted"
            else -> "Unknown ($status)"
        }
    }
}
