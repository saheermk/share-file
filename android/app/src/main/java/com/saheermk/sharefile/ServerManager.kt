package com.saheermk.sharefile

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import androidx.compose.runtime.*
import java.util.concurrent.CopyOnWriteArrayList

data class ClientInfo(
    val ip: String,
    val deviceName: String,
    var lastActive: Long = System.currentTimeMillis(),
    val userAgent: String,
    var isBlocked: Boolean = false,
    var customAllowModifications: Boolean? = null,
    var customAllowPreviews: Boolean? = null,
    var batteryLevel: Int? = null,
    var isCharging: Boolean? = null,
    var reportedModel: String? = null,
    var platform: String? = null
) {
    val isOnline: Boolean get() = (System.currentTimeMillis() - lastActive) < 15000 // 15 seconds threshold
}

data class TransferHistoryItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: String, // "SENT" or "RECEIVED"
    val fileName: String,
    val filePath: String,
    val fileSize: Long,
    val clientIp: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Singleton to manage the FileServer instance across MainActivity and KeepAliveService.
 */
object ServerManager {
    var fileServer: FileServer? = null
    val logs = mutableStateListOf<String>()
    val connectedClients = mutableStateMapOf<String, ClientInfo>() // IP to ClientInfo
    val transferHistory = mutableStateListOf<TransferHistoryItem>()
    private var appContext: Context? = null
    var isRunning by mutableStateOf(false)
    var serverUrl by mutableStateOf("")
    var maxConnections by mutableIntStateOf(0)
    var strictMode by mutableStateOf(false)
    val allowedIps = mutableStateListOf<String>()
    val blockedIps = mutableStateMapOf<String, Boolean>() // IP -> true
    val archivedDeviceNames = mutableStateMapOf<String, String>() // IP -> DeviceName (last known)
    val customClientSettings = mutableStateMapOf<String, Pair<Boolean?, Boolean?>>() // IP -> (ModAllowed?, PrevAllowed?)
    var listener: FileServer.OnServerListener? = null

    var isFileOnlyShareMode by mutableStateOf(false)
    val selectedSharedFiles = mutableStateListOf<File>()

    fun setSharedFiles(files: List<File>) {
        selectedSharedFiles.clear()
        selectedSharedFiles.addAll(files)
        isFileOnlyShareMode = files.isNotEmpty()
        fileServer?.setSharedFiles(if (isFileOnlyShareMode) selectedSharedFiles.toList() else null)
    }

    fun setSharedFilesFromUris(context: Context, uris: List<Uri>) {
        val cacheDir = File(context.cacheDir, "shared_files").apply { mkdirs() }
        cacheDir.listFiles()?.forEach { it.delete() }
        val resolved = mutableListOf<File>()
        for (uri in uris) {
            val f = getFileFromUri(context, uri, cacheDir)
            if (f != null && f.exists()) {
                resolved.add(f)
            }
        }
        setSharedFiles(resolved)
    }

    fun clearSharedFiles() {
        selectedSharedFiles.clear()
        isFileOnlyShareMode = false
        fileServer?.setSharedFiles(null)
    }

    private fun getFileFromUri(context: Context, uri: Uri, targetDir: File): File? {
        return try {
            if ("file".equals(uri.scheme, ignoreCase = true)) {
                uri.path?.let { File(it) }
            } else {
                var fileName = "shared_file_${System.currentTimeMillis()}"
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        val name = cursor.getString(nameIndex)
                        if (!name.isNullOrEmpty()) fileName = name
                    }
                }
                val destFile = File(targetDir, fileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                destFile
            }
        } catch (e: Exception) {
            null
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
        
        // Load Blocked IPs
        val blockedSet = prefs.getStringSet("blocked_ips", emptySet()) ?: emptySet()
        blockedIps.clear()
        blockedSet.forEach { blockedIps[it] = true }

        // Load Allowed IPs (Strict Mode)
        strictMode = prefs.getBoolean("strict_mode", false)
        val allowedSet = prefs.getStringSet("allowed_ips", emptySet()) ?: emptySet()
        allowedIps.clear()
        allowedIps.addAll(allowedSet)

        // Load Max Connections
        maxConnections = prefs.getInt("max_connections", 0)
        
        // Load Archived Device Names
        val archivedJson = prefs.getString("archived_devices", "{}") ?: "{}"
        try {
            val obj = org.json.JSONObject(archivedJson)
            archivedDeviceNames.clear()
            obj.keys().forEach { ip ->
                archivedDeviceNames[ip] = obj.getString(ip)
            }
        } catch (e: Exception) {}

        // Load Transfer History
        loadHistory(context)
    }

    @JvmStatic
    @JvmOverloads
    fun addHistoryItem(context: Context? = null, type: String, fileName: String, filePath: String, fileSize: Long, clientIp: String) {
        val ctx = context ?: appContext
        val item = TransferHistoryItem(
            type = type,
            fileName = fileName,
            filePath = filePath,
            fileSize = fileSize,
            clientIp = clientIp
        )
        transferHistory.add(0, item)
        saveHistory(ctx)
    }

    @JvmStatic
    @JvmOverloads
    fun clearHistory(context: Context? = null) {
        val ctx = context ?: appContext
        transferHistory.clear()
        saveHistory(ctx)
    }

    @JvmStatic
    fun addHistoryFromJava(type: String, fileName: String, filePath: String, fileSize: Long, clientIp: String) {
        addHistoryItem(appContext, type, fileName, filePath, fileSize, clientIp)
    }

    @JvmStatic
    fun getHistoryJson(): org.json.JSONArray {
        val arr = org.json.JSONArray()
        transferHistory.forEach { item ->
            val obj = org.json.JSONObject()
            obj.put("id", item.id)
            obj.put("type", item.type)
            obj.put("fileName", item.fileName)
            obj.put("filePath", item.filePath)
            obj.put("fileSize", item.fileSize)
            obj.put("clientIp", item.clientIp)
            obj.put("timestamp", item.timestamp)
            arr.put(obj)
        }
        return arr
    }

    fun saveHistory(context: Context?) {
        val ctx = context ?: return
        try {
            val prefs = ctx.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
            val arr = org.json.JSONArray()
            transferHistory.take(500).forEach { item ->
                val obj = org.json.JSONObject()
                obj.put("id", item.id)
                obj.put("type", item.type)
                obj.put("fileName", item.fileName)
                obj.put("filePath", item.filePath)
                obj.put("fileSize", item.fileSize)
                obj.put("clientIp", item.clientIp)
                obj.put("timestamp", item.timestamp)
                arr.put(obj)
            }
            prefs.edit().putString("transfer_history", arr.toString()).apply()
        } catch (e: Exception) {}
    }

    fun loadHistory(context: Context) {
        try {
            val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
            val jsonStr = prefs.getString("transfer_history", "[]") ?: "[]"
            val arr = org.json.JSONArray(jsonStr)
            transferHistory.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                transferHistory.add(
                    TransferHistoryItem(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        type = obj.optString("type", "SENT"),
                        fileName = obj.optString("fileName", ""),
                        filePath = obj.optString("filePath", ""),
                        fileSize = obj.optLong("fileSize", 0L),
                        clientIp = obj.optString("clientIp", "0.0.0.0"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
        } catch (e: Exception) {}
    }

    private fun parseDeviceName(userAgent: String): String {
        return try {
            val browser = when {
                userAgent.contains("Edg/") -> "Edge"
                userAgent.contains("OPR/") || userAgent.contains("Opera/") -> "Opera"
                userAgent.contains("Chrome/") -> "Chrome"
                userAgent.contains("Firefox/") -> "Firefox"
                userAgent.contains("Safari/") && !userAgent.contains("Chrome") -> "Safari"
                else -> ""
            }

            val os = when {
                userAgent.contains("Android") -> {
                    val parts = userAgent.substringAfter("(").substringBefore(")").split(";")
                    // Fallback logic for Android model
                    val modelCandidate = if (parts.size >= 3) {
                        parts[2].trim()
                    } else if (parts.size >= 2) {
                        parts[1].trim().removePrefix("Android").trim()
                    } else {
                        "Android"
                    }
                    if (modelCandidate.isEmpty() || modelCandidate == "K" || modelCandidate.length <= 1) "Android Device" else modelCandidate
                }
                userAgent.contains("iPhone") -> "iPhone"
                userAgent.contains("iPad") -> "iPad"
                userAgent.contains("Windows") -> {
                    if (userAgent.contains("Windows NT 10.0")) "Windows 10/11 PC"
                    else if (userAgent.contains("Windows NT 6.1")) "Windows 7 PC"
                    else "Windows PC"
                }
                userAgent.contains("Macintosh") -> "Mac"
                userAgent.contains("Linux") -> "Linux PC"
                else -> "Generic Device"
            }
            
            if (browser.isNotEmpty()) "$os ($browser)" else os
        } catch (e: Exception) { "Unknown Device" }
    }

    fun startServer(context: Context, listener: FileServer.OnServerListener? = null) {
        if (isRunning) return

        val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
        val port = prefs.getInt("port", 8080)
        val rootPath = prefs.getString("root_path", Environment.getExternalStorageDirectory().absolutePath)!!
        val enablePassword = prefs.getBoolean("enable_password", false)
        val password = prefs.getString("password", "") ?: ""
        val allowModifications = prefs.getBoolean("allow_modifications", true)
        val allowPreviews = prefs.getBoolean("allow_previews", true)
        val selectedInterface = prefs.getString("selected_interface", "0.0.0.0") ?: "0.0.0.0"
        val maxConn = prefs.getInt("max_connections", 0)
        

        val internalListener = object : FileServer.OnServerListener {
            override fun onStarted(ip: String, port: Int) {
                // We no longer permanently save the auto-shifted port here.
                // The UI will still show the active port via the GlobalListener.

                serverUrl = "http://$ip:$port"
                isRunning = true
                logs.add("Started @ $serverUrl")
                listener?.onStarted(ip, port)
                ServerManager.listener?.onStarted(ip, port)
            }

            override fun onStopped() {
                isRunning = false
                serverUrl = ""
                logs.add("Server down")
                listener?.onStopped()
                ServerManager.listener?.onStopped()
            }

            override fun onError(msg: String) {
                logs.add("ERR: $msg")
                listener?.onError(msg)
                ServerManager.listener?.onError(msg)
            }

            override fun onLog(msg: String) {
                logs.add(msg)
                listener?.onLog(msg)
                ServerManager.listener?.onLog(msg)
            }

            override fun onClientActive(ip: String, userAgent: String) {
                if (blockedIps.containsKey(ip)) return

                val existing = connectedClients[ip]
                val custom = customClientSettings[ip]
                val deviceName = if (existing == null) parseDeviceName(userAgent) else existing.deviceName
                
                // Archive the name
                archivedDeviceNames[ip] = deviceName
                
                if (existing == null) {
                    val device = parseDeviceName(userAgent)
                    connectedClients[ip] = ClientInfo(
                        ip, device, 
                        userAgent = userAgent,
                        customAllowModifications = custom?.first,
                        customAllowPreviews = custom?.second
                    )
                    logs.add("Client connected: $device ($ip)")
                } else {
                    existing.lastActive = System.currentTimeMillis()
                    // Map update to trigger recomposition
                    connectedClients[ip] = existing.copy()
                }
                ServerManager.listener?.onClientActive(ip, userAgent)
            }

            override fun onTelemetry(ip: String, batteryLevel: Int, isCharging: Boolean, model: String, platform: String) {
                connectedClients[ip]?.let {
                    connectedClients[ip] = it.copy(
                        lastActive = System.currentTimeMillis(),
                        batteryLevel = batteryLevel,
                        isCharging = isCharging,
                        reportedModel = if (model != "Unknown") model else it.reportedModel,
                        platform = if (platform != "Unknown") platform else it.platform
                    )
                }
                ServerManager.listener?.onTelemetry(ip, batteryLevel, isCharging, model, platform)
            }
        }

        logs.clear()
        connectedClients.clear()
        fileServer = FileServer(port, File(rootPath), context, internalListener).apply {
            setSecurity(enablePassword, password)
            setToggles(allowModifications, allowPreviews)
            setInterface(selectedInterface)
            setMaxConnections(maxConn)
            logs.add("Start: Strict=${strictMode}, Allowed Count=${allowedIps.size}, MaxConn=${if(maxConn==0) "Unlimited" else maxConn}")
            setStrictMode(strictMode, allowedIps.toSet())
            if (isFileOnlyShareMode) {
                setSharedFiles(selectedSharedFiles.toList())
            }
            start()
        }
    }

    fun stopServer(context: Context) {
        fileServer?.stop()
        fileServer = null
        isRunning = false
        serverUrl = ""
        
        // Reset Strict Mode Authentication on Stop
        logs.add("Resetting allowlist (Count was ${allowedIps.size})")
        allowedIps.clear()
        val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("allowed_ips").apply()
    }

    fun toggleBlock(context: Context, ip: String) {
        val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
        val blockedSet = prefs.getStringSet("blocked_ips", emptySet())?.toMutableSet() ?: mutableSetOf()

        if (blockedIps.containsKey(ip)) {
            blockedIps.remove(ip)
            blockedSet.remove(ip)
            fileServer?.setBlocked(ip, false)
        } else {
            blockedIps[ip] = true
            blockedSet.add(ip)
            connectedClients.remove(ip)
            fileServer?.setBlocked(ip, true)
        }
        
        prefs.edit().putStringSet("blocked_ips", blockedSet).apply()

        // Also save archived names
        val obj = org.json.JSONObject()
        archivedDeviceNames.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("archived_devices", obj.toString()).apply()
    }

    fun updateClientPermissions(ip: String, mod: Boolean?, prev: Boolean?) {
        customClientSettings[ip] = mod to prev
        connectedClients[ip]?.let {
            connectedClients[ip] = it.copy(customAllowModifications = mod, customAllowPreviews = prev)
        }
        fileServer?.setClientPermission(ip, "mod", mod)
        fileServer?.setClientPermission(ip, "prev", prev)
    }

    fun allowIp(context: Context, ip: String) {
        if (!allowedIps.contains(ip)) {
            allowedIps.add(ip)
            val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
            prefs.edit().putStringSet("allowed_ips", allowedIps.toSet()).apply()
            fileServer?.setStrictMode(strictMode, allowedIps.toSet())
        }
    }

    fun updateStrictMode(context: Context, enabled: Boolean) {
        strictMode = enabled
        val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("strict_mode", enabled).apply()
        fileServer?.setStrictMode(enabled, allowedIps.toSet())
    }

    fun updateMaxConnections(context: Context, count: Int) {
        maxConnections = count
        val prefs = context.getSharedPreferences("shttps_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("max_connections", count).apply()
        fileServer?.setMaxConnections(count)
    }

    /**
     * Called by UI to force-refresh online status of clients.
     */
    fun refreshConnectionStatuses() {
        val now = System.currentTimeMillis()
        val toPrune = mutableListOf<String>()
        
        connectedClients.forEach { (ip, info) ->
            // If offline for more than 5 minutes, we might want to prune
            // but for now, just toggling isOnline is enough for UI.
            // To trigger recomposition of the map entry, we re-set it.
            connectedClients[ip] = info.copy() 
        }
    }
}
