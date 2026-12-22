import gui.SopraApplication

/**
 * Starts the [SopraApplication] and displays the main menu.
 *
 * Once the application is closed, it prints a message indicating the end of the application.
 */
fun main() {
    SopraApplication().show()
    println("Application ended. Goodbye")
}