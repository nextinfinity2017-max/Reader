package com.roudaki.reader

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.documentfile.provider.DocumentFile

class MainActivity : Activity() {
    private val pick = 41
    private var root: DocumentFile? = null
    private lateinit var list: LinearLayout
    private var folders = false
    private val supported = setOf("pdf", "txt", "md", "markdown", "html", "htm", "rtf", "csv", "m", "epub", "docx", "xlsx")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = loadRoot()
        render()
        if (root == null) chooseFolder()
    }

    private fun loadRoot(): DocumentFile? {
        val s = getSharedPreferences("reader", 0).getString("root", null) ?: return null
        return DocumentFile.fromTreeUri(this, Uri.parse(s))
    }

    private fun chooseFolder() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        )
        startActivityForResult(i, pick)
    }

    @Deprecated("Deprecated")
    override fun onActivityResult(r: Int, c: Int, d: Intent?) {
        super.onActivityResult(r, c, d)
        if (r == pick && c == RESULT_OK) {
            val u = d?.data ?: return
            val f = d.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(u, f)
            getSharedPreferences("reader", 0).edit().putString("root", u.toString()).apply()
            root = DocumentFile.fromTreeUri(this, u)
            render()
        }
    }

    private fun render() {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(12, 8, 12, 8)
            setBackgroundColor(android.graphics.Color.WHITE)
        }
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(tab("همه فایل‌ها", !folders) { folders = false; render() }, LinearLayout.LayoutParams(0, 48, 1f))
        tabs.addView(tab("پوشه‌ها", folders) { folders = true; render() }, LinearLayout.LayoutParams(0, 48, 1f))
        outer.addView(tabs)

        val folderLine = TextView(this).apply {
            text = root?.name ?: "پوشه‌ای انتخاب نشده"
            textSize = 13f
            setTextColor(android.graphics.Color.BLACK)
            setPadding(8, 12, 8, 12)
        }
        outer.addView(folderLine)

        val scroll = ScrollView(this)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.WHITE)
        }
        scroll.addView(list)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)

        val r = root ?: return
        if (folders) showFolders(r) else showFiles(r)
    }

    private fun tab(label: String, selected: Boolean, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(if (selected) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
            setBackgroundColor(if (selected) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            setOnClickListener { action() }
        }

    private fun showFolders(d: DocumentFile) {
        d.listFiles().filter { it.isDirectory }.sortedBy { it.name?.lowercase() }.forEach { f ->
            row(f.name ?: "پوشه") { openFolder(f) }
        }
        if (list.childCount == 0) row("پوشه‌ای وجود ندارد") {}
    }

    private fun openFolder(d: DocumentFile) {
        list.removeAllViews()
        row("بازگشت") { render() }
        d.listFiles().sortedBy { it.name?.lowercase() }.forEach { f ->
            if (f.isDirectory) row(f.name ?: "پوشه") { openFolder(f) }
            else if (f.isFile && ext(f.name) in supported) row(f.name ?: "فایل") { open(f) }
        }
    }

    private fun showFiles(d: DocumentFile) {
        val out = mutableListOf<DocumentFile>()
        fun walk(x: DocumentFile, n: Int) {
            if (n > 10) return
            x.listFiles().forEach { f ->
                if (f.isDirectory) walk(f, n + 1)
                else if (ext(f.name) in supported) out.add(f)
            }
        }
        try { walk(d, 0) } catch (_: Exception) { }
        out.sortedBy { it.name?.lowercase() }.forEach { f -> row(f.name ?: "فایل") { open(f) } }
        if (out.isEmpty()) row("فایل خواندنی پیدا نشد") {}
    }

    private fun ext(s: String?) = s?.substringAfterLast('.', "")?.lowercase() ?: ""

    private fun row(s: String, act: () -> Unit) {
        val v = TextView(this).apply {
            text = s
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(android.graphics.Color.BLACK)
            setBackgroundColor(android.graphics.Color.WHITE)
            setPadding(10, 14, 10, 14)
            setOnClickListener { act() }
        }
        list.addView(v, LinearLayout.LayoutParams(-1, -2))
        val divider = android.view.View(this).apply { setBackgroundColor(0xffdddddd.toInt()) }
        list.addView(divider, LinearLayout.LayoutParams(-1, 1))
    }

    private fun open(f: DocumentFile) {
        startActivity(Intent(this, ReaderActivity::class.java).setData(f.uri).putExtra("name", f.name))
    }
}