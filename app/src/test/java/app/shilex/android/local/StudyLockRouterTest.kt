package app.shilex.android.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyLockRouterTest {
    @Test fun studentLockIsHeard() {
        assertEquals(LocalCommand.StudyLock(true), LocalRouter.match("Hey Jarvis student lock"))
        assertEquals(LocalCommand.StudyLock(true), LocalRouter.match("study mode"))
        assertEquals(LocalCommand.StudyLock(true), LocalRouter.match("student look"))
    }

    @Test fun studentLockCanBeTurnedOff() {
        assertEquals(LocalCommand.StudyLock(false), LocalRouter.match("turn off student lock"))
        assertEquals(LocalCommand.StudyLock(false), LocalRouter.match("اقفله"))
        assertEquals(LocalCommand.StudyLock(true), LocalRouter.match("فعل قفل الطالب"))
        assertEquals(LocalCommand.StudyLock(false), LocalRouter.match("افتح التليفون"))
    }

    @Test fun otherSentencesAreNot() {
        assertNull(LocalRouter.match("student loan rates"))
    }
}
