package com.github.tvbox.osc.ui.activity

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.TextView
import android.widget.Toast
import com.chad.library.adapter.base.BaseQuickAdapter
import com.github.tvbox.osc.R
import com.github.tvbox.osc.base.ScreenController
import com.github.tvbox.osc.ui.adapter.LocalFileAdapter
import com.github.tvbox.osc.util.ScreenUtils
import com.hjq.permissions.OnPermissionCallback
import com.hjq.permissions.Permission
import com.hjq.permissions.XXPermissions
import com.owen.tvrecyclerview.widget.TvRecyclerView
import com.owen.tvrecyclerview.widget.V7LinearLayoutManager
import me.jessyan.autosize.utils.AutoSizeUtils
import java.io.File
import java.util.ArrayList
import java.util.Locale

class LocalFileScreen : ScreenController() {

    companion object {
        const val EXTRA_LIVE = "live"
        const val EXTRA_VIDEO = "video"
    }

    private var fileList: TvRecyclerView? = null
    private var tvTitle: TextView? = null
    private var tvPath: TextView? = null
    private var tvEmpty: TextView? = null
    private var adapter: LocalFileAdapter? = null
    private var currentDir: File? = null
    private var rootDir: File? = null
    private var selectingVideo = false

    override fun getLayoutResID(): Int {
        return R.layout.activity_local_file
    }

    override fun init() {
        tvTitle = findViewById(R.id.tvTitle)
        tvPath = findViewById(R.id.tvPath)
        tvEmpty = findViewById(R.id.tvEmpty)
        fileList = findViewById(R.id.fileList)
        adapter = LocalFileAdapter()
        fileList?.adapter = adapter
        fileList?.layoutManager = V7LinearLayoutManager(this, 1, false)
        fileList?.setSpacingWithMargins(0, AutoSizeUtils.mm2px(this, 8f))
        adapter?.onItemClickListener = BaseQuickAdapter.OnItemClickListener { adapter, _, position ->
            val item = adapter.getItem(position) as? File
            if (item != null) open(item)
        }
        initRoot()
        selectingVideo = intent.getBooleanExtra(EXTRA_VIDEO, false)
        tvTitle?.text = when {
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
        tvPath?.text = dir.absolutePath
        val files = ArrayList<File>()
        if (!isStorageRoot(dir) && dir.parentFile != null) {
            files.add(dir.parentFile!!)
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
        adapter?.setParentDir(if (isStorageRoot(dir)) null else dir.parentFile)
        files.sortWith { left, right ->
            if (left == currentDir?.parentFile) return@sortWith -1
            if (right == currentDir?.parentFile) return@sortWith 1
            if (left.isDirectory != right.isDirectory) return@sortWith if (left.isDirectory) -1 else 1
            left.name.compareTo(right.name, ignoreCase = true)
        }
        adapter?.setNewData(files)
        tvEmpty?.visibility = if (files.isEmpty()) View.VISIBLE else View.GONE
        fileList?.postDelayed({
            fileList?.requestFocus()
        }, 100)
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
        } catch (ignored: Throwable) {
            Environment.getExternalStorageDirectory().absolutePath == dir.absolutePath
        }
    }
}
