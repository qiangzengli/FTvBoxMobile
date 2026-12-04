package com.github.tvbox.osc.ui.activity

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.ui.compose.LocalFileEntry
import com.github.tvbox.osc.ui.compose.LocalFileScreen as ComposeLocalFileScreen
import com.github.tvbox.osc.util.ScreenUtils
import com.hjq.permissions.OnPermissionCallback
import com.hjq.permissions.Permission
import com.hjq.permissions.XXPermissions
import java.io.File
import java.util.Locale

class LocalFileScreen : ScreenController() {

    companion object {
        const val EXTRA_LIVE = "live"
        const val EXTRA_VIDEO = "video"
    }

    private var currentDir: File? = null
    private var rootDir: File? = null
    private var selectingVideo = false

    private var titleText by mutableStateOf("选择点播配置文件")
    private var pathText by mutableStateOf("")
    private var fileEntries by mutableStateOf<List<LocalFileEntry>>(emptyList())

    override fun getLayoutResID(): Int = 0

    override fun composeContent(): (@Composable () -> Unit) = {
        ComposeLocalFileScreen(
            title = titleText,
            path = pathText,
            entries = fileEntries,
            isTv = ScreenUtils.isTv(this),
            onItemClick = ::open
        )
    }

    override fun init() {
        initRoot()
        selectingVideo = intent.getBooleanExtra(EXTRA_VIDEO, false)
        titleText = when {
            selectingVideo -> "选择本地视频"
            intent.getBooleanExtra(EXTRA_LIVE, false) -> "选择直播配置文件"
            else -> "选择点播配置文件"
        }
        loadDir(rootDir)
    }

    private fun initRoot() {
        val storage = Environment.getExternalStorageDirectory()
        val tvBox = File(storage, "TVBox")
        if (!tvBox.exists()) tvBox.mkdirs()
        rootDir = if (tvBox.exists() && tvBox.isDirectory) tvBox else storage
    }

    private fun loadDir(dir: File?) {
        if (dir == null || !dir.exists() || !dir.isDirectory) {
            Toast.makeText(this, "无法打开目录", Toast.LENGTH_SHORT).show()
            return
        }
        currentDir = dir
        pathText = dir.absolutePath
        val files = ArrayList<File>()
        val parent = if (!isStorageRoot(dir)) dir.parentFile else null
        if (parent != null) {
            files.add(parent)
        }
        val children = dir.listFiles()
        if (children == null && (selectingVideo || ScreenUtils.isTv(this)) &&
            !XXPermissions.isGranted(this, Permission.Group.STORAGE)
        ) {
            XXPermissions.with(this)
                .permission(Permission.Group.STORAGE)
                .request(object : OnPermissionCallback {
                    override fun onGranted(permissions: List<String>, all: Boolean) {
                        if (all && !isFinishing && !isDestroyed) loadDir(dir)
                    }

                    override fun onDenied(permissions: List<String>, never: Boolean) {}
                })
        }
        children?.filterTo(files) { file ->
            !selectingVideo || file.isDirectory ||
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase(Locale.ROOT))
                    ?.startsWith("video/") == true
        }
        files.sortWith { left, right ->
            if (left == parent) return@sortWith -1
            if (right == parent) return@sortWith 1
            if (left.isDirectory != right.isDirectory) return@sortWith if (left.isDirectory) -1 else 1
            left.name.compareTo(right.name, ignoreCase = true)
        }
        fileEntries = files.map { file ->
            val isParent = parent != null && file == parent
            LocalFileEntry(
                file = file,
                displayName = if (isParent) ".." else file.name,
                isDirectory = isParent || file.isDirectory,
                isParent = isParent
            )
        }
    }

    private fun open(item: File) {
        if (item.isDirectory) {
            loadDir(item)
            return
        }
        val data = Intent()
        data.data = Uri.fromFile(item)
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    override fun onBackPressed() {
        val curr = currentDir
        if (curr != null && !isStorageRoot(curr) && curr.parentFile != null) {
            loadDir(curr.parentFile)
        } else {
            setResult(Activity.RESULT_CANCELED, null)
            super.onBackPressed()
        }
    }

    private fun isStorageRoot(dir: File): Boolean {
        return try {
            Environment.getExternalStorageDirectory().canonicalPath == dir.canonicalPath
        } catch (_: Throwable) {
            Environment.getExternalStorageDirectory().absolutePath == dir.absolutePath
        }
    }
}
