package dev.kurucan.vision
import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/** Opt-in, device-local history. Only a small recent context is shared with the configured assistant. */
class MinervaMemory(context:Context):SQLiteOpenHelper(context.applicationContext,"minerva_memory.db",null,1){
    private val settings=context.applicationContext.getSharedPreferences("minerva_memory_settings",Context.MODE_PRIVATE)
    @Synchronized fun enabled()=settings.getBoolean("enabled",false)
    @Synchronized fun setEnabled(value:Boolean){settings.edit().putBoolean("enabled",value).apply()}
    override fun onCreate(db:SQLiteDatabase){db.execSQL("CREATE TABLE turns(id INTEGER PRIMARY KEY AUTOINCREMENT, question TEXT NOT NULL, answer TEXT NOT NULL)")}
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){}
    @Synchronized fun record(question:String,answer:String){
        if(!enabled())return
        writableDatabase.insert("turns",null,ContentValues().apply{put("question",question.take(1000));put("answer",answer.take(2200))})
        writableDatabase.execSQL("DELETE FROM turns WHERE id NOT IN (SELECT id FROM turns ORDER BY id DESC LIMIT 100)")
    }
    @Synchronized fun recent():JSONArray{
        val result=JSONArray()
        if(!enabled())return result
        val rows=mutableListOf<Pair<String,String>>()
        readableDatabase.rawQuery("SELECT question,answer FROM turns ORDER BY id DESC LIMIT 3",null).use{while(it.moveToNext())rows.add(it.getString(0) to it.getString(1))}
        rows.asReversed().forEach{(q,a)->result.put(JSONObject().put("question",q.take(240)).put("answer",a.take(400)))}
        return result
    }
    @Synchronized fun clearHistory(){writableDatabase.delete("turns",null,null)}
    @Synchronized fun count():Int=readableDatabase.rawQuery("SELECT COUNT(*) FROM turns",null).use{if(it.moveToFirst())it.getInt(0) else 0}
}
