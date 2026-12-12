package com.rsvx7.vfmitm

object RootUtil {
    fun exec(cmd: String): String {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val out = p.inputStream.bufferedReader().readText() +
                    p.errorStream.bufferedReader().readText()
            p.waitFor()
            out
        } catch (e: Exception) {
            e.toString()
        }
    }

    fun hasRoot(): Boolean = exec("id").contains("uid=0")
}