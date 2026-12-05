package app.shilex.android.control

/**
 * True while a scheduled task runs with nobody watching. Anything that would need the user's Allow
 * tap (sending, deleting, confirming) is then refused at once instead of waiting for a tap that
 * can't come, so an unattended run can read and navigate but never act on someone's behalf.
 */
object Unattended {
    @Volatile var active = false
}
