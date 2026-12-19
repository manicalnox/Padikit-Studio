package com.padikit.studio

import android.content.Context
import android.util.AtomicFile
import com.padikit.core.*
import java.io.File
import java.util.UUID
import org.json.JSONObject

internal data class ProjectView(val zoom:Float=1f,val panX:Float=0f,val panY:Float=0f,val selected:String?=null){
    init{require(zoom.isFinite()&&zoom in .5f..8f&&panX.isFinite()&&panY.isFinite()&&panX in -20f..20f&&panY in -20f..20f)}
}
internal data class LocalProject(
    val id:String,val title:String,val document:StudioDocument,val mode:Workspace,val modified:Long,
    val view:ProjectView=ProjectView(),val favorite:Boolean=false,val folder:String="",val archived:Boolean=false
){
    init{require(Regex("[a-zA-Z0-9-]{1,80}").matches(id)&&title.isNotBlank()&&title.length<=120&&folder.length<=80)}
}
internal object ProjectCodec {
    fun encode(p:LocalProject):String=JSONObject().put("version",1).put("id",p.id).put("title",p.title)
        .put("document",JSONObject(DocumentCodec.encode(p.document))).put("mode",p.mode.name).put("modified",p.modified)
        .put("zoom",p.view.zoom.toDouble()).put("panX",p.view.panX.toDouble()).put("panY",p.view.panY.toDouble())
        .put("selected",p.view.selected ?: JSONObject.NULL).put("favorite",p.favorite).put("folder",p.folder).put("archived",p.archived).toString()
    fun decode(raw:String):LocalProject{
        val j=JSONObject(raw);require(j.getInt("version")==1)
        return LocalProject(j.getString("id"),j.getString("title"),DocumentCodec.decode(j.getJSONObject("document").toString()),
            Workspace.valueOf(j.getString("mode")),j.getLong("modified"),
            ProjectView(j.optDouble("zoom",1.0).toFloat(),j.optDouble("panX",0.0).toFloat(),j.optDouble("panY",0.0).toFloat(),
                if(j.isNull("selected"))null else j.optString("selected")),j.optBoolean("favorite"),j.optString("folder",""),j.optBoolean("archived"))
    }
}
internal class ProjectLibrary(context:Context){
    private val directory=File(context.filesDir,"projects").apply{mkdirs()}
    private val prefs=context.getSharedPreferences("project-library",Context.MODE_PRIVATE)
    private val old=AtomicFile(File(context.filesDir,"active-workspace.json"))
    private val originals=context.getSharedPreferences("workspace",Context.MODE_PRIVATE)
    fun load():List<LocalProject> = directory.listFiles().orEmpty()
        .filter{it.isFile&&(it.name.endsWith(".json")||it.name.endsWith(".json.bak"))}
        .map{File(directory,it.name.removeSuffix(".bak"))}.distinct()
        .mapNotNull{runCatching{ProjectCodec.decode(AtomicFile(it).readFully().toString(Charsets.UTF_8))}.getOrNull()}
        .sortedByDescending{it.modified}
    fun recoverLegacy(initial:CanvasSpec,mode:Workspace):String?{
        if(prefs.getBoolean("legacyMigrated",false))return null
        val raw=runCatching{old.readFully().toString(Charsets.UTF_8)}.getOrNull() ?: originals.getString("document",null)
        if(raw!=null){
            val doc=runCatching{DocumentCodec.decode(raw)}.getOrElse{
                // Do not discard the old bytes or mark migration complete if invalid.
                return "An older workspace could not be migrated. Its original file is retained."
            }
            val imported=LocalProject("legacy-workspace","Recovered workspace",doc,mode,System.currentTimeMillis())
            save(imported);lastId=imported.id
        }
        prefs.edit().putBoolean("legacyMigrated",true).apply()
        return null
    }
    var lastId:String?
        get()=prefs.getString("last",null)
        set(value){prefs.edit().putString("last",value).apply()}
    var autoResume:Boolean
        get()=prefs.getBoolean("autoResume",false)
        set(value){prefs.edit().putBoolean("autoResume",value).apply()}
    fun save(p:LocalProject){
        val file=AtomicFile(File(directory,p.id+".json"));val out=file.startWrite()
        try{out.write(ProjectCodec.encode(p).toByteArray(Charsets.UTF_8));file.finishWrite(out)}
        catch(t:Throwable){file.failWrite(out);throw t}
    }
    fun create(name:String,doc:StudioDocument,mode:Workspace)=LocalProject(UUID.randomUUID().toString(),
        name.trim().take(120).ifBlank{"Untitled project"},doc,mode,System.currentTimeMillis()).also{save(it);lastId=it.id}
}
