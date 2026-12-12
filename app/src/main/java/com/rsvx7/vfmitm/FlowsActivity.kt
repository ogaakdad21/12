package com.rsvx7.vfmitm

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class FlowsActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var adapter: A
    private val tick = object : Runnable {
        override fun run() { adapter.notifyDataSetChanged(); handler.postDelayed(this, 1000) }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContentView(R.layout.activity_flows)
        val rv = findViewById<RecyclerView>(R.id.list)
        rv.layoutManager = LinearLayoutManager(this)
        adapter = A()
        rv.adapter = adapter
        findViewById<Button>(R.id.clear).setOnClickListener { FlowStore.clear() }
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    inner class A : RecyclerView.Adapter<A.V>() {
        inner class V(v: android.view.View) : RecyclerView.ViewHolder(v) {
            val l1: TextView = v.findViewById(R.id.line1)
            val l2: TextView = v.findViewById(R.id.line2)
        }

        override fun onCreateViewHolder(p: ViewGroup, t: Int): V =
            V(LayoutInflater.from(p.context).inflate(R.layout.item_flow, p, false))

        override fun getItemCount() = FlowStore.flows.size

        override fun onBindViewHolder(h: V, pos: Int) {
            val f = FlowStore.flows[pos]
            h.l1.text = "${f.method} ${f.status} ${f.host}"
            h.l2.text = f.url.take(140)
            h.itemView.setOnClickListener { show(f) }
        }
    }

    private fun show(f: Flow) {
        val text = buildString {
            appendLine("${f.method} ${f.url}")
            appendLine("الحالة: ${f.status}")
            appendLine()
            appendLine("--- هيدرز الطلب ---")
            appendLine(f.reqHeaders)
            if (f.reqBody.isNotEmpty()) { appendLine("--- Body ---"); appendLine(f.reqBody) }
            appendLine("--- هيدرز الرد ---")
            appendLine(f.respHeaders)
            if (f.respBody.isNotEmpty()) { appendLine("--- رد ---"); appendLine(f.respBody) }
            f.error?.let { appendLine("خطأ: $it") }
        }
        AlertDialog.Builder(this)
            .setTitle("${f.method} ${f.host}")
            .setMessage(text)
            .setPositiveButton("إغلاق", null)
            .setNeutralButton("إعادة إرسال") { _, _ -> resend(f) }
            .show()
    }

    private fun resend(f: Flow) {
        Thread {
            try {
                val c = java.net.URL(f.url).openConnection() as javax.net.ssl.HttpsURLConnection
                c.requestMethod = f.method
                for (line in f.reqHeaders.split("\r\n").drop(1)) {
                    val i = line.indexOf(':')
                    if (i > 0) {
                        val k = line.substring(0, i).trim()
                        if (!k.equals("host", true) && !k.equals("content-length", true))
                            c.setRequestProperty(k, line.substring(i + 1).trim())
                    }
                }
                if (f.reqBody.isNotEmpty()) {
                    c.doOutput = true
                    c.outputStream.write(f.reqBody.toByteArray())
                }
                val code = c.responseCode
                runOnUiThread { android.widget.Toast.makeText(this, "الرد: $code", android.widget.Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread { android.widget.Toast.makeText(this, e.toString(), android.widget.Toast.LENGTH_LONG).show() }
            }
        }.start()
    }
}