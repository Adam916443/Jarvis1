package app.shilex.android.study

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class StudyPdf(val name: String, val uri: String)

data class StudySubject(val name: String, val pdfs: List<StudyPdf>)

object StudyLibrary {
    fun subjects(context: Context): List<StudySubject> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrElse { return emptyList() }
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("name").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val files = item.optJSONArray("pdfs") ?: JSONArray()
            StudySubject(
                name,
                (0 until files.length()).mapNotNull { fileIndex ->
                    val file = files.optJSONObject(fileIndex) ?: return@mapNotNull null
                    val uri = file.optString("uri").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    StudyPdf(file.optString("name").ifBlank { "Study PDF" }, uri)
                },
            )
        }
    }

    fun addSubject(context: Context, name: String): List<StudySubject> {
        val clean = name.trim().take(80)
        require(clean.isNotBlank()) { "Enter a subject name." }
        val current = subjects(context)
        require(current.none { it.name.equals(clean, ignoreCase = true) }) { "That subject already exists." }
        return (current + StudySubject(clean, emptyList())).also { save(context, it) }
    }

    fun addPdf(context: Context, subjectName: String, name: String, uri: Uri): List<StudySubject> {
        val current = subjects(context)
        val subject = current.firstOrNull { it.name == subjectName } ?: error("Choose a saved subject first.")
        require(subject.pdfs.none { it.uri == uri.toString() }) { "That PDF is already attached to this subject." }
        val updated = current.map { subject ->
            if (subject.name == subjectName) subject.copy(
                pdfs = subject.pdfs + StudyPdf(name.take(160).ifBlank { "Study PDF" }, uri.toString()),
            ) else subject
        }
        return updated.also { save(context, it) }
    }

    fun selectedPdf(context: Context, subjectName: String): StudyPdf? {
        val uri = prefs(context).getString(selectedKey(subjectName), null) ?: return null
        return subjects(context).firstOrNull { it.name == subjectName }?.pdfs?.firstOrNull { it.uri == uri }
    }

    fun selectPdf(context: Context, subjectName: String, uri: String?) {
        val pdfs = subjects(context).firstOrNull { it.name == subjectName }?.pdfs.orEmpty()
        require(uri == null || pdfs.any { it.uri == uri }) { "Choose a PDF attached to this subject." }
        val editor = prefs(context).edit()
        if (uri == null) editor.remove(selectedKey(subjectName)) else editor.putString(selectedKey(subjectName), uri)
        check(editor.commit()) { "Couldn't save the selected study PDF." }
    }

    fun removePdf(context: Context, subjectName: String, uri: String): List<StudySubject> {
        val updated = subjects(context).map { subject ->
            if (subject.name == subjectName) subject.copy(pdfs = subject.pdfs.filterNot { it.uri == uri }) else subject
        }
        save(context, updated)
        if (prefs(context).getString(selectedKey(subjectName), null) == uri) selectPdf(context, subjectName, null)
        return updated
    }

    fun removeSubject(context: Context, subjectName: String): List<StudySubject> {
        val updated = subjects(context).filterNot { it.name == subjectName }
        save(context, updated)
        check(prefs(context).edit().remove(selectedKey(subjectName)).commit()) { "Couldn't remove the subject's PDF selection." }
        return updated
    }

    private fun save(context: Context, subjects: List<StudySubject>) {
        val array = JSONArray()
        subjects.forEach { subject ->
            val files = JSONArray()
            subject.pdfs.forEach { files.put(JSONObject().put("name", it.name).put("uri", it.uri)) }
            array.put(JSONObject().put("name", subject.name).put("pdfs", files))
        }
        check(prefs(context).edit().putString(KEY, array.toString()).commit()) { "Couldn't save the study library." }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("study_library", Context.MODE_PRIVATE)
    private fun selectedKey(subjectName: String) = "selected_pdf:$subjectName"
    private const val KEY = "subjects"
}
