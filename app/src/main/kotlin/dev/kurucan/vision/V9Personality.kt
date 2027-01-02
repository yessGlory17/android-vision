package dev.kurucan.vision

/** Context-aware action selection with a short history; deterministic under a supplied seed. */
class V9Personality(seed:Int=73){
    private val random=kotlin.random.Random(seed)
    private val recent=ArrayDeque<String>()
    data class Choice(val id:String,val nextDelay:Float)
    fun reset(){recent.clear()}
    fun choose(available:Set<String>,stay:Boolean,busy:Boolean,disposition:V9Disposition?=null,preferences:Map<String,Int> = emptyMap()):Choice?{
        val weights=linkedMapOf("walk" to if(busy)2 else 5,"stretch" to 4,"think" to 4,
            "sit_floor" to if(busy)6 else 3,"rc28_aceno" to if(busy)1 else 3,
            "wave" to if(busy)1 else 2,"sleep" to if(busy)3 else 1,
            "shy" to 2,"confident" to 2,"sit_alt" to if(busy)4 else 2,
            "heart" to if(busy)0 else 2,"greeting" to if(busy)0 else 2)
        val valid=weights.filter{(id,_)->id in available&&weights.getValue(id)>0&&(!stay||id!="walk")}.mapValues{(id,w)->V9BehaviorMemory.weighted(w*(disposition?.weight(id)?:2),preferences[id]?:0)}
        if(valid.isEmpty())return null
        val fresh=valid.filterKeys{it !in recent}
        val pool=if(fresh.isNotEmpty())fresh else valid.filterKeys{it!=recent.lastOrNull()}.ifEmpty{valid}
        val selected=if(recent.isEmpty()&&!busy&&"walk" in pool&&disposition?.mood!=V9Disposition.Mood.RESTING)"walk" else {
            var ticket=random.nextInt(pool.values.sum())
            pool.entries.first{ticket-=it.value;ticket<0}.key
        }
        recent.addLast(selected);while(recent.size>3)recent.removeFirst()
        return Choice(selected,if(busy)22000f+random.nextInt(16001) else 10000f+random.nextInt(14001))
    }
}
