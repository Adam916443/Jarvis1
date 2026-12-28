package app.shilex.android.tools

import app.shilex.android.Branding

import app.shilex.android.study.StudyLock
import app.shilex.android.study.StudyLibrary
import app.shilex.android.study.StudySession
import org.json.JSONObject

/** Study sessions by voice, using only the selected subject and its selected PDF. */
object StudyTools {
    fun all(): List<PhoneTool> = listOf(StudySessionTool, StudyLockTool)

    private object StudyLockTool : PhoneTool {
        override val name = "student_lock"

        override fun declaration() = Schema.function(
            name,
            "Turns on student lock (study mode, focus mode, 'قفل المذاكرة'): the assistant then stays completely silent until the user says " +
                "${Branding.WAKE_PHRASE} and then talk. Use when the user asks for student lock, study mode or to stay quiet while they study.",
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val line = StudyLock.start(host.context)
            host.endSessionSoon()
            return Results.done("Student lock is on. Say this in the user's language in one very short sentence, then stop talking: \"$line\"")
        }
    }

    private object StudySessionTool : PhoneTool {
        override val name = "start_study_session"

        override fun declaration() = Schema.function(
            name,
            "Starts a timed study session, enables student lock for its duration, and confines the assistant to that one subject. If the user selected a PDF for this subject in the Study tab, only that PDF is sent to Gemini to prepare notes.",
            Schema.string("subject", "The exact study subject or course name.", required = true),
            Schema.integer("minutes", "Study session duration in minutes (1-300).", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val subject = args.optString("subject").trim()
            val minutes = args.optInt("minutes", 0)
            if (subject.isBlank() || minutes !in 1..300) {
                return Results.failed("invalid_study_session", "Choose a subject and a duration between 1 and 300 minutes.")
            }
            val known = StudyLibrary.subjects(host.context).firstOrNull { it.name.equals(subject, ignoreCase = true) }
                ?: return Results.failed("study_subject_not_found", "That subject isn't saved in the Study tab. Ask the user to add or choose a saved subject.")
            val pdf = StudyLibrary.selectedPdf(host.context, known.name)
            val line = try {
                StudySession.start(host.context, host.http, known.name, minutes, pdf)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                return Results.failed("study_session_failed", e.message ?: "Couldn't start the study session.")
            }
            host.endSessionSoon()
            return Results.done("Study session started. Say this briefly in the user's language, including the subject and exact duration, then end the conversation: \"$line\"")
        }
    }
}
