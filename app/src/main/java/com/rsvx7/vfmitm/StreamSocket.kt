package com.rsvx7.vfmitm

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
import java.net.InetAddress
import java.net.Socket

class StreamSocket(private val inner: Socket, prefix: ByteArray) : Socket() {
    private val ins: InputStream =
        SequenceInputStream(ByteArrayInputStream(prefix), inner.getInputStream())

    override fun getInputStream(): InputStream = ins
    override fun getOutputStream(): OutputStream = inner.getOutputStream()
    override fun getInetAddress(): InetAddress = inner.inetAddress
    override fun getLocalAddress(): InetAddress = inner.localAddress
    override fun getPort(): Int = inner.port
    override fun getLocalPort(): Int = inner.localPort
    override fun getSoTimeout(): Int = inner.soTimeout
    override fun setSoTimeout(t: Int) { inner.soTimeout = t }
    override fun isConnected(): Boolean = inner.isConnected
    override fun isClosed(): Boolean = inner.isClosed
    override fun close() = inner.close()
}