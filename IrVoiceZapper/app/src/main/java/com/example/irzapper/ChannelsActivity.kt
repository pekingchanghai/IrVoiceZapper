package com.example.irzapper

import android.app.Activity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast
import com.example.irzapper.data.ChannelMatcher
import com.example.irzapper.data.ChannelRepository

class ChannelsActivity : Activity() {

    private lateinit var repo: ChannelRepository
    private lateinit var listView: ListView
    private lateinit var searchInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        repo = ChannelRepository(this)
        listView = findViewById(R.id.channelList)
        searchInput = findViewById(R.id.searchInput)

        val show = { rows: List<String> ->
            listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        }
        val all = repo.channels.map { "${it.no}. ${it.name}" }
        show(all)

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim() ?: ""
                if (q.isEmpty()) return show(all)
                val qn = q.toIntOrNull()
                val rows = if (qn != null) {
                    repo.channels.filter { it.no == qn }.map { "${it.no}. ${it.name}" }
                } else {
                    ChannelMatcher.match(q, repo.channels, emptyMap(), 20).map { "${it.no}. ${it.name}" }
                }
                show(rows)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        listView.setOnItemClickListener { _, _, pos, _ ->
            val row = (listView.adapter?.getItem(pos) as? String) ?: return@setOnItemClickListener
            val no = row.substringBefore('.').trim().toIntOrNull() ?: return@setOnItemClickListener
            setResult(RESULT_OK, android.content.Intent().putExtra("channel_no", no))
            Toast.makeText(this, "已选择频道 $no，返回主页自动发送", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
