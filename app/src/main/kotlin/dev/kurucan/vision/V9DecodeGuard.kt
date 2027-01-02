package dev.kurucan.vision

/** Bounded retry bookkeeping; a broken asset must not be decoded at display refresh rate. */
class V9DecodeGuard(private val retryMs:Long=3000L,private val limit:Int=32){
    private val failed=linkedMapOf<String,Long>()
    fun allowed(key:String,now:Long):Boolean{
        val until=failed[key]?:return true
        if(now<until)return false
        failed.remove(key);return true
    }
    fun failure(key:String,now:Long){
        failed.remove(key);failed[key]=now+retryMs
        while(failed.size>limit.coerceAtLeast(1))failed.remove(failed.keys.first())
    }
    fun success(key:String){failed.remove(key)}
}
