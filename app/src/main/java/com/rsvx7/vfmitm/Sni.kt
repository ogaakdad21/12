package com.rsvx7.vfmitm

object Sni {
    fun parse(rec: ByteArray): String? {
        var i = 5
        if (i + 40 >= rec.size) return null
        if (rec[i].toInt() != 1) return null
        i += 4 + 2 + 32
        if (i >= rec.size) return null
        val sid = rec[i].toInt() and 0xff
        i += 1 + sid
        if (i + 2 > rec.size) return null
        val cs = ((rec[i].toInt() and 0xff) shl 8) or (rec[i + 1].toInt() and 0xff)
        i += 2 + cs
        if (i >= rec.size) return null
        val cm = rec[i].toInt() and 0xff
        i += 1 + cm
        if (i + 2 > rec.size) return null
        val extLen = ((rec[i].toInt() and 0xff) shl 8) or (rec[i + 1].toInt() and 0xff)
        i += 2
        val end = minOf(rec.size, i + extLen)
        while (i + 4 <= end) {
            val type = ((rec[i].toInt() and 0xff) shl 8) or (rec[i + 1].toInt() and 0xff)
            val len = ((rec[i + 2].toInt() and 0xff) shl 8) or (rec[i + 3].toInt() and 0xff)
            i += 4
            if (type == 0 && i + 3 <= end) {
                var j = i + 2
                val nlen = ((rec[j].toInt() and 0xff) shl 8) or (rec[j + 1].toInt() and 0xff)
                j += 2
                if (j + nlen <= rec.size) return String(rec, j, nlen, Charsets.US_ASCII)
            }
            i += len
        }
        return null
    }
}