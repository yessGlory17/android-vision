package dev.kurucan.vision

import java.text.Normalizer
import java.util.Locale

/** Local search over a finite registry; text is never executed as a command. */
object CommandSearch {
    data class Item(val id:String,val title:String,val keywords:String="",val category:String="")
    const val LIMIT=64
    const val PAGE=5
    fun normalize(value:String):String = Normalizer.normalize(value,Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"),"").lowercase(Locale.ROOT).trim()
    fun search(items:List<Item>,query:String):List<Item> {
        val key=normalize(query)
        if(key.isEmpty()) return items.distinctBy { it.id }
        val tokens=key.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return items.distinctBy { it.id }.mapNotNull { item ->
            val title=normalize(item.title); val hay=title+" "+normalize(item.keywords)+" "+normalize(item.category)
            if(tokens.any { it !in hay }) null
            else item to (when { title==key -> 100; title.startsWith(key) -> 60; key in title -> 40; else -> 0 }+
                tokens.count { it in title }*5)
        }.sortedByDescending { it.second }.map { it.first }
    }
    fun select(index:Int,count:Int)=if(count==0) 0 else index.coerceIn(0,count-1)
    fun page(index:Int)=index.coerceAtLeast(0)/PAGE
    fun append(value:String,code:Int):String {
        if(!Character.isValidCodePoint(code) || code in 0xD800..0xDFFF || Character.isISOControl(code) || code==0) return value
        val next=String(Character.toChars(code))
        return if(value.length+next.length<=LIMIT) value+next else value
    }
    fun erase(value:String):String=if(value.isEmpty()) value else value.substring(0,value.offsetByCodePoints(value.length,-1))
}
