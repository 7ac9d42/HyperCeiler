package android.view

open class View {
    var isAttachedToWindow = true
    var attaches = 1
    protected fun getWindowAttachCount() = attaches
    fun interface OnClickListener { fun onClick(v: View) }
}
