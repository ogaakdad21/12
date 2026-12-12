package com.rsvx7.vfmitm

import java.util.concurrent.atomic.AtomicLong

object FlowStore {
    private val seq = AtomicLong(1)
    val flows = ArrayList<Flow>()
    @Volatile var listener: (() -> Unit)? = null

    fun nextId(): Long = seq.getAndIncrement()

    @Synchronized
    fun add(f: Flow) {
        flows.add(f)
        if (flows.size > 2000) flows.removeAt(0)
        listener?.invoke()
    }

    @Synchronized
    fun clear() {
        flows.clear()
        listener?.invoke()
    }
}