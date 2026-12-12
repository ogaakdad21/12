package com.rsvx7.vfmitm

import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

class MitmProxy(private val port: Int = 8080) {
    @Volatile private var running = true
    private var server: ServerSocket? = null

    fun start() {
        server = ServerSocket(port)
        Thread {
            while (running) {
                try {
                    val s = server!!.accept()
                    Thread { handle(s) }.start()
                } catch (e: Exception) { }
            }
        }.start()
    }

    fun stop() {
        running = false
        try { server?.close() } catch (e: Exception) { }
    }

    private fun handle(raw: Socket) {
        var prefix = ByteArray(0)
        try {
            raw.soTimeout = 25000
            val input = raw.getInputStream()
            prefix = readTlsRecord(input) ?: ByteArray(0)
            if (prefix.isEmpty()) { raw.close(); return }
            if (prefix[0].toInt() != 0x16) { raw.close(); return }
            val host = Sni.parse(prefix) ?: run { raw.close(); return }
            mitm(raw, prefix, host)
        } catch (e: Exception) {
            try { raw.close() } catch (_: Exception) { }
        }
    }

    private fun readTlsRecord(input: InputStream): ByteArray? {
        val hdr = ByteArray(5)
        if (!readFully(input, hdr)) return null
        val len = ((hdr[3].toInt() and 0xff) shl 8) or (hdr[4].toInt() and 0xff)
        val body = ByteArray(len)
        if (!readFully(input, body)) return null
        return hdr + body
    }

    private fun mitm(raw: Socket, prefix: ByteArray, host: String) {
        val client = CaStore.context(host)
            .socketFactory.createSocket(StreamSocket(raw, prefix), host, 443, true) as SSLSocket
        client.soTimeout = 25000
        client.startHandshake()

        val upCtx = SSLContext.getInstance("TLS")
        upCtx.init(null, null, null)
        val up = upCtx.socketFactory.createSocket(host, 443) as SSLSocket
        up.soTimeout = 25000
        up.startHandshake()

        relay(client, up, host)
    }

    private fun relay(client: SSLSocket, up: SSLSocket, host: String) {
        val id = FlowStore.nextId()
        val time = System.currentTimeMillis()
        var method = "?"
        var path = "/"
        var hdrs = ""
        var body = ""
        var status = 0
        var rhdrs = ""
        var rbody = ""
        var err: String? = null
        try {
            hdrs = readHead(client.getInputStream()) ?: ""
            val first = hdrs.lineSequence().firstOrNull() ?: ""
            val parts = first.split(" ")
            if (parts.size >= 2) { method = parts[0]; path = parts[1] }
            val cl = headerValue(hdrs, "content-length")?.toIntOrNull() ?: 0
            val nb = minOf(cl, 65536)
            val b = ByteArray(nb)
            if (nb > 0 && readFully(client.getInputStream(), b)) body = String(b, Charsets.UTF_8)

            up.getOutputStream().apply {
                write(hdrs.toByteArray()); if (nb > 0) write(b); flush()
            }

            rhdrs = readHead(up.getInputStream()) ?: ""
            status = rhdrs.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            val rcl = headerValue(rhdrs, "content-length")?.toIntOrNull() ?: 0
            val nrb = minOf(rcl, 65536)
            val rb = ByteArray(nrb)
            if (nrb > 0 && readFully(up.getInputStream(), rb)) rbody = String(rb, Charsets.UTF_8)

            client.getOutputStream().apply {
                write(rhdrs.toByteArray()); if (nrb > 0) write(rb); flush()
            }

            FlowStore.add(Flow(id, time, host, method, "https://$host$path", hdrs, body, status, rhdrs, rbody, null))
            pump(client, up)
        } catch (e: Exception) {
            err = e.toString()
            FlowStore.add(Flow(id, time, host, method, "https://$host$path", hdrs, body, status, rhdrs, rbody, err))
        } finally {
            try { client.close() } catch (_: Exception) { }
            try { up.close() } catch (_: Exception) { }
        }
    }

    private fun pump(a: SSLSocket, b: SSLSocket) {
        val t = Thread {
            try { copy(a.getInputStream(), b.getOutputStream()) } catch (_: Exception) { }
        }
        t.start()
        try { copy(b.getInputStream(), a.getOutputStream()) } catch (_: Exception) { }
        t.join(1500)
    }

    private fun copy(i: InputStream, o: java.io.OutputStream) {
        val buf = ByteArray(16384)
        while (true) {
            val n = i.read(buf)
            if (n < 0) break
            o.write(buf, 0, n); o.flush()
        }
    }

    private fun readHead(i: InputStream): String? {
        val sb = StringBuilder()
        var c = i.read()
        while (c >= 0 && sb.length < 65536) {
            sb.append(c.toChar())
            if (sb.endsWith("\r\n\r\n")) return sb.toString()
            c = i.read()
        }
        return if (sb.isEmpty()) null else sb.toString()
    }

    private fun headerValue(head: String, name: String): String? {
        for (line in head.split("\r\n")) {
            val idx = line.indexOf(':')
            if (idx > 0 && line.substring(0, idx).trim().equals(name, true))
                return line.substring(idx + 1).trim()
        }
        return null
    }

    private fun readFully(i: InputStream, buf: ByteArray): Boolean {
        var off = 0
        while (off < buf.size) {
            val n = i.read(buf, off, buf.size - off)
            if (n < 0) return false
            off += n
        }
        return true
    }
}