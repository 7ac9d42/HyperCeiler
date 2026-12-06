package android.os

class Looper { companion object { fun getMainLooper() = Looper() } }
class Handler(looper: Looper) {
    companion object { val queue = mutableListOf<Runnable>() }
    fun postDelayed(task: Runnable, delay: Long): Boolean { check(delay == 60L); return queue.add(task) }
    fun removeCallbacks(task: Runnable) { queue.remove(task) }
    fun removeCallbacksAndMessages(token: Any?) { check(token == null); queue.clear() }
}
