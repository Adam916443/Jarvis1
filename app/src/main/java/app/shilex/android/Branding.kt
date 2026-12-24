package app.shilex.android

/**
 * User-visible names. The customer edition (build with -Pclient=<name>) swaps them; see app/build.gradle.kts.
 */
object Branding {
    val ASSISTANT_NAME: String = BuildConfig.ASSISTANT_NAME

    /** What the user says to wake it ("Hey iry"). */
    val WAKE_PHRASE: String = "Hey $ASSISTANT_NAME"
}
