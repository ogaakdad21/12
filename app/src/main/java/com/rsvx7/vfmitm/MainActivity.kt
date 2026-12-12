package com.rsvx7.vfmitm

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var log: TextView

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContentView(R.layout.activity_main)
        log = findViewById(R.id.log)
        val pkg = findViewById<EditText>(R.id.pkg)
        val prefs = getSharedPreferences("vf", 0)
        pkg.setText(prefs.getString("pkg", "com.emeint.android.myservices"))

        findViewById<Button>(R.id.install).setOnClickListener {
            Thread {
                CaStore.init(File(filesDir, "ca"))
                val out = RootUtil.exec("id")
                if (!out.contains("uid=0")) {
                    runOnUiThread { append("الروت مش شغال: $out") }
                    return@Thread
                }
                val hash = CaStore.subjectHashOld(
                    java.security.cert.CertificateFactory.getInstance("X.509")
                        .generateCertificate(CaStore.caPem().byteInputStream()) as java.security.cert.X509Certificate
                )
                val tmp = File(cacheDir, "$hash.0")
                tmp.writeText(CaStore.caPem())
                val r = RootUtil.exec(
                    "mount -o rw,remount /system; " +
                    "cp ${tmp.absolutePath} /system/etc/security/cacerts/$hash.0; " +
                    "chmod 644 /system/etc/security/cacerts/$hash.0; " +
                    "ls -l /system/etc/security/cacerts/$hash.0"
                )
                runOnUiThread {
                    append(r)
                    Toast.makeText(this, "أعد تشغيل الجهاز الآن", Toast.LENGTH_LONG).show()
                }
            }.start()
        }

        findViewById<Button>(R.id.export).setOnClickListener {
            Thread {
                CaStore.init(File(filesDir, "ca"))
                val dir = File(Environment.getExternalStorageDirectory(), "Download")
                dir.mkdirs()
                val f = File(dir, "vfmitm-ca.crt")
                f.writeText(CaStore.caPem())
                runOnUiThread { append("اتصدّرت: ${f.absolutePath}\nثبّتها يدويًا من Settings") }
            }.start()
        }

        findViewById<Button>(R.id.start).setOnClickListener {
            prefs.edit().putString("pkg", pkg.text.toString()).apply()
            startForegroundService(Intent(this, ProxyService::class.java))
            append("الاعتراض شغال على 8080")
            findViewById<TextView>(R.id.status).text = "الحالة: يعمل"
        }

        findViewById<Button>(R.id.stop).setOnClickListener {
            stopService(Intent(this, ProxyService::class.java))
            append("اتوقف")
            findViewById<TextView>(R.id.status).text = "الحالة: متوقف"
        }

        findViewById<Button>(R.id.open).setOnClickListener {
            val p = pkg.text.toString()
            val i = packageManager.getLaunchIntentForPackage(p)
            if (i == null) Toast.makeText(this, "التطبيق مش مثبت", Toast.LENGTH_LONG).show()
            else startActivity(i)
        }

        findViewById<Button>(R.id.flows).setOnClickListener {
            startActivity(Intent(this, FlowsActivity::class.java))
        }
    }

    private fun append(t: String) {
        log.append(t + "\n")
    }
}