package com.m3u.standalone

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import java.util.UUID

object PlaylistSettings {
    fun show(context: Context, store: PlaylistStore) {
        val items = store.load()
        val labels = mutableListOf("＋ Add playlist")
        labels += items.map { item -> "${if (item.enabled) "●" else "○"} ${item.name}" }
        AlertDialog.Builder(context)
            .setTitle("M3U Playlist Player")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == 0) edit(context, store, null) else edit(context, store, items[which - 1])
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun edit(context: Context, store: PlaylistStore, existing: PlaylistConfig?) {
        val padding = (16 * context.resources.displayMetrics.density).toInt()
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, 0)
        }
        val name = EditText(context).apply {
            hint = "Playlist name"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(existing?.name.orEmpty())
        }
        val url = EditText(context).apply {
            hint = "M3U / M3U8 playlist URL"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.url.orEmpty())
        }
        val epg = EditText(context).apply {
            hint = "XMLTV EPG URL (optional)"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.epgUrl.orEmpty())
        }
        val enabled = CheckBox(context).apply {
            text = "Enable this playlist"
            isChecked = existing?.enabled ?: true
        }
        listOf(name, url, epg).forEach { field ->
            layout.addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        layout.addView(enabled)

        val dialog = AlertDialog.Builder(context)
            .setTitle(if (existing == null) "Add playlist" else "Edit playlist")
            .setView(layout)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .apply {
                if (existing != null) setNeutralButton("Delete", null)
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val newName = name.text.toString().trim()
                val newUrl = url.text.toString().trim()
                val epgUrl = epg.text.toString().trim()
                if (newName.isBlank()) {
                    name.error = "Enter a playlist name"
                    return@setOnClickListener
                }
                if (!newUrl.startsWith("https://", true) && !newUrl.startsWith("http://", true)) {
                    url.error = "Enter a valid http:// or https:// URL"
                    return@setOnClickListener
                }
                if (epgUrl.isNotBlank() && !epgUrl.startsWith("https://", true) && !epgUrl.startsWith("http://", true)) {
                    epg.error = "EPG URL must start with http:// or https://"
                    return@setOnClickListener
                }
                val next = PlaylistConfig(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = newName,
                    url = newUrl,
                    epgUrl = epgUrl,
                    enabled = enabled.isChecked,
                )
                val all = store.load().toMutableList()
                val index = all.indexOfFirst { it.id == next.id }
                if (index >= 0) all[index] = next else all += next
                store.save(all)
                Toast.makeText(context, "Playlist saved. Reopen CloudStream to apply changes.", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }
            if (existing != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    AlertDialog.Builder(context)
                        .setTitle("Delete playlist?")
                        .setMessage("${existing.name} will be removed from this plugin.")
                        .setPositiveButton("Delete") { _, _ ->
                            store.save(store.load().filterNot { it.id == existing.id })
                            Toast.makeText(context, "Playlist deleted. Reopen CloudStream to apply changes.", Toast.LENGTH_LONG).show()
                            dialog.dismiss()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }
        dialog.show()
    }
}
